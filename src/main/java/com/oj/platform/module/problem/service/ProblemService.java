package com.oj.platform.module.problem.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.oj.platform.common.PageResult;
import com.oj.platform.common.exception.BusinessException;
import com.oj.platform.module.problem.dto.ProblemDetailResp;
import com.oj.platform.module.problem.dto.ProblemListReq;
import com.oj.platform.module.problem.dto.ProblemSaveReq;
import com.oj.platform.module.problem.dto.TestCaseResp;
import com.oj.platform.module.problem.dto.TestCaseUploadReq;
import com.oj.platform.module.problem.entity.*;
import com.oj.platform.module.problem.mapper.*;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProblemService extends ServiceImpl<ProblemMapper, Problem> {

    private final ProblemTagMapper problemTagMapper;
    private final ProblemTagRelMapper problemTagRelMapper;
    private final TestCaseMapper testCaseMapper;
    private final MinioClient minioClient;

    @Value("${minio.bucket:test-cases}")
    private String bucket;

    @Transactional
    public Long createProblem(Long creatorId, ProblemSaveReq req) {
        Problem problem = new Problem();
        problem.setTitle(req.getTitle());
        problem.setDescription(req.getDescription());
        problem.setInputDesc(req.getInputDesc());
        problem.setOutputDesc(req.getOutputDesc());
        problem.setHint(req.getHint());
        problem.setDifficulty(req.getDifficulty());
        problem.setTimeLimit(req.getTimeLimit());
        problem.setMemoryLimit(req.getMemoryLimit());
        problem.setCreatorId(creatorId);
        save(problem);

        if (req.getTagIds() != null) {
            for (Long tagId : req.getTagIds()) {
                ProblemTagRel rel = new ProblemTagRel();
                rel.setProblemId(problem.getId());
                rel.setTagId(tagId);
                problemTagRelMapper.insert(rel);
            }
        }

        return problem.getId();
    }

    @Transactional
    public void updateProblem(Long problemId, ProblemSaveReq req) {
        Problem problem = getById(problemId);
        if (problem == null) {
            throw new BusinessException(404, "题目不存在");
        }

        problem.setTitle(req.getTitle());
        problem.setDescription(req.getDescription());
        problem.setInputDesc(req.getInputDesc());
        problem.setOutputDesc(req.getOutputDesc());
        problem.setHint(req.getHint());
        problem.setDifficulty(req.getDifficulty());
        problem.setTimeLimit(req.getTimeLimit());
        problem.setMemoryLimit(req.getMemoryLimit());
        updateById(problem);

        // Update tags: delete old, insert new
        problemTagRelMapper.delete(
                new LambdaQueryWrapper<ProblemTagRel>().eq(ProblemTagRel::getProblemId, problemId));
        if (req.getTagIds() != null) {
            for (Long tagId : req.getTagIds()) {
                ProblemTagRel rel = new ProblemTagRel();
                rel.setProblemId(problemId);
                rel.setTagId(tagId);
                problemTagRelMapper.insert(rel);
            }
        }
    }

    public PageResult<ProblemDetailResp> listProblems(ProblemListReq req) {
        LambdaQueryWrapper<Problem> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Problem::getIsPublic, 1);

        if (req.getKeyword() != null && !req.getKeyword().isBlank()) {
            wrapper.like(Problem::getTitle, req.getKeyword());
        }
        if (req.getDifficulty() != null) {
            wrapper.eq(Problem::getDifficulty, req.getDifficulty());
        }

        Page<Problem> page = page(new Page<>(req.getPage(), req.getSize()), wrapper);

        List<ProblemDetailResp> records = page.getRecords().stream().map(p -> {
            ProblemDetailResp resp = new ProblemDetailResp();
            resp.setId(p.getId());
            resp.setTitle(p.getTitle());
            resp.setDifficulty(p.getDifficulty());
            resp.setTimeLimit(p.getTimeLimit());
            resp.setMemoryLimit(p.getMemoryLimit());
            resp.setCreatedAt(p.getCreatedAt());
            return resp;
        }).toList();

        return new PageResult<>(records, page.getTotal(), req.getPage(), req.getSize());
    }

    public ProblemDetailResp getProblemDetail(Long problemId) {
        Problem problem = getById(problemId);
        if (problem == null) {
            throw new BusinessException(404, "题目不存在");
        }

        ProblemDetailResp resp = new ProblemDetailResp();
        resp.setId(problem.getId());
        resp.setTitle(problem.getTitle());
        resp.setDescription(problem.getDescription());
        resp.setInputDesc(problem.getInputDesc());
        resp.setOutputDesc(problem.getOutputDesc());
        resp.setHint(problem.getHint());
        resp.setDifficulty(problem.getDifficulty());
        resp.setTimeLimit(problem.getTimeLimit());
        resp.setMemoryLimit(problem.getMemoryLimit());
        resp.setCreatorId(problem.getCreatorId());
        resp.setCreatedAt(problem.getCreatedAt());

        // Get tags
        List<ProblemTagRel> rels = problemTagRelMapper.selectList(
                new LambdaQueryWrapper<ProblemTagRel>().eq(ProblemTagRel::getProblemId, problemId));
        if (!rels.isEmpty()) {
            List<Long> tagIds = rels.stream().map(ProblemTagRel::getTagId).toList();
            List<ProblemTag> tags = problemTagMapper.selectBatchIds(tagIds);
            resp.setTags(tags.stream().map(ProblemTag::getName).toList());
        }

        return resp;
    }

    // ---- test case management ----

    @Transactional
    public void uploadTestCases(Long problemId, TestCaseUploadReq req) {
        if (getById(problemId) == null) {
            throw new BusinessException(404, "题目不存在");
        }
        ensureBucket();

        int baseOrder = getMaxSortOrder(problemId) + 1;
        for (int i = 0; i < req.getTestCases().size(); i++) {
            TestCaseUploadReq.TestCaseItem item = req.getTestCases().get(i);
            int order = item.getSortOrder() != null ? item.getSortOrder() : baseOrder + i;

            String inputPath = problemId + "/input/" + order + ".in";
            String outputPath = problemId + "/output/" + order + ".out";

            try {
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(inputPath)
                        .stream(new ByteArrayInputStream(item.getInput().getBytes(StandardCharsets.UTF_8)),
                                item.getInput().getBytes(StandardCharsets.UTF_8).length, -1)
                        .contentType("text/plain")
                        .build());

                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(outputPath)
                        .stream(new ByteArrayInputStream(item.getOutput().getBytes(StandardCharsets.UTF_8)),
                                item.getOutput().getBytes(StandardCharsets.UTF_8).length, -1)
                        .contentType("text/plain")
                        .build());
            } catch (Exception e) {
                throw new BusinessException(500, "上传测试用例文件失败: " + e.getMessage());
            }

            TestCase tc = new TestCase();
            tc.setProblemId(problemId);
            tc.setInputPath(inputPath);
            tc.setOutputPath(outputPath);
            tc.setIsSample(item.getIsSample() != null && item.getIsSample() ? 1 : 0);
            tc.setSortOrder(order);
            testCaseMapper.insert(tc);
        }
    }

    @Transactional
    public void deleteTestCases(Long problemId) {
        List<TestCase> cases = testCaseMapper.selectList(
                new LambdaQueryWrapper<TestCase>().eq(TestCase::getProblemId, problemId));
        for (TestCase tc : cases) {
            try {
                minioClient.removeObject(RemoveObjectArgs.builder()
                        .bucket(bucket).object(tc.getInputPath()).build());
                minioClient.removeObject(RemoveObjectArgs.builder()
                        .bucket(bucket).object(tc.getOutputPath()).build());
            } catch (Exception e) {
                log.warn("Failed to delete MinIO object for test case {}", tc.getId(), e);
            }
        }
        testCaseMapper.delete(new LambdaQueryWrapper<TestCase>().eq(TestCase::getProblemId, problemId));
    }

    public List<TestCaseResp> listTestCases(Long problemId) {
        List<TestCase> cases = testCaseMapper.selectList(
                new LambdaQueryWrapper<TestCase>()
                        .eq(TestCase::getProblemId, problemId)
                        .orderByAsc(TestCase::getSortOrder));
        return cases.stream().map(tc -> {
            TestCaseResp r = new TestCaseResp();
            r.setId(tc.getId());
            r.setProblemId(tc.getProblemId());
            r.setInputPath(tc.getInputPath());
            r.setOutputPath(tc.getOutputPath());
            r.setIsSample(tc.getIsSample() == 1);
            r.setSortOrder(tc.getSortOrder());
            return r;
        }).toList();
    }

    private int getMaxSortOrder(Long problemId) {
        List<TestCase> cases = testCaseMapper.selectList(
                new LambdaQueryWrapper<TestCase>()
                        .eq(TestCase::getProblemId, problemId)
                        .orderByDesc(TestCase::getSortOrder)
                        .last("LIMIT 1"));
        return cases.isEmpty() ? -1 : cases.get(0).getSortOrder();
    }

    private void ensureBucket() {
        try {
            boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
        } catch (Exception e) {
            throw new BusinessException(500, "MinIO 存储初始化失败: " + e.getMessage());
        }
    }
}
