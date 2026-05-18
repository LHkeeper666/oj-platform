package com.oj.platform.module.judge.sandbox;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.model.*;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@Slf4j
@Component
public class ContainerPool {

    @Value("${judge.docker.cpu-limit:1}")
    private long cpuLimit;

    @Value("${judge.docker.memory-limit:512m}")
    private String memoryLimit;

    @Value("${judge.docker.pool.enabled:true}")
    private boolean enabled;

    @Value("${judge.docker.pool.min-size:2}")
    private int minSize;

    @Value("${judge.docker.pool.max-size:5}")
    private int maxSize;

    @Value("${judge.docker.pool.borrow-timeout:30s}")
    private Duration borrowTimeout;

    @Value("${judge.docker.pool.idle-timeout:300s}")
    private Duration idleTimeout;

    @Value("${judge.docker.pool.max-use-count:100}")
    private int maxUseCount;

    private final DockerClient dockerClient;
    private final Map<String, BlockingQueue<PooledContainer>> pools = new ConcurrentHashMap<>();
    private final Map<String, PooledContainer> allContainers = new ConcurrentHashMap<>();
    private final Map<String, Path> containerWorkspaces = new ConcurrentHashMap<>();
    private ScheduledExecutorService scheduler;

    private static final String WORKSPACE_BASE = System.getProperty("java.io.tmpdir") + "/oj-judge/pool";
    private static final String[] LANGUAGES = {"PYTHON", "CPP", "JAVA"};

    public ContainerPool(DockerClient dockerClient) {
        this.dockerClient = dockerClient;
        for (String lang : LANGUAGES) {
            pools.put(lang, new LinkedBlockingQueue<>());
        }
    }

    // ---- lifecycle ----

