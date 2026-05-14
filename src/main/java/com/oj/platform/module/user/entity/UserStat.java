package com.oj.platform.module.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("user_stat")
public class UserStat {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Integer submissionCount;
    private Integer acCount;
    private Integer easyAc;
    private Integer mediumAc;
    private Integer hardAc;
}
