package com.oj.platform.module.contest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ContestSaveReq {
    @NotBlank(message = "比赛名称不能为空")
    private String title;

    private String description;

    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;

    private String type = "ACM";

    private List<ContestProblemItem> problems;

    @Data
    public static class ContestProblemItem {
        private Long problemId;
        private String alias;
        private Integer sortOrder;
    }
}
