package com.oj.platform.module.training.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.util.List;

@Data
public class ProblemListSaveReq {
    @NotBlank(message = "标题不能为空")
    private String title;

    private String description;

    private List<ListItem> problems;

    @Data
    public static class ListItem {
        private Long problemId;
        private Integer sortOrder;
    }
}
