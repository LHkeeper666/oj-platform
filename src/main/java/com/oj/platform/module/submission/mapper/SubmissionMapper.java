package com.oj.platform.module.submission.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.oj.platform.module.submission.entity.Submission;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SubmissionMapper extends BaseMapper<Submission> {
}
