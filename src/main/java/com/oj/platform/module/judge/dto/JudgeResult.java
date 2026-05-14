package com.oj.platform.module.judge.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class JudgeResult implements Serializable {
    private Long submissionId;
    private String verdict;
    private Integer timeUsed;
    private Integer memoryUsed;
    private String errorMsg;
    private List<CaseResult> details;
    private String compileOutput;

    @Data
    public static class CaseResult implements Serializable {
        private int caseIndex;
        private String verdict;
        private Integer timeUsed;
        private Integer memoryUsed;
    }
}
