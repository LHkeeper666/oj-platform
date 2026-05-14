package com.oj.platform.module.training.controller;

import com.oj.platform.common.PageResult;
import com.oj.platform.common.Result;
import com.oj.platform.common.annotation.RequireRole;
import com.oj.platform.common.util.UserContext;
import com.oj.platform.module.training.dto.ProblemListResp;
import com.oj.platform.module.training.dto.ProblemListSaveReq;
import com.oj.platform.module.training.service.TrainingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/training")
@RequiredArgsConstructor
@Tag(name = "训练模块")
public class TrainingController {

    private final TrainingService trainingService;

    @GetMapping("/list")
    @Operation(summary = "题单列表")
    public Result<PageResult<ProblemListResp>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(trainingService.listProblemLists(page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "题单详情")
    public Result<ProblemListResp> detail(@PathVariable Long id) {
        return Result.ok(trainingService.getListDetail(id));
    }

    @PostMapping
    @RequireRole("ADMIN")
    @Operation(summary = "创建题单（管理员）")
    public Result<Long> create(@Valid @RequestBody ProblemListSaveReq req) {
        return Result.ok(trainingService.createList(UserContext.getUserId(), req));
    }

    @PutMapping("/{id}")
    @RequireRole("ADMIN")
    @Operation(summary = "修改题单（管理员）")
    public Result<?> update(@PathVariable Long id, @Valid @RequestBody ProblemListSaveReq req) {
        trainingService.updateList(id, req);
        return Result.ok();
    }
}
