package com.oj.platform.module.problem.dto;

import lombok.Data;

@Data
public class TestCaseResp {
    private Long id;
    private Long problemId;
    private String inputPath;
    private String outputPath;
    private Boolean isSample;
    private Integer sortOrder;
}
