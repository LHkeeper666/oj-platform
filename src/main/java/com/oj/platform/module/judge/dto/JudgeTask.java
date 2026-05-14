package com.oj.platform.module.judge.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class JudgeTask implements Serializable {
    private Long submissionId;
    private Long problemId;
    private String language;
    private String code;
    private Integer timeLimit;
    private Integer memoryLimit;
}
