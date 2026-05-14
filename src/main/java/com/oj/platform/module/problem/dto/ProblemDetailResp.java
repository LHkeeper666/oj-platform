package com.oj.platform.module.problem.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ProblemDetailResp {
    private Long id;
    private String title;
    private String description;
    private String inputDesc;
    private String outputDesc;
    private String hint;
    private Integer difficulty;
    private Integer timeLimit;
    private Integer memoryLimit;
    private Long creatorId;
    private LocalDateTime createdAt;
    private List<String> tags;
}
