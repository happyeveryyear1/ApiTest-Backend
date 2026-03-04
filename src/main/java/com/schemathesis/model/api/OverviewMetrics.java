package com.schemathesis.model.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OverviewMetrics {
    private long totalPlans;
    private long totalRuns;
    private long totalTests;
    private long totalFailures;
    private long totalErrors;
    private double avgDurationSeconds;
    private List<TrendPoint> trend;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TrendPoint {
        private String date;
        private long runs;
        private long failures;
    }
}
