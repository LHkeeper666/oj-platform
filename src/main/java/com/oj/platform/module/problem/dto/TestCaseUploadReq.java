package com.oj.platform.module.problem.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class TestCaseUploadReq {
    @NotNull(message = "测试用例不能为空")
    private List<TestCaseItem> testCases;

    @Data
    public static class TestCaseItem {
        @NotBlank(message = "输入不能为空")
        private String input;
        @NotBlank(message = "输出不能为空")
        private String output;
        private Boolean isSample = false;
        private Integer sortOrder = 0;
    }
}
