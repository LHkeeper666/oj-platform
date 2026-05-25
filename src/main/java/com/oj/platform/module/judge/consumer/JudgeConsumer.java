package com.oj.platform.module.judge.consumer;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oj.platform.common.config.RabbitMQConfig;
import com.oj.platform.module.judge.dto.JudgeResult;
import com.oj.platform.module.judge.dto.JudgeTask;
import com.oj.platform.module.judge.sandbox.SandboxService;
import com.oj.platform.module.problem.entity.Problem;
import com.oj.platform.module.problem.entity.TestCase;
import com.oj.platform.module.problem.mapper.ProblemMapper;
import com.oj.platform.module.problem.mapper.TestCaseMapper;
import com.oj.platform.module.submission.entity.Submission;
import com.oj.platform.module.submission.mapper.SubmissionMapper;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JudgeConsumer {

    private final SubmissionMapper submissionMapper;
    private final ProblemMapper problemMapper;
    private final TestCaseMapper testCaseMapper;
    @Lazy
    private final SandboxService sandboxService;
    @Value("${judge.docker.sandbox-image:oj-sandbox:latest}")
    private String sandboxImage;

    private final MinioClient minioClient;
    private final ObjectMapper objectMapper;

    private static final String BUCKET = "test-cases";

    @RabbitListener(queues = RabbitMQConfig.JUDGE_QUEUE)
    public void onJudgeTask(JudgeTask task) {
        log.info("Received judge task: submissionId={}", task.getSubmissionId());

        // Update status to judging (we keep PENDING for simplicity, add JUDGING status if needed)
        Submission submission = submissionMapper.selectById(task.getSubmissionId());
        if (submission == null) {
            log.error("Submission not found: {}", task.getSubmissionId());
            return;
        }

        // Get problem info
        Problem problem = problemMapper.selectById(task.getProblemId());
        if (problem == null) {
            updateSubmission(task.getSubmissionId(), "SE", 0, 0, "Problem not found", null, null);
            return;
        }

        // Get test cases
        List<TestCase> testCases = testCaseMapper.selectList(
                new LambdaQueryWrapper<TestCase>()
                        .eq(TestCase::getProblemId, task.getProblemId())
                        .orderByAsc(TestCase::getSortOrder));

        if (testCases.isEmpty()) {
            updateSubmission(task.getSubmissionId(), "SE", 0, 0, "No test cases", null, null);
            return;
        }

        // Read test case contents from MinIO
        List<String[]> cases = new ArrayList<>();
        try {
            for (TestCase tc : testCases) {
                String input = readFromMinio(tc.getInputPath());
                String output = readFromMinio(tc.getOutputPath());
                cases.add(new String[]{input, output});
            }
        } catch (Exception e) {
            log.error("Failed to read test cases", e);
            updateSubmission(task.getSubmissionId(), "SE", 0, 0, "Failed to read test cases", null, null);
            return;
        }

        // Execute in sandbox
        String image = getDockerImage(task.getLanguage());
        JudgeResult result = sandboxService.execute(
                task.getLanguage(), task.getCode(), image,
                problem.getTimeLimit(), cases);
        result.setSubmissionId(task.getSubmissionId());

        // Update submission result
        try {
            updateSubmission(task.getSubmissionId(), result.getVerdict(),
                    result.getTimeUsed(), result.getMemoryUsed(),
                    result.getErrorMsg(), objectMapper.writeValueAsString(result.getDetails()),
                    result.getCompileOutput());
        } catch (JsonProcessingException e) {
            updateSubmission(task.getSubmissionId(), result.getVerdict(),
                    result.getTimeUsed(), result.getMemoryUsed(),
                    result.getErrorMsg(), null, result.getCompileOutput());
        }
    }

    private String readFromMinio(String path) throws Exception {
        try (var stream = minioClient.getObject(
                GetObjectArgs.builder().bucket(BUCKET).object(path).build())) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private void updateSubmission(Long submissionId, String verdict,
                                   int time, int memory, String error,
                                   String detail, String compileOutput) {
        Submission s = new Submission();
        s.setId(submissionId);
        s.setVerdict(verdict);
        s.setTimeUsed(time);
        s.setMemoryUsed(memory);
        s.setErrorMsg(error);
        s.setJudgeDetail(detail);
        s.setCompileOutput(compileOutput);
        submissionMapper.updateById(s);
    }

    private String getDockerImage(String language) {
        return sandboxImage;
    }
}
