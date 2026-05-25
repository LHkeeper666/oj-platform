package com.oj.platform.module.judge.sandbox;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.model.*;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import com.oj.platform.module.judge.dto.JudgeResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Lazy
@Service
@RequiredArgsConstructor
public class SandboxService {

    @Value("${judge.docker.cpu-limit:1}")
    private long cpuLimit;

    @Value("${judge.docker.memory-limit:512m}")
    private String memoryLimit;

    @Value("${judge.docker.pool.enabled:true}")
    private boolean poolEnabled;

    private final DockerClient dockerClient;
    private final ContainerPool containerPool;

    public JudgeResult execute(String language, String code, String image,
                                int timeLimitMs, List<String[]> testCases) {
        if (poolEnabled) {
            return executeWithPool(language, code, image, timeLimitMs, testCases);
        }
        return executeStandalone(language, code, image, timeLimitMs, testCases);
    }

    // ---- pool-based execution ----

    private JudgeResult executeWithPool(String language, String code, String image,
                                         int timeLimitMs, List<String[]> testCases) {
        PooledContainer container = null;
        try {
            container = containerPool.borrow(language);
            Path workspace = containerPool.getWorkspace(container.getContainerId());

            writeJudgeFiles(workspace, language, code, testCases, timeLimitMs);

            ExecCreateCmdResponse exec = dockerClient.execCreateCmd(container.getContainerId())
                    .withCmd("/bin/sh", "/judge/run.sh")
                    .withAttachStdout(true)
                    .withAttachStderr(true)
                    .exec();

            ByteArrayOutputStream stdout = new ByteArrayOutputStream();
            ByteArrayOutputStream stderr = new ByteArrayOutputStream();
            long execTimeoutMs = computeExecTimeout(timeLimitMs, testCases.size());
            boolean execTimedOut = false;
            try {
                dockerClient.execStartCmd(exec.getId())
                        .exec(new ExecStartResultCallback(stdout, stderr))
                        .awaitCompletion(execTimeoutMs, TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                execTimedOut = true;
                try {
                    dockerClient.execCreateCmd(container.getContainerId())
                            .withCmd("/bin/sh", "-c", "kill -9 $(ps aux | awk '{print $2}' | tail -n +2) 2>/dev/null")
                            .exec();
                } catch (Exception ignored) {}
            }

            // Try to parse results from workspace regardless of exec outcome
            JudgeResult result = parseResults(workspace, testCases.size());

            // Unify compile output from both workspace file and exec stderr
            String compileErr = result.getCompileOutput();
            if ((compileErr == null || compileErr.isEmpty()) && stderr.size() > 0) {
                compileErr = stderr.toString();
            }

            // Compilation error: we have compiler output and no test case passed
            boolean allRE = result.getDetails().stream()
                    .allMatch(cr -> "RE".equals(cr.getVerdict()));
            if (compileErr != null && !compileErr.isEmpty() && allRE) {
                result.setVerdict("CE");
                result.setCompileOutput(compileErr);
            }

            // Exec-level timeout: no test produced any result at all
            if (execTimedOut && result.getDetails().stream()
                    .allMatch(cr -> "RE".equals(cr.getVerdict()))
                    && result.getDetails().stream()
                    .allMatch(cr -> cr.getTimeUsed() == null || cr.getTimeUsed() == 0)) {
                result.setVerdict("TLE");
                result.setErrorMsg("Time Limit Exceeded");
                if (result.getCompileOutput() == null && stderr.size() > 0) {
                    result.setCompileOutput(stderr.toString());
                }
            }
            return result;

        } catch (Exception e) {
            log.error("Judge execution error (pool)", e);
            return buildResult(null, "SE", 0, 0, e.getMessage(), null);
        } finally {
            if (container != null) {
                try {
                    containerPool.returnContainer(container);
                } catch (Exception ignored) {}
            }
        }
    }

    // ---- standalone execution (pool disabled) ----

    private JudgeResult executeStandalone(String language, String code, String image,
                                           int timeLimitMs, List<String[]> testCases) {
        String workDirId = UUID.randomUUID().toString().substring(0, 8);
        Path workspace = Path.of(System.getProperty("java.io.tmpdir"), "oj-judge", workDirId);

        try {
            Files.createDirectories(workspace);
            writeJudgeFiles(workspace, language, code, testCases, timeLimitMs);

            HostConfig hostConfig = HostConfig.newHostConfig()
                    .withCpuCount(cpuLimit)
                    .withMemory(parseMemory(memoryLimit))
                    .withMemorySwap(parseMemory(memoryLimit))
                    .withNetworkMode("none")
                    .withReadonlyRootfs(true)
                    .withPidsLimit(64L)
                    .withBinds(new Bind(workspace.toString(),
                            new Volume("/judge"), AccessMode.rw));

            CreateContainerResponse container = dockerClient.createContainerCmd(image)
                    .withHostConfig(hostConfig)
                    .withCmd("/bin/sh", "/judge/run.sh")
                    .withWorkingDir("/judge")
                    .exec();

            dockerClient.startContainerCmd(container.getId()).exec();

            long execTimeoutMs = computeExecTimeout(timeLimitMs, testCases.size());
            boolean timedOut = false;
            try {
                dockerClient.waitContainerCmd(container.getId())
                        .start()
                        .awaitCompletion(execTimeoutMs, TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                timedOut = true;
                dockerClient.killContainerCmd(container.getId()).exec();
            }

            JudgeResult result = parseResults(workspace, testCases.size());
            if (timedOut && "AC".equals(result.getVerdict()) && result.getDetails().isEmpty()) {
                result.setVerdict("TLE");
                result.setErrorMsg("Time Limit Exceeded");
            }
            cleanupContainer(container.getId());
            return result;

        } catch (Exception e) {
            log.error("Judge execution error (standalone)", e);
            return buildResult(null, "SE", 0, 0, e.getMessage(), null);
        } finally {
            try {
                deleteDirectory(workspace.toFile());
            } catch (Exception ignored) {}
        }
    }

    // ---- shared helpers ----

    private void writeJudgeFiles(Path workspace, String language, String code,
                                  List<String[]> testCases, int timeLimitMs) throws Exception {
        String fileName = getFileName(language);
        Files.writeString(workspace.resolve(fileName), code);

        for (int i = 0; i < testCases.size(); i++) {
            String[] tc = testCases.get(i);
            Files.writeString(workspace.resolve(i + ".in"), tc[0]);
            Files.writeString(workspace.resolve(i + ".out"), tc[1]);
        }

        Path runScript = workspace.resolve("run.sh");
        Files.writeString(runScript, generateRunScript(language, testCases.size(), timeLimitMs));
        runScript.toFile().setExecutable(true);
    }

    private static final String SCRIPT_HEADER = "#!/bin/sh\n";
    private static final String SCRIPT_LOOP_START = "for i in $(seq 0 {END}); do\n";
    private static final String SCRIPT_BODY = "  /usr/bin/time -o $i.res -f \"%e\\n%M\" timeout {TIMEOUT} ";
    private static final String SCRIPT_LOOP_END = " < $i.in > $i.actual 2> $i.err\n  echo $? > $i.exit\ndone\n";
    private static final String SCRIPT_COMPILE_C = "g++ -O2 -std=c++17 main.cpp -o main 2>compile.err || (cat compile.err >&2 2>/dev/null; exit 1)\n";
    private static final String SCRIPT_COMPILE_JAVA = "javac Main.java 2>compile.err || (cat compile.err >&2 2>/dev/null; exit 1)\n";

    private String generateRunScript(String language, int caseCount, int timeLimitMs) {
        int timeoutSec = Math.max(1, (timeLimitMs + 999) / 1000) + 2;
        String end = String.valueOf(caseCount - 1);
        String timeout = String.valueOf(timeoutSec);
        String loop = SCRIPT_LOOP_START.replace("{END}", end)
                + SCRIPT_BODY.replace("{TIMEOUT}", timeout);

        return switch (language.toUpperCase()) {
            case "PYTHON" -> SCRIPT_HEADER + loop + "python main.py" + SCRIPT_LOOP_END;
            case "CPP", "C" -> SCRIPT_HEADER + SCRIPT_COMPILE_C + loop + "./main" + SCRIPT_LOOP_END;
            case "JAVA" -> SCRIPT_HEADER + SCRIPT_COMPILE_JAVA + loop + "java Main" + SCRIPT_LOOP_END;
            default -> throw new IllegalArgumentException("Unsupported language: " + language);
        };
    }

    private JudgeResult parseResults(Path workspace, int caseCount) throws Exception {
        // Check for compilation error
        Path compileErrFile = workspace.resolve("compile.err");
        String compileOutput = null;
        if (Files.exists(compileErrFile) && Files.size(compileErrFile) > 0) {
            compileOutput = Files.readString(compileErrFile);
        }

        List<JudgeResult.CaseResult> details = new ArrayList<>();
        int maxTime = 0, maxMemory = 0;
        String finalVerdict = "AC";
        boolean anyTestRun = false;

        for (int i = 0; i < caseCount; i++) {
            JudgeResult.CaseResult cr = new JudgeResult.CaseResult();
            cr.setCaseIndex(i);

            Path actualFile = workspace.resolve(i + ".actual");
            Path expectedFile = workspace.resolve(i + ".out");
            Path errFile = workspace.resolve(i + ".err");
            Path exitFile = workspace.resolve(i + ".exit");
            Path resFile = workspace.resolve(i + ".res");

            int timeMs = 0;
            int memoryKb = 0;
            if (Files.exists(resFile) && Files.size(resFile) > 0) {
                boolean timeParsed = false;
                for (String line : Files.readString(resFile).split("\n")) {
                    String t = line.trim();
                    if (t.isEmpty()) continue;
                    try {
                        if (!timeParsed) {
                            timeMs = (int) (Double.parseDouble(t) * 1000);
                            timeParsed = true;
                        } else {
                            memoryKb = Integer.parseInt(t);
                            break;
                        }
                    } catch (NumberFormatException ignored) {
                        // skip non-numeric lines (e.g., Docker error messages)
                    }
                }
            }

            int exitCode = -1;
            if (Files.exists(exitFile)) {
                try {
                    exitCode = Integer.parseInt(Files.readString(exitFile).trim());
                } catch (NumberFormatException e) {
                    log.warn("Invalid .exit content for case {}: {}", i, Files.readString(exitFile));
                }
            }

            if (exitCode == 124) {
                cr.setVerdict("TLE");
                cr.setTimeUsed(timeMs);
                cr.setMemoryUsed(memoryKb);
                finalVerdict = "TLE";
                details.add(cr);
                continue;
            }
            if (exitCode == 137) {
                cr.setVerdict("MLE");
                cr.setTimeUsed(timeMs);
                cr.setMemoryUsed(memoryKb);
                finalVerdict = "MLE";
                details.add(cr);
                continue;
            }

            if (!Files.exists(actualFile)) {
                cr.setVerdict("RE");
                cr.setTimeUsed(timeMs);
                cr.setMemoryUsed(memoryKb);
                finalVerdict = finalVerdict.equals("AC") ? "RE" : finalVerdict;
                details.add(cr);
                continue;
            }
            anyTestRun = true;

            String actual = Files.readString(actualFile).trim().replaceAll("\\s+$", "");
            String expected = Files.readString(expectedFile).trim().replaceAll("\\s+$", "");

            if (actual.equals(expected)) {
                cr.setVerdict("AC");
            } else if (!Files.exists(errFile) || Files.size(errFile) == 0) {
                cr.setVerdict("WA");
                finalVerdict = finalVerdict.equals("AC") ? "WA" : finalVerdict;
            } else {
                cr.setVerdict("RE");
                finalVerdict = finalVerdict.equals("AC") ? "RE" : finalVerdict;
            }

            cr.setTimeUsed(timeMs);
            cr.setMemoryUsed(memoryKb);
            maxTime = Math.max(maxTime, timeMs);
            maxMemory = Math.max(maxMemory, memoryKb);
            details.add(cr);
        }

        if (compileOutput != null && !anyTestRun) {
            finalVerdict = "CE";
        }

        return buildResult(details, finalVerdict, maxTime, maxMemory, null, compileOutput);
    }

    private String getFileName(String language) {
        return switch (language.toUpperCase()) {
            case "PYTHON" -> "main.py";
            case "CPP" -> "main.cpp";
            case "C" -> "main.c";
            case "JAVA" -> "Main.java";
            default -> throw new IllegalArgumentException("Unsupported language: " + language);
        };
    }

    private JudgeResult buildResult(List<JudgeResult.CaseResult> details, String verdict,
                                     int time, int memory, String error, String compileOutput) {
        JudgeResult r = new JudgeResult();
        r.setVerdict(verdict);
        r.setTimeUsed(time);
        r.setMemoryUsed(memory);
        r.setErrorMsg(error);
        r.setDetails(details);
        r.setCompileOutput(compileOutput);
        return r;
    }

    private void cleanupContainer(String containerId) {
        try {
            dockerClient.removeContainerCmd(containerId).withForce(true).exec();
        } catch (Exception ignored) {}
    }

    private long computeExecTimeout(int timeLimitMs, int caseCount) {
        int timeoutSec = Math.max(1, (timeLimitMs + 999) / 1000) + 2;
        return Math.max(timeLimitMs + 5000L, (long) timeoutSec * caseCount * 1000L + 30000L);
    }

    private long parseMemory(String mem) {
        mem = mem.toLowerCase();
        if (mem.endsWith("m")) return Long.parseLong(mem.replace("m", "")) * 1024 * 1024;
        if (mem.endsWith("g")) return Long.parseLong(mem.replace("g", "")) * 1024 * 1024 * 1024;
        if (mem.endsWith("k")) return Long.parseLong(mem.replace("k", "")) * 1024;
        return Long.parseLong(mem);
    }

    private void deleteDirectory(File dir) {
        if (dir.isDirectory()) {
            for (File f : dir.listFiles()) {
                deleteDirectory(f);
            }
        }
        dir.delete();
    }
}
