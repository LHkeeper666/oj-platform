package com.oj.platform.module.problem.controller;

import com.oj.platform.common.PageResult;
import com.oj.platform.common.Result;
import com.oj.platform.common.annotation.RequireRole;
import com.oj.platform.common.util.UserContext;
import com.oj.platform.module.problem.dto.ProblemDetailResp;
import com.oj.platform.module.problem.dto.ProblemListReq;
import com.oj.platform.module.problem.dto.ProblemSaveReq;
import com.oj.platform.module.problem.dto.TestCaseResp;
import com.oj.platform.module.problem.dto.TestCaseUploadReq;
import com.oj.platform.module.problem.service.ProblemService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @PostMapping("/{id}/testcases")
    @RequireRole("ADMIN")
    @Operation(summary = "上传测试用例（管理员）")
    public Result<?> uploadTestCases(@PathVariable Long id,
                                     @Valid @RequestBody TestCaseUploadReq req) {
        problemService.uploadTestCases(id, req);
        return Result.ok();
    }

    @DeleteMapping("/{id}/testcases")
    @RequireRole("ADMIN")
    @Operation(summary = "删除所有测试用例（管理员）")
    public Result<?> deleteTestCases(@PathVariable Long id) {
        problemService.deleteTestCases(id);
        return Result.ok();
    }

    @GetMapping("/{id}/testcases")
    @RequireRole("ADMIN")
    @Operation(summary = "查看测试用例列表（管理员）")
    public Result<List<TestCaseResp>> listTestCases(@PathVariable Long id) {
        return Result.ok(problemService.listTestCases(id));
    }
}
