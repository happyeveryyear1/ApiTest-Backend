package com.schemathesis.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.schemathesis.model.domain.TestPlan;
import com.schemathesis.model.dto.TestPlanConfig;
import com.schemathesis.typehandler.TestPlanConfigTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "test_plan", autoResultMap = true)
public class TestPlanEntity {

    @TableId("id")
    private String id;

    private String name;

    @TableField(value = "config_json", typeHandler = TestPlanConfigTypeHandler.class)
    private TestPlanConfig configJson;

    private Instant createdAt;
    private Instant updatedAt;

    public TestPlan toTestPlan() {
        TestPlan plan = new TestPlan();
        plan.setId(id);
        plan.setName(name);
        plan.setConfig(configJson);
        plan.setCreatedAt(createdAt);
        plan.setUpdatedAt(updatedAt);
        return plan;
    }

    public static TestPlanEntity fromTestPlan(TestPlan plan) {
        TestPlanEntity entity = new TestPlanEntity();
        entity.setId(plan.getId());
        entity.setName(plan.getName());
        entity.setConfigJson(plan.getConfig());
        entity.setCreatedAt(plan.getCreatedAt());
        entity.setUpdatedAt(plan.getUpdatedAt());
        return entity;
    }
}
