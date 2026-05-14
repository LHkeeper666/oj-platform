package com.oj.platform.module.problem.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.oj.platform.common.PageResult;
import com.oj.platform.common.exception.BusinessException;
import com.oj.platform.module.problem.dto.ProblemDetailResp;
import com.oj.platform.module.problem.dto.ProblemListReq;
import com.oj.platform.module.problem.dto.ProblemSaveReq;
import com.oj.platform.module.problem.entity.*;
import com.oj.platform.module.problem.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProblemService extends ServiceImpl<ProblemMapper, Problem> {

    private final ProblemTagMapper problemTagMapper;
    private final ProblemTagRelMapper problemTagRelMapper;
    private final TestCaseMapper testCaseMapper;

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
}
