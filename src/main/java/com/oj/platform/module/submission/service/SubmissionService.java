package com.oj.platform.module.submission.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.oj.platform.common.PageResult;
import com.oj.platform.common.config.RabbitMQConfig;
import com.oj.platform.common.exception.BusinessException;
import com.oj.platform.module.judge.dto.JudgeTask;
import com.oj.platform.module.problem.entity.Problem;
import com.oj.platform.module.problem.mapper.ProblemMapper;
import com.oj.platform.module.submission.dto.SubmitReq;
import com.oj.platform.module.submission.dto.SubmissionResp;
import com.oj.platform.module.submission.entity.Submission;
import com.oj.platform.module.submission.mapper.SubmissionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SubmissionService extends ServiceImpl<SubmissionMapper, Submission> {

    private final ProblemMapper problemMapper;
    private final RabbitTemplate rabbitTemplate;

    public Long submit(Long userId, SubmitReq req) {
        Problem problem = problemMapper.selectById(req.getProblemId());
        if (problem == null || problem.getIsPublic() == 0) {
            throw new BusinessException(404, "题目不存在");
        }

        // Validate language
        List<String> supported = List.of("JAVA", "PYTHON", "CPP", "C");
        if (!supported.contains(req.getLanguage().toUpperCase())) {
            throw new BusinessException(400, "不支持的语言: " + req.getLanguage());
        }

        Submission submission = new Submission();
        submission.setUserId(userId);
        submission.setProblemId(req.getProblemId());
        submission.setContestId(req.getContestId());
        submission.setLanguage(req.getLanguage().toUpperCase());
        submission.setCode(req.getCode());
        submission.setVerdict("PENDING");
        save(submission);

        // Send to judge queue
        JudgeTask task = new JudgeTask();
        task.setSubmissionId(submission.getId());
        task.setProblemId(req.getProblemId());
        task.setLanguage(req.getLanguage().toUpperCase());
        task.setCode(req.getCode());
        task.setTimeLimit(problem.getTimeLimit());
        task.setMemoryLimit(problem.getMemoryLimit());
        rabbitTemplate.convertAndSend(RabbitMQConfig.JUDGE_QUEUE, task);

        return submission.getId();
    }

    public PageResult<SubmissionResp> listSubmissions(Long userId, Long problemId, int page, int size) {
        LambdaQueryWrapper<Submission> wrapper = new LambdaQueryWrapper<>();
        if (userId != null) {
            wrapper.eq(Submission::getUserId, userId);
        }
        if (problemId != null) {
            wrapper.eq(Submission::getProblemId, problemId);
        }
        wrapper.orderByDesc(Submission::getCreatedAt);

        Page<Submission> result = page(new Page<>(page, size), wrapper);

        List<SubmissionResp> records = result.getRecords().stream().map(s -> {
            SubmissionResp resp = new SubmissionResp();
            resp.setId(s.getId());
            resp.setProblemId(s.getProblemId());
            resp.setContestId(s.getContestId());
            resp.setLanguage(s.getLanguage());
            resp.setVerdict(s.getVerdict());
            resp.setTimeUsed(s.getTimeUsed());
            resp.setMemoryUsed(s.getMemoryUsed());
            resp.setErrorMsg(s.getErrorMsg());
            resp.setCompileOutput(s.getCompileOutput());
            resp.setJudgeDetail(s.getJudgeDetail());
            resp.setCreatedAt(s.getCreatedAt());
            return resp;
        }).toList();

        return new PageResult<>(records, result.getTotal(), page, size);
    }

    public SubmissionResp getSubmission(Long id) {
        Submission s = getById(id);
        if (s == null) {
            throw new BusinessException(404, "提交记录不存在");
        }

        Problem problem = problemMapper.selectById(s.getProblemId());

        SubmissionResp resp = new SubmissionResp();
        resp.setId(s.getId());
        resp.setProblemId(s.getProblemId());
        resp.setProblemTitle(problem != null ? problem.getTitle() : null);
        resp.setContestId(s.getContestId());
        resp.setLanguage(s.getLanguage());
        resp.setVerdict(s.getVerdict());
        resp.setTimeUsed(s.getTimeUsed());
        resp.setMemoryUsed(s.getMemoryUsed());
        resp.setErrorMsg(s.getErrorMsg());
        resp.setCompileOutput(s.getCompileOutput());
        resp.setJudgeDetail(s.getJudgeDetail());
        resp.setCreatedAt(s.getCreatedAt());
        return resp;
    }
}
