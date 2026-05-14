package com.oj.platform.module.judge.sandbox;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.model.*;
import com.oj.platform.module.judge.dto.JudgeResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.io.*;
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

    private final DockerClient dockerClient;

    public JudgeResult execute(String language, String code, String image,
                                int timeLimitMs, List<String[]> testCases) {
        String workDirId = UUID.randomUUID().toString().substring(0, 8);
        Path workspace = Path.of(System.getProperty("java.io.tmpdir"), "oj-judge", workDirId);

        try {
            Files.createDirectories(workspace);

            // Write code file
            String fileName = getFileName(language);
            Path codeFile = workspace.resolve(fileName);
            Files.writeString(codeFile, code);

            // Write test case files
            for (int i = 0; i < testCases.size(); i++) {
                String[] tc = testCases.get(i);
                Files.writeString(workspace.resolve(i + ".in"), tc[0]);
                Files.writeString(workspace.resolve(i + ".out"), tc[1]);
            }

            // Write run script
            Path runScript = workspace.resolve("run.sh");
            Files.writeString(runScript, generateRunScript(language, testCases.size()));
            runScript.toFile().setExecutable(true);

            // Create and start container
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

            // Wait with timeout
            try {
                dockerClient.waitContainerCmd(container.getId())
                        .start()
                        .awaitCompletion(timeLimitMs + 5000, TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                dockerClient.killContainerCmd(container.getId()).exec();
                return buildResult(null, "TLE", 0, 0, "Time Limit Exceeded", null);
            }

            // Read results
            JudgeResult result = parseResults(workspace, testCases.size());
            cleanupContainer(container.getId());
            return result;

        } catch (Exception e) {
            log.error("Judge execution error", e);
            return buildResult(null, "SE", 0, 0, e.getMessage(), null);
        } finally {
            try {
                deleteDirectory(workspace.toFile());
            } catch (Exception ignored) {}
        }
    }

    private String generateRunScript(String language, int caseCount) {
        StringBuilder sb = new StringBuilder("#!/bin/sh\nset -e\n");
        switch (language.toUpperCase()) {
            case "PYTHON" -> sb.append("for i in $(seq 0 ").append(caseCount - 1)
                    .append("); do\n  python main.py < $i.in > $i.actual 2> $i.err\n  echo $? > $i.exit\ndone\n");
            case "CPP", "C" -> sb.append("g++ -O2 -std=c++17 main.cpp -o main 2>compile.err || "
                    + "(cat compile.err >&2 && exit 1)\n")
                    .append("for i in $(seq 0 ").append(caseCount - 1)
                    .append("); do\n  timeout ").append("10 ./main < $i.in > $i.actual 2> $i.err; echo $? > $i.exit\ndone\n");
            case "JAVA" -> sb.append("javac Main.java 2>compile.err || (cat compile.err >&2 && exit 1)\n")
                    .append("for i in $(seq 0 ").append(caseCount - 1)
                    .append("); do\n  timeout 10 java Main < $i.in > $i.actual 2> $i.err; echo $? > $i.exit\ndone\n");
            default -> throw new IllegalArgumentException("Unsupported language: " + language);
        }
        return sb.toString();
    }

    private JudgeResult parseResults(Path workspace, int caseCount) throws IOException {
        List<JudgeResult.CaseResult> details = new ArrayList<>();
        int maxTime = 0, maxMemory = 0;
        String finalVerdict = "AC";

        for (int i = 0; i < caseCount; i++) {
            JudgeResult.CaseResult cr = new JudgeResult.CaseResult();
            cr.setCaseIndex(i);

            Path actualFile = workspace.resolve(i + ".actual");
            Path expectedFile = workspace.resolve(i + ".out");
            Path errFile = workspace.resolve(i + ".err");
            Path exitFile = workspace.resolve(i + ".exit");

            if (!Files.exists(actualFile)) {
                cr.setVerdict("RE");
                finalVerdict = "RE";
                details.add(cr);
                continue;
            }

            int exitCode = Files.exists(exitFile) ?
                    Integer.parseInt(Files.readString(exitFile).trim()) : -1;
            if (exitCode == 124 || exitCode == 137) {
                cr.setVerdict("TLE");
                finalVerdict = "TLE";
                details.add(cr);
                continue;
            }
            // 137 = killed by OOM killer
            if (exitCode == 137) {
                cr.setVerdict("MLE");
                finalVerdict = "MLE";
                details.add(cr);
                continue;
            }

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

            cr.setTimeUsed(0);
            cr.setMemoryUsed(0);
            details.add(cr);
        }

        return buildResult(details, finalVerdict, maxTime, maxMemory, null, null);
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
