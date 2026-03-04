package com.schemathesis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.schemathesis.entity.TestPlanEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface TestPlanMapper extends BaseMapper<TestPlanEntity> {
}
