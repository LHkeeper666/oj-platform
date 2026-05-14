package com.oj.platform.module.contest.dto;

import lombok.Data;

import java.util.List;

@Data
public class RankingItem {
    private Long userId;
    private String username;
    private Integer solvedCount;
    private Integer penalty;
    private Integer totalScore;
    private List<ProblemResult> problemResults;

    @Data
    public static class ProblemResult {
        private Long problemId;
        private String alias;
        private Integer attemptCount;
        private Boolean solved;
        private Integer solveTime;
        private Integer score;
    }
}
