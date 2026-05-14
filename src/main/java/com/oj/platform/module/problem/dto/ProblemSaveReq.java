package com.oj.platform.module.problem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class ProblemSaveReq {
    @NotBlank(message = "标题不能为空")
    private String title;

    @NotBlank(message = "题目描述不能为空")
    private String description;

    private String inputDesc;
    private String outputDesc;
    private String hint;

    @NotNull(message = "难度不能为空")
    private Integer difficulty;

    private Integer timeLimit = 1000;
    private Integer memoryLimit = 256000;

    private List<Long> tagIds;
}
