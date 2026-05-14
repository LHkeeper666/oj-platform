package com.oj.platform.module.problem.controller;

import com.oj.platform.common.PageResult;
import com.oj.platform.common.Result;
import com.oj.platform.common.annotation.RequireRole;
import com.oj.platform.common.util.UserContext;
import com.oj.platform.module.problem.dto.ProblemDetailResp;
import com.oj.platform.module.problem.dto.ProblemListReq;
import com.oj.platform.module.problem.dto.ProblemSaveReq;
import com.oj.platform.module.problem.service.ProblemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/problem")
@RequiredArgsConstructor
@Tag(name = "题目模块")
public class ProblemController {

    private final ProblemService problemService;

    @GetMapping("/list")
    @Operation(summary = "题目列表")
    public Result<PageResult<ProblemDetailResp>> list(ProblemListReq req) {
        return Result.ok(problemService.listProblems(req));
    }

    @GetMapping("/{id}")
    @Operation(summary = "题目详情")
    public Result<ProblemDetailResp> detail(@PathVariable Long id) {
        return Result.ok(problemService.getProblemDetail(id));
    }

    @PostMapping
    @RequireRole("ADMIN")
    @Operation(summary = "创建题目（管理员）")
    public Result<Long> create(@Valid @RequestBody ProblemSaveReq req) {
        Long id = problemService.createProblem(UserContext.getUserId(), req);
        return Result.ok(id);
    }

    @PutMapping("/{id}")
    @RequireRole("ADMIN")
    @Operation(summary = "修改题目（管理员）")
    public Result<?> update(@PathVariable Long id, @Valid @RequestBody ProblemSaveReq req) {
        problemService.updateProblem(id, req);
        return Result.ok();
    }
}