    public void start() {
        if (!enabled) return;
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "container-pool");
            t.setDaemon(true);
            return t;
        });
        warmup();
    }

    public void stop() {
        if (scheduler != null) scheduler.shutdownNow();
        allContainers.values().forEach(c -> {
            try {
                dockerClient.removeContainerCmd(c.getContainerId()).withForce(true).exec();
            } catch (Exception ignored) {}
        });
        allContainers.clear();
        pools.values().forEach(BlockingQueue::clear);
        containerWorkspaces.clear();
    }

    // ---- borrow / return ----

    public PooledContainer borrow(String language) throws Exception {
        if (!enabled) return null;

        BlockingQueue<PooledContainer> queue = pools.get(language.toUpperCase());
        if (queue == null) throw new IllegalArgumentException("Unsupported language: " + language);

        PooledContainer container = null;
        while (container == null) {
            container = queue.poll(borrowTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (container == null) {
                // try creating a new one if under max
                long langCount = countByLanguage(language);
                if (langCount < maxSize) {
                    PooledContainer created = createContainer(language);
                    if (created != null) {
                        allContainers.put(created.getContainerId(), created);
                        created.markBusy();
                        return created;
                    }
                }
                throw new RuntimeException("No available container for " + language + ", timeout after " + borrowTimeout);
            }
            // verify container is still alive
            if (!checkAlive(container)) {
                destroyContainer(container);
                container = null;
            }
        }
        container.markBusy();
        // Clean workspace before use
        Path ws = containerWorkspaces.get(container.getContainerId());
        if (ws != null) cleanDirectory(ws.toFile());
        return container;
    }

    public void returnContainer(PooledContainer container) {
        if (!enabled || container == null) return;

        if (container.getStatus() == PooledContainer.Status.UNHEALTHY) {
            log.warn("Container {} is unhealthy, destroying instead of returning to pool", container.getContainerId());
            destroyContainer(container);
            tryReplenish(container.getLanguage());
            return;
        }

        // Kill any leftover user processes inside the container
        try {
            ExecCreateCmdResponse exec = dockerClient.execCreateCmd(container.getContainerId())
                    .withCmd("/bin/sh", "-c", "kill -9 $(ps aux | grep -E 'python|java|main|g\\+\\+' | awk '{print $2}') 2>/dev/null; rm -rf /judge/*")
                    .exec();
            dockerClient.execStartCmd(exec.getId()).exec(new ExecStartResultCallback())
                    .awaitCompletion(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Failed to clean container {}: {}", container.getContainerId(), e.getMessage());
        }

        // Clean host workspace
        Path ws = containerWorkspaces.get(container.getContainerId());
        if (ws != null) cleanDirectory(ws.toFile());

        if (container.getUseCount() >= maxUseCount) {
            log.info("Container {} reached max use count {}, replacing", container.getContainerId(), maxUseCount);
            destroyContainer(container);
            try {
                PooledContainer replacement = createContainer(container.getLanguage());
                if (replacement != null) {
                    allContainers.put(replacement.getContainerId(), replacement);
                    container = replacement;
                }
            } catch (Exception e) {
                log.error("Failed to replace container for {}", container.getLanguage(), e);
                return;
            }
        }

        container.markIdle();
        BlockingQueue<PooledContainer> queue = pools.get(container.getLanguage().toUpperCase());
        if (queue != null) queue.offer(container);
    }

    // ---- internal ----

    private void warmup() {
        for (String lang : LANGUAGES) {
            for (int i = 0; i < minSize; i++) {
                try {
                    PooledContainer c = createContainer(lang);
                    if (c != null) {
                        allContainers.put(c.getContainerId(), c);
                        pools.get(lang).offer(c);
                        log.info("Warmed up container {} ({}/{}) for {}", c.getContainerId(), i + 1, minSize, lang);
                    }
                } catch (Exception e) {
                    log.error("Failed to warmup container for {}", lang, e);
                }
            }
        }
        log.info("Container pool warmup complete");
    }

    private PooledContainer createContainer(String language) {
        String lang = language.toUpperCase();
        String image = getDockerImage(lang);
        int idx = (int) countByLanguage(lang);
        Path workspace = Path.of(WORKSPACE_BASE, lang.toLowerCase() + "-" + idx);
        try {
            Files.createDirectories(workspace);
        } catch (Exception e) {
            log.error("Failed to create workspace dir {}", workspace, e);
            return null;
        }

        HostConfig hostConfig = HostConfig.newHostConfig()
                .withCpuCount(cpuLimit)
                .withMemory(parseMemory(memoryLimit))
                .withMemorySwap(parseMemory(memoryLimit))
                .withNetworkMode("none")
                .withReadonlyRootfs(true)
                .withPidsLimit(64L)
                .withBinds(new Bind(workspace.toString(), new Volume("/judge"), AccessMode.rw));

        CreateContainerResponse resp = dockerClient.createContainerCmd(image)
                .withHostConfig(hostConfig)
                .withCmd("sleep", "infinity")
                .withWorkingDir("/judge")
                .exec();

        dockerClient.startContainerCmd(resp.getId()).exec();

        PooledContainer pc = new PooledContainer();
        pc.setContainerId(resp.getId());
        pc.setLanguage(lang);
        pc.setImage(image);
        containerWorkspaces.put(resp.getId(), workspace);
        log.info("Created container {} for {} (image={})", resp.getId(), lang, image);
        return pc;
    }

    private boolean checkAlive(PooledContainer container) {
        try {
            ExecCreateCmdResponse exec = dockerClient.execCreateCmd(container.getContainerId())
                    .withCmd("echo", "health")
                    .exec();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            dockerClient.execStartCmd(exec.getId()).exec(new ExecStartResultCallback(out, null))
                    .awaitCompletion(5, TimeUnit.SECONDS);
            return out.toString().contains("health");
        } catch (Exception e) {
            log.warn("Container {} health check failed: {}", container.getContainerId(), e.getMessage());
            return false;
        }
    }

    private void destroyContainer(PooledContainer container) {
        allContainers.remove(container.getContainerId());
        containerWorkspaces.remove(container.getContainerId());
        try {
            dockerClient.removeContainerCmd(container.getContainerId()).withForce(true).exec();
            log.info("Destroyed container {}", container.getContainerId());
        } catch (Exception e) {
            log.warn("Failed to destroy container {}: {}", container.getContainerId(), e.getMessage());
        }
    }

    private void tryReplenish(String language) {
        long count = countByLanguage(language);
        if (count < minSize) {
            try {
                PooledContainer created = createContainer(language);
                if (created != null) {
                    allContainers.put(created.getContainerId(), created);
                    pools.get(language).offer(created);
                    log.info("Replenished container {} for {}", created.getContainerId(), language);
                }
            } catch (Exception e) {
                log.error("Failed to replenish container for {}", language, e);
            }
        }
    }

    private long countByLanguage(String language) {
        return allContainers.values().stream()
                .filter(c -> c.getLanguage().equalsIgnoreCase(language))
                .count();
    }

    private void cleanDirectory(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) cleanDirectory(f);
                f.delete();
            }
        }
    }

    private String getDockerImage(String language) {
        return switch (language.toUpperCase()) {
            case "PYTHON" -> "python:3.11-alpine";
            case "CPP", "C" -> "gcc:latest";
            case "JAVA" -> "openjdk:17-alpine";
            default -> throw new IllegalArgumentException("Unsupported language: " + language);
        };
    }

    private long parseMemory(String mem) {
        mem = mem.toLowerCase();
        if (mem.endsWith("m")) return Long.parseLong(mem.replace("m", "")) * 1024 * 1024;
        if (mem.endsWith("g")) return Long.parseLong(mem.replace("g", "")) * 1024 * 1024 * 1024;
        if (mem.endsWith("k")) return Long.parseLong(mem.replace("k", "")) * 1024;
        return Long.parseLong(mem);
    }

    public void runHealthCheck() {
        if (!enabled) return;
        List<PooledContainer> toRemove = new ArrayList<>();
        Map<String, Long> langCounts = new HashMap<>();

        for (PooledContainer c : allContainers.values()) {
            langCounts.merge(c.getLanguage(), 1L, Long::sum);

            if (c.getStatus() == PooledContainer.Status.UNHEALTHY) {
                toRemove.add(c);
                continue;
            }

            if (c.isIdle()) {
                long idleSec = Duration.between(c.getLastUsedAt(), Instant.now()).getSeconds();
                if (idleSec > idleTimeout.getSeconds()) {
                    long langTotal = countByLanguage(c.getLanguage());
                    if (langTotal > minSize) {
                        toRemove.add(c);
                        log.info("Removing idle container {} ({} idle={}s)", c.getContainerId(), c.getLanguage(), idleSec);
                    }
                }
            }

            if (!checkAlive(c)) {
                c.markUnhealthy();
                toRemove.add(c);
                log.warn("Container {} is unhealthy, scheduling removal", c.getContainerId());
            }
        }

        for (PooledContainer c : toRemove) {
            destroyContainer(c);
        }

        // Ensure min-size per language
        for (String lang : LANGUAGES) {
            long count = countByLanguage(lang);
            while (count < minSize) {
                try {
                    PooledContainer created = createContainer(lang);
                    if (created != null) {
                        allContainers.put(created.getContainerId(), created);
                        pools.get(lang).offer(created);
                        count++;
                    } else break;
                } catch (Exception e) {
                    log.error("Failed to replenish container for {}", lang, e);
                    break;
                }
            }
        }
    }

    public Path getWorkspace(String containerId) {
        return containerWorkspaces.get(containerId);
    }
}
