package com.schemathesis.controller;

import com.schemathesis.model.api.PlanSummary;
import com.schemathesis.model.domain.Run;
import com.schemathesis.model.domain.TestPlan;
import com.schemathesis.model.dto.TestPlanConfig;
import com.schemathesis.service.RunStore;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanController {

    private final RunStore runStore;

    @GetMapping
    public List<PlanSummary> listPlans() {
        log.info("[GET /api/plans] 请求列表");
        List<PlanSummary> result = runStore.listPlans().stream()
            .map(this::toSummary)
            .collect(Collectors.toList());
        log.info("[GET /api/plans] 返回计划列表: 数量={}", result.size());
        return result;
    }

    @GetMapping("/{id}")
    public ResponseEntity<TestPlanConfig> getPlan(@PathVariable String id) {
        log.info("[GET /api/plans/{id}] 请求入参: id={}", id);
        Optional<TestPlan> planOpt = runStore.getPlan(id);
        if (planOpt.isEmpty()) {
            log.warn("[GET /api/plans/{id}] 未找到测试计划: id={}", id);
            return ResponseEntity.notFound().build();
        }
        log.info("[GET /api/plans/{id}] 返回计划配置: id={}, name={}", id, planOpt.get().getName());
        return ResponseEntity.ok(planOpt.get().getConfig());
    }

    @GetMapping("/{id}/full")
    public ResponseEntity<TestPlan> getPlanFull(@PathVariable String id) {
        log.info("[GET /api/plans/{id}/full] 请求入参: id={}", id);
        Optional<TestPlan> planOpt = runStore.getPlan(id);
        if (planOpt.isEmpty()) {
            log.warn("[GET /api/plans/{id}/full] 未找到测试计划: id={}", id);
            return ResponseEntity.notFound().build();
        }
        log.info("[GET /api/plans/{id}/full] 返回完整计划: id={}, name={}", id, planOpt.get().getName());
        return ResponseEntity.ok(planOpt.get());
    }

    @PostMapping
    public ResponseEntity<TestPlan> createPlan(@Valid @RequestBody TestPlanConfig config) {
        log.info("[POST /api/plans] 请求入参: name={}, schemaType={}", config.getName(),
            config.getSchema() != null ? config.getSchema().getType() : null);
        TestPlan plan = new TestPlan();
        plan.setName(config.getName());
        plan.setConfig(config);
        plan = runStore.savePlan(plan);
        if (config.getId() == null) config.setId(plan.getId());
        log.info("[POST /api/plans] 已创建测试计划: id={}, name={}", plan.getId(), plan.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(plan);
    }

    @PutMapping("/{id}")
    public ResponseEntity<TestPlan> updatePlan(@PathVariable String id, @Valid @RequestBody TestPlanConfig config) {
        log.info("[PUT /api/plans/{id}] 请求入参: id={}, name={}", id, config.getName());
        Optional<TestPlan> existing = runStore.getPlan(id);
        if (existing.isEmpty()) {
            log.warn("[PUT /api/plans/{id}] 未找到测试计划: id={}", id);
            return ResponseEntity.notFound().build();
        }
        TestPlan plan = existing.get();
        plan.setName(config.getName());
        plan.setConfig(config);
        plan = runStore.savePlan(plan);
        log.info("[PUT /api/plans/{id}] 已更新测试计划: id={}, name={}", id, plan.getName());
        return ResponseEntity.ok(plan);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePlan(@PathVariable String id) {
        log.info("[DELETE /api/plans/{id}] 请求入参: id={}", id);
        if (runStore.getPlan(id).isEmpty()) {
            log.warn("[DELETE /api/plans/{id}] 未找到测试计划: id={}", id);
            return ResponseEntity.notFound().build();
        }
        runStore.deletePlan(id);
        log.info("[DELETE /api/plans/{id}] 已删除测试计划: id={}", id);
        return ResponseEntity.noContent().build();
    }

    private PlanSummary toSummary(TestPlan plan) {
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
    }
}
