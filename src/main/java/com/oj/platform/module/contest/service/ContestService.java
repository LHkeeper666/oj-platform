package com.oj.platform.module.contest.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oj.platform.common.PageResult;
import com.oj.platform.common.exception.BusinessException;
import com.oj.platform.module.contest.dto.*;
import com.oj.platform.module.contest.entity.Contest;
import com.oj.platform.module.contest.entity.ContestProblem;
import com.oj.platform.module.contest.entity.ContestRegistration;
import com.oj.platform.module.contest.mapper.ContestMapper;
import com.oj.platform.module.contest.mapper.ContestProblemMapper;
import com.oj.platform.module.contest.mapper.ContestRegistrationMapper;
import com.oj.platform.module.problem.entity.Problem;
import com.oj.platform.module.problem.mapper.ProblemMapper;
import com.oj.platform.module.submission.entity.Submission;
import com.oj.platform.module.submission.mapper.SubmissionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ContestService extends ServiceImpl<ContestMapper, Contest> {

    private final ContestProblemMapper contestProblemMapper;
    private final ContestRegistrationMapper contestRegistrationMapper;
    private final ProblemMapper problemMapper;
    private final SubmissionMapper submissionMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    @Transactional
    public Long createContest(Long creatorId, ContestSaveReq req) {
        if (req.getEndTime().isBefore(req.getStartTime())) {
            throw new BusinessException("结束时间不能早于开始时间");
        }

        Contest contest = new Contest();
        contest.setTitle(req.getTitle());
        contest.setDescription(req.getDescription());
        contest.setStartTime(req.getStartTime());
        contest.setEndTime(req.getEndTime());
        contest.setType(req.getType().toUpperCase());
        contest.setStatus("PENDING");
        contest.setCreatorId(creatorId);
        save(contest);

        if (req.getProblems() != null) {
            for (int i = 0; i < req.getProblems().size(); i++) {
                ContestSaveReq.ContestProblemItem item = req.getProblems().get(i);
                ContestProblem cp = new ContestProblem();
                cp.setContestId(contest.getId());
                cp.setProblemId(item.getProblemId());
                cp.setAlias(item.getAlias() != null ? item.getAlias() :
                        String.valueOf((char) ('A' + i)));
                cp.setSortOrder(item.getSortOrder() != null ? item.getSortOrder() : i);
                contestProblemMapper.insert(cp);
            }
        }

        return contest.getId();
    }

    public PageResult<ContestResp> listContests(int page, int size) {
        LambdaQueryWrapper<Contest> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Contest::getIsPublic, 1).orderByDesc(Contest::getStartTime);
        Page<Contest> result = page(new Page<>(page, size), wrapper);

        List<ContestResp> records = result.getRecords().stream().map(this::toContestResp).toList();
        return new PageResult<>(records, result.getTotal(), page, size);
    }

    public ContestResp getContestDetail(Long contestId, Long userId) {
        Contest contest = getById(contestId);
        if (contest == null) {
            throw new BusinessException(404, "比赛不存在");
        }
        ContestResp resp = toContestResp(contest);

        // Check if registered
        Long count = contestRegistrationMapper.selectCount(
                new LambdaQueryWrapper<ContestRegistration>()
                        .eq(ContestRegistration::getContestId, contestId)
                        .eq(ContestRegistration::getUserId, userId));
        resp.setRegistered(count > 0);

        return resp;
    }

    public void register(Long contestId, Long userId) {
        Contest contest = getById(contestId);
        if (contest == null) {
            throw new BusinessException(404, "比赛不存在");
        }
        if (LocalDateTime.now().isBefore(contest.getStartTime())) {
            throw new BusinessException("比赛尚未开始");
        }
        if (LocalDateTime.now().isAfter(contest.getEndTime())) {
            throw new BusinessException("比赛已结束");
        }

        Long count = contestRegistrationMapper.selectCount(
                new LambdaQueryWrapper<ContestRegistration>()
                        .eq(ContestRegistration::getContestId, contestId)
                        .eq(ContestRegistration::getUserId, userId));
        if (count > 0) {
            throw new BusinessException("已报名");
        }

        ContestRegistration reg = new ContestRegistration();
        reg.setContestId(contestId);
        reg.setUserId(userId);
        contestRegistrationMapper.insert(reg);
    }

    public void updateRanking(Long contestId, Long userId, Long problemId, String verdict,
                               int problemIndex, LocalDateTime submitTime) {
        if (!"AC".equals(verdict)) {
            return;
        }

        String rankingKey = "contest:ranking:" + contestId;
        // ACM mode: score = solvedCount * 10000 - penaltyMinutes
        // Each wrong submission before AC adds 20 minutes penalty
        Contest contest = getById(contestId);
        if (!"ACM".equals(contest.getType())) {
            return;
        }

        Duration penalty = Duration.between(contest.getStartTime(), submitTime);
        long penaltyMinutes = penalty.toMinutes();

        // Count wrong submissions before this AC
        long wrongAttempts = submissionMapper.selectCount(
                new LambdaQueryWrapper<Submission>()
                        .eq(Submission::getContestId, contestId)
                        .eq(Submission::getUserId, userId)
                        .eq(Submission::getProblemId, problemId)
                        .ne(Submission::getVerdict, "AC")
        );

        long score = 10000 - (penaltyMinutes + wrongAttempts * 20);
        redisTemplate.opsForZSet().add(rankingKey, userId.toString(), score);
    }

    public List<RankingItem> getRanking(Long contestId) {
        String rankingKey = "contest:ranking:" + contestId;
        Set<ZSetOperations.TypedTuple<Object>> tuples =
                redisTemplate.opsForZSet().reverseRangeWithScores(rankingKey, 0, -1);

        if (tuples == null || tuples.isEmpty()) {
            return Collections.emptyList();
        }

        List<RankingItem> ranking = new ArrayList<>();
        for (ZSetOperations.TypedTuple<Object> tuple : tuples) {
            Long userId = Long.parseLong(tuple.getValue().toString());
            RankingItem item = new RankingItem();
            item.setUserId(userId);
            item.setTotalScore(tuple.getScore().intValue());
            ranking.add(item);
        }

        return ranking;
    }

    private ContestResp toContestResp(Contest contest) {
        ContestResp resp = new ContestResp();
        resp.setId(contest.getId());
        resp.setTitle(contest.getTitle());
        resp.setDescription(contest.getDescription());
        resp.setStartTime(contest.getStartTime());
        resp.setEndTime(contest.getEndTime());
        resp.setType(contest.getType());
        resp.setStatus(contest.getStatus());
        resp.setCreatorId(contest.getCreatorId());
        resp.setCreatedAt(contest.getCreatedAt());

        // Get contest problems
        List<ContestProblem> cps = contestProblemMapper.selectList(
                new LambdaQueryWrapper<ContestProblem>()
                        .eq(ContestProblem::getContestId, contest.getId())
                        .orderByAsc(ContestProblem::getSortOrder));

        if (!cps.isEmpty()) {
            List<Long> problemIds = cps.stream().map(ContestProblem::getProblemId).toList();
            List<Problem> problems = problemMapper.selectBatchIds(problemIds);
            Map<Long, Problem> problemMap = problems.stream()
                    .collect(Collectors.toMap(Problem::getId, p -> p));

            resp.setProblems(cps.stream().map(cp -> {
                ContestResp.ProblemItem item = new ContestResp.ProblemItem();
                item.setProblemId(cp.getProblemId());
                item.setAlias(cp.getAlias());
                item.setSortOrder(cp.getSortOrder());
                Problem p = problemMap.get(cp.getProblemId());
                if (p != null) {
                    item.setTitle(p.getTitle());
                    item.setDifficulty(p.getDifficulty());
                }
                return item;
            }).toList());
        }

        return resp;
    }
}
