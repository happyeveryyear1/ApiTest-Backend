package com.schemathesis.model.api;

import com.schemathesis.model.domain.Run;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RunResponse {
    private String runId;
    private String planId;
    private String planName;
    private String status;
    private String startedAt;
    private String finishedAt;
    private Double durationSeconds;
    private Object phases;
    private RunStatsDto stats;
    private String reportDir;
    private String logTail;
    /** 状态说明：便于区分「测试完成、部分用例未通过」与「执行异常」 */
    private String statusMessage;

    public static RunResponse from(Run run) {
        if (run == null) return null;
        RunResponse r = new RunResponse();
        r.setRunId(run.getRunId());
        r.setPlanId(run.getPlanId());
        r.setPlanName(run.getPlanName());
        String status = run.getStatus() != null ? run.getStatus().name().toLowerCase() : null;
        r.setStatus(status);
        r.setStatusMessage(statusMessage(run.getStatus(), run.getStats()));
        r.setStartedAt(run.getStartedAt() != null ? run.getStartedAt().toString() : null);
        r.setFinishedAt(run.getFinishedAt() != null ? run.getFinishedAt().toString() : null);
        r.setDurationSeconds(run.getDurationSeconds());
        r.setPhases(run.getPhases());
        if (run.getStats() != null) {
            r.setStats(new RunStatsDto(
                run.getStats().getTotal(),
                run.getStats().getPassed(),
                run.getStats().getFailed(),
                run.getStats().getError(),
                run.getStats().getSkipped()
            ));
        }
        r.setReportDir(run.getReportDir());
        r.setLogTail(run.getLogTail());
        return r;
    }

    private static String statusMessage(com.schemathesis.model.domain.RunStatus s,
                                        com.schemathesis.model.domain.RunStats stats) {
        if (s == null) return null;
        return switch (s) {
            case PASSED -> hasFailures(stats) ? "部分用例未通过" : "全部通过";
            case FAILED -> "部分用例未通过";
            case ERROR -> "执行异常（环境或 Schemathesis 错误）";
            case CANCELLED -> "已取消（如超时）";
            case QUEUED, RUNNING -> "运行中";
        };
    }

    private static boolean hasFailures(com.schemathesis.model.domain.RunStats stats) {
        return stats != null && (stats.getFailed() > 0 || stats.getError() > 0);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RunStatsDto {
        private int total;
        private int passed;
        private int failed;
        private int error;
        private int skipped;
    }
}
