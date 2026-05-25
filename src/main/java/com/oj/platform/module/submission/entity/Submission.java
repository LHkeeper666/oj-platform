package com.oj.platform.module.submission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("submission")
public class Submission {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long problemId;
    private Long contestId;
    private String language;
    private String code;
    private String verdict;
    private Integer timeUsed;
    private Integer memoryUsed;
    private String errorMsg;
    private String judgeDetail;
    private String compileOutput;
    private LocalDateTime createdAt;
}
