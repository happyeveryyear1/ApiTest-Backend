package com.schemathesis.model.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Run {
    private String runId;
    private String planId;
    private String planName;
    private RunStatus status;
    private Instant startedAt;
    private Instant finishedAt;
    private Double durationSeconds;
    private List<PhaseInfo> phases;
    private RunStats stats;
    /** 本次 run 的报告目录（JUnit/NDJSON 等文件所在） */
    private String reportDir;
    /** 原始 stdout/stderr 摘要（可选） */
    private String logTail;
}
