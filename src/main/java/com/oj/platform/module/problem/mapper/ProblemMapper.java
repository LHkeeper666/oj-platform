package com.oj.platform.module.problem.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oj.platform.module.problem.entity.Problem;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ProblemMapper extends BaseMapper<Problem> {
}
