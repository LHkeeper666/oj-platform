package com.oj.platform.module.problem.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oj.platform.module.problem.entity.TestCase;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TestCaseMapper extends BaseMapper<TestCase> {
}
