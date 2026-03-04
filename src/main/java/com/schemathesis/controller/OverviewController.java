package com.schemathesis.controller;

import com.schemathesis.model.api.OverviewMetrics;
import com.schemathesis.model.api.PlanSummary;
import com.schemathesis.model.domain.Run;
import com.schemathesis.service.RunStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/overview")
@RequiredArgsConstructor
public class OverviewController {

    private final RunStore runStore;

    @GetMapping("/plans")
    public List<PlanSummary> listPlansForOverview(
        @RequestParam(required = false) String from,
        @RequestParam(required = false) String to,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String name
    ) {
        log.info("[GET /api/overview/plans] 请求入参: from={}, to={}, status={}, name={}", from, to, status, name);
        List<PlanSummary> list = runStore.listPlans().stream()
            .map(plan -> {
                PlanSummary s = new PlanSummary();
                s.setPlanId(plan.getId());
                s.setName(plan.getName());
                s.setSchemaSource(plan.getSchemaSourceDisplay());
                s.setBaseUrl(plan.getConfig() != null ? plan.getConfig().getBaseUrl() : null);
                String lastRunId = runStore.getLastRunId(plan.getId());
                if (lastRunId != null) {
                    Run last = runStore.getRun(lastRunId);
                    if (last != null) {
                        s.setLastRunAt(last.getStartedAt() != null ? last.getStartedAt().toString() : null);
                        s.setLastRunId(lastRunId);
                        s.setLastRunStatus(last.getStatus() != null ? last.getStatus().name().toLowerCase() : null);
                        s.setLastRunDuration(last.getDurationSeconds());
                        if (last.getStats() != null) {
                            s.setLastRunStats(new PlanSummary.RunStatsSummary(
                                last.getStats().getPassed(),
                                last.getStats().getFailed(),
                                last.getStats().getError(),
                                last.getStats().getSkipped()
                            ));
                        }
                    }
                }
                return s;
            })
            .collect(Collectors.toList());
        if (name != null && !name.isBlank()) {
            list = list.stream().filter(p -> p.getName() != null && p.getName().contains(name)).toList();
        }
        if (status != null && !status.isBlank()) {
            list = list.stream().filter(p -> status.equalsIgnoreCase(p.getLastRunStatus())).toList();
        }
        log.info("[GET /api/overview/plans] 返回计划列表, 数量={}", list.size());
        return list;
    }

    @GetMapping("/metrics")
    public OverviewMetrics getMetrics(
        @RequestParam(required = false) String from,
        @RequestParam(required = false) String to
    ) {
        log.info("[GET /api/overview/metrics] 请求入参: from={}, to={}", from, to);
        Instant fromInst = from != null && !from.isBlank() ? Instant.parse(from) : null;
        Instant toInst = to != null && !to.isBlank() ? Instant.parse(to) : null;
        List<Run> runs = runStore.listRuns(null, null, fromInst, toInst);

        long totalRuns = runs.size();
        long totalTests = 0, totalFailures = 0, totalErrors = 0;
        double totalDuration = 0;
        for (Run r : runs) {
            if (r.getStats() != null) {
                totalTests += r.getStats().getTotal();
                totalFailures += r.getStats().getFailed();
                totalErrors += r.getStats().getError();
            }
            if (r.getDurationSeconds() != null) {
                totalDuration += r.getDurationSeconds();
            }
        }
        OverviewMetrics m = new OverviewMetrics();
        m.setTotalPlans(runStore.listPlans().size());
        m.setTotalRuns(totalRuns);
        m.setTotalTests(totalTests);
        m.setTotalFailures(totalFailures);
        m.setTotalErrors(totalErrors);
        m.setAvgDurationSeconds(totalRuns > 0 ? totalDuration / totalRuns : 0);

        List<OverviewMetrics.TrendPoint> trend = runs.stream()
            .filter(r -> r.getStartedAt() != null)
            .collect(Collectors.groupingBy(r -> r.getStartedAt().atZone(ZoneOffset.UTC).toLocalDate().toString()))
            .entrySet().stream()
            .sorted(java.util.Map.Entry.comparingByKey())
            .map(e -> new OverviewMetrics.TrendPoint(
                e.getKey(),
                e.getValue().size(),
                e.getValue().stream().filter(r -> r.getStats() != null).mapToInt(r -> r.getStats().getFailed() + r.getStats().getError()).sum()
            ))
            .toList();
        m.setTrend(trend);
        log.info("[GET /api/overview/metrics] 返回概览指标: totalPlans={}, totalRuns={}, totalTests={}, totalFailures={}, totalErrors={}, trendPoints={}",
            m.getTotalPlans(), m.getTotalRuns(), m.getTotalTests(), m.getTotalFailures(), m.getTotalErrors(),
            trend != null ? trend.size() : 0);
        return m;
    }
}
