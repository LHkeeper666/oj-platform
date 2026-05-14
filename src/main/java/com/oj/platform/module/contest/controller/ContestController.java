package com.oj.platform.module.contest.controller;

import com.oj.platform.common.PageResult;
import com.oj.platform.common.Result;
import com.oj.platform.common.annotation.RequireRole;
import com.oj.platform.common.util.UserContext;
import com.oj.platform.module.contest.dto.ContestResp;
import com.oj.platform.module.contest.dto.ContestSaveReq;
import com.oj.platform.module.contest.dto.RankingItem;
import com.oj.platform.module.contest.service.ContestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/contest")
@RequiredArgsConstructor
@Tag(name = "比赛模块")
public class ContestController {

    private final ContestService contestService;

    @GetMapping("/list")
    @Operation(summary = "比赛列表")
    public Result<PageResult<ContestResp>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(contestService.listContests(page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "比赛详情")
    public Result<ContestResp> detail(@PathVariable Long id) {
        return Result.ok(contestService.getContestDetail(id, UserContext.getUserId()));
    }

    @PostMapping
    @RequireRole("ADMIN")
    @Operation(summary = "创建比赛（管理员）")
    public Result<Long> create(@Valid @RequestBody ContestSaveReq req) {
        return Result.ok(contestService.createContest(UserContext.getUserId(), req));
    }

    @PostMapping("/{id}/register")
    @Operation(summary = "报名比赛")
    public Result<?> register(@PathVariable Long id) {
        contestService.register(id, UserContext.getUserId());
        return Result.ok();
    }

    @GetMapping("/{id}/ranking")
    @Operation(summary = "比赛排行榜")
    public Result<List<RankingItem>> ranking(@PathVariable Long id) {
        return Result.ok(contestService.getRanking(id));
    }
}
