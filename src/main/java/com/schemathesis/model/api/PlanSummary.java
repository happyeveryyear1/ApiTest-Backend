package com.schemathesis.model.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PlanSummary {
    private String planId;
    private String name;
    private String schemaSource;
    private String baseUrl;
    private String lastRunAt;
    private String lastRunId;
    private String lastRunStatus;
    private RunStatsSummary lastRunStats;
    private Double lastRunDuration;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RunStatsSummary {
        private int passed;
        private int failed;
        private int error;
        private Integer skipped;
    }
}
