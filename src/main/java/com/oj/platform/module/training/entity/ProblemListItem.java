package com.oj.platform.module.training.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("problem_list_item")
public class ProblemListItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long listId;
    private Long problemId;
    private Integer sortOrder;
}
