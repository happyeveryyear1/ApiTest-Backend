package com.schemathesis.model.api;

import com.schemathesis.model.dto.TestPlanConfig;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateRunRequest {
    /** 使用已有计划执行时填写 */
    private String planId;
    /** 临时配置执行时填写（与 planId 二选一） */
    private TestPlanConfig config;

    public boolean hasPlanId() {
        return planId != null && !planId.isBlank();
    }

    public boolean hasConfig() {
        return config != null;
    }
}
