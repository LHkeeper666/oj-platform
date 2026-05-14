package com.oj.platform.module.submission.controller;

import com.oj.platform.common.PageResult;
import com.oj.platform.common.Result;
import com.oj.platform.common.util.UserContext;
import com.oj.platform.module.submission.dto.SubmitReq;
import com.oj.platform.module.submission.dto.SubmissionResp;
import com.oj.platform.module.submission.service.SubmissionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/submission")
@RequiredArgsConstructor
@Tag(name = "提交与判题")
public class SubmissionController {

    private final SubmissionService submissionService;

    @PostMapping
    @Operation(summary = "提交代码")
    public Result<Long> submit(@Valid @RequestBody SubmitReq req) {
        Long id = submissionService.submit(UserContext.getUserId(), req);
        return Result.ok(id);
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询判题结果")
    public Result<SubmissionResp> getSubmission(@PathVariable Long id) {
        return Result.ok(submissionService.getSubmission(id));
    }

    @GetMapping("/list")
    @Operation(summary = "提交记录列表")
    public Result<PageResult<SubmissionResp>> list(
            @RequestParam(required = false) Long problemId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(submissionService.listSubmissions(UserContext.getUserId(), problemId, page, size));
    }
}
