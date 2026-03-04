package com.schemathesis.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.schemathesis.model.domain.PhaseInfo;
import com.schemathesis.model.domain.Run;
import com.schemathesis.model.domain.RunStats;
import com.schemathesis.model.domain.RunStatus;
import com.schemathesis.typehandler.PhaseInfoListTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "run", autoResultMap = true)
public class RunEntity {

    @TableId("run_id")
    private String runId;

    private String planId;
    private String planName;
    private String status;
    private Instant startedAt;
    private Instant finishedAt;
    private Double durationSeconds;

    @TableField(value = "phases_json", typeHandler = PhaseInfoListTypeHandler.class)
    private List<PhaseInfo> phasesJson;

    private Integer statsTotal;
    private Integer statsPassed;
    private Integer statsFailed;
    private Integer statsError;
    private Integer statsSkipped;
    private String reportDir;
    private String logTail;

    public Run toRun() {
        Run run = new Run();
        run.setRunId(runId);
        run.setPlanId(planId);
        run.setPlanName(planName);
        run.setStatus(status != null ? RunStatus.valueOf(status) : null);
        run.setStartedAt(startedAt);
        run.setFinishedAt(finishedAt);
        run.setDurationSeconds(durationSeconds);
        run.setPhases(phasesJson);
        run.setStats(new RunStats(
                statsTotal != null ? statsTotal : 0,
                statsPassed != null ? statsPassed : 0,
                statsFailed != null ? statsFailed : 0,
                statsError != null ? statsError : 0,
                statsSkipped != null ? statsSkipped : 0
        ));
        run.setReportDir(reportDir);
        run.setLogTail(logTail);
        return run;
    }

    public static RunEntity fromRun(Run run) {
        RunEntity entity = new RunEntity();
        entity.setRunId(run.getRunId());
        entity.setPlanId(run.getPlanId());
        entity.setPlanName(run.getPlanName());
        entity.setStatus(run.getStatus() != null ? run.getStatus().name() : null);
        entity.setStartedAt(run.getStartedAt());
        entity.setFinishedAt(run.getFinishedAt());
        entity.setDurationSeconds(run.getDurationSeconds());
        entity.setPhasesJson(run.getPhases());
        if (run.getStats() != null) {
            entity.setStatsTotal(run.getStats().getTotal());
            entity.setStatsPassed(run.getStats().getPassed());
            entity.setStatsFailed(run.getStats().getFailed());
            entity.setStatsError(run.getStats().getError());
            entity.setStatsSkipped(run.getStats().getSkipped());
        }
        entity.setReportDir(run.getReportDir());
        entity.setLogTail(run.getLogTail());
        return entity;
    }
}
