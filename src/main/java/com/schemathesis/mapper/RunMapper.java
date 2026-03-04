package com.schemathesis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.schemathesis.entity.RunEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface RunMapper extends BaseMapper<RunEntity> {

    @Select("SELECT run_id FROM run WHERE plan_id = #{planId} ORDER BY started_at DESC LIMIT 1")
    String selectLatestRunIdByPlanId(String planId);
}
