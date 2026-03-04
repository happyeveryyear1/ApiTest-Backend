package com.schemathesis.model.domain;

import com.schemathesis.model.dto.TestPlanConfig;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TestPlan {
    private String id;
    private String name;
    private TestPlanConfig config;
    private Instant createdAt;
    private Instant updatedAt;

    public String getSchemaSourceDisplay() {
        if (config == null || config.getSchema() == null) return "";
        var s = config.getSchema();
        if ("url".equals(s.getType())) return s.getUrl();
        if ("file".equals(s.getType())) return "file:" + (s.getFileId() != null ? s.getFileId() : "");
        return "";
    }
}
