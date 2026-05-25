package com.oj.platform.module.submission.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SubmissionResp {
    private Long id;
    private Long problemId;
    private String problemTitle;
    private Long contestId;
    private String language;
    private String verdict;
    private Integer timeUsed;
    private Integer memoryUsed;
    private String errorMsg;
    private String compileOutput;
    private String judgeDetail;
    private LocalDateTime createdAt;
}
