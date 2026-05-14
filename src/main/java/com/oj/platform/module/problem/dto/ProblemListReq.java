package com.oj.platform.module.problem.dto;

import lombok.Data;

@Data
public class ProblemListReq {
    private Integer page = 1;
    private Integer size = 20;
    private String keyword;
    private Integer difficulty;
    private Long tagId;
}
