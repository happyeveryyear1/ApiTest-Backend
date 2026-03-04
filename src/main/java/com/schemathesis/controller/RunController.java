package com.schemathesis.controller;

import com.schemathesis.model.api.CreateRunRequest;
import com.schemathesis.model.api.RunResponse;
import com.schemathesis.model.domain.Run;
import com.schemathesis.model.domain.TestPlan;
import com.schemathesis.model.dto.TestPlanConfig;
import com.schemathesis.service.RunStore;
import com.schemathesis.service.SchemathesisCliRunner;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@Slf4j
@RestController
@RequestMapping("/api/runs")
@RequiredArgsConstructor
public class RunController {

    private final RunStore runStore;
    private final SchemathesisCliRunner cliRunner;

    @PostMapping
    public ResponseEntity<RunResponse> createRun(@Valid @RequestBody CreateRunRequest request) {
        log.info("[POST /api/runs] 请求入参: hasPlanId={}, hasConfig={}, planId={}",
            request.hasPlanId(), request.hasConfig(), request.hasPlanId() ? request.getPlanId() : null);
        String planId;
        String planName;
        TestPlanConfig config;

        if (request.hasPlanId()) {
            Optional<TestPlan> plan = runStore.getPlan(request.getPlanId());
            if (plan.isEmpty()) {
                log.warn("[POST /api/runs] 未找到测试计划: planId={}", request.getPlanId());
                return ResponseEntity.notFound().build();
            }
            planId = plan.get().getId();
            planName = plan.get().getName();
            config = plan.get().getConfig();
        } else if (request.hasConfig()) {
            config = request.getConfig();
            planId = config.getId() != null ? config.getId() : "ad-hoc";
            planName = config.getName() != null ? config.getName() : "Ad-hoc run";
        } else {
            log.warn("[POST /api/runs] 请求体无效: 缺少 planId 或 config");
            return ResponseEntity.badRequest().build();
        }

        Run run = runStore.createRun(planId, planName);
        RunResponse response = RunResponse.from(run);
        response.setRunId(run.getRunId());

        cliRunner.startRunAsync(run.getRunId(), planId, planName, config);
        log.info("[POST /api/runs] 已创建并启动执行: runId={}, planId={}, planName={}", run.getRunId(), planId, planName);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{runId}")
    public ResponseEntity<RunResponse> getRun(@PathVariable String runId) {
        log.info("[GET /api/runs/{runId}] 请求入参: runId={}", runId);
        Optional<Run> runOpt = Optional.ofNullable(runStore.getRun(runId));
        if (runOpt.isEmpty()) {
            log.warn("[GET /api/runs/{runId}] 未找到执行记录: runId={}", runId);
            return ResponseEntity.notFound().build();
        }
        log.info("[GET /api/runs/{runId}] 返回执行详情: runId={}, status={}", runId, runOpt.get().getStatus());
        return ResponseEntity.ok(RunResponse.from(runOpt.get()));
    }

    @GetMapping
    public List<RunResponse> listRuns(
        @RequestParam(required = false) String planId,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String from,
        @RequestParam(required = false) String to
    ) {
        log.info("[GET /api/runs] 请求入参: planId={}, status={}, from={}, to={}", planId, status, from, to);
        java.time.Instant fromInst = from != null && !from.isBlank()
            ? java.time.Instant.parse(from) : null;
        java.time.Instant toInst = to != null && !to.isBlank()
            ? java.time.Instant.parse(to) : null;
        List<RunResponse> result = runStore.listRuns(planId, status, fromInst, toInst).stream()
            .map(RunResponse::from)
            .toList();
        log.info("[GET /api/runs] 返回执行列表: 数量={}", result.size());
        return result;
    }
}
