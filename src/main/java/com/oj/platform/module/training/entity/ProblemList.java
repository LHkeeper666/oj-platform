package com.oj.platform.module.training.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("problem_list")
public class ProblemList {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String title;
    private String description;
    private Long creatorId;
    private Integer isPublic;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
