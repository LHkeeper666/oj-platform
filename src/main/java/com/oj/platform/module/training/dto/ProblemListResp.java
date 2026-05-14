package com.oj.platform.module.training.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ProblemListResp {
    private Long id;
    private String title;
    private String description;
    private Long creatorId;
    private LocalDateTime createdAt;
    private List<ProblemItem> problems;

    @Data
    public static class ProblemItem {
        private Long problemId;
        private String title;
        private Integer difficulty;
        private Integer sortOrder;
    }
}
