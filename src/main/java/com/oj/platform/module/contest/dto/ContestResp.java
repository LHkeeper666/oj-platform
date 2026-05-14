package com.oj.platform.module.contest.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ContestResp {
    private Long id;
    private String title;
    private String description;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String type;
    private String status;
    private Long creatorId;
    private LocalDateTime createdAt;
    private List<ProblemItem> problems;
    private Boolean registered;

    @Data
    public static class ProblemItem {
        private Long problemId;
        private String title;
        private String alias;
        private Integer sortOrder;
        private Integer difficulty;
    }
}
