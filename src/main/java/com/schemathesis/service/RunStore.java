package com.schemathesis.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.schemathesis.entity.RunEntity;
import com.schemathesis.entity.TestPlanEntity;
import com.schemathesis.mapper.RunMapper;
import com.schemathesis.mapper.TestPlanMapper;
import com.schemathesis.model.domain.Run;
import com.schemathesis.model.domain.RunStats;
import com.schemathesis.model.domain.RunStatus;
import com.schemathesis.model.domain.TestPlan;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;

@Component
public class RunStore {

    private final TestPlanMapper testPlanMapper;
    private final RunMapper runMapper;

    public RunStore(TestPlanMapper testPlanMapper, RunMapper runMapper) {
        this.testPlanMapper = testPlanMapper;
        this.runMapper = runMapper;
    }

    public TestPlan savePlan(TestPlan plan) {
        Instant now = Instant.now();
        boolean isNew = plan.getId() == null || plan.getId().isBlank();
        if (isNew) {
            plan.setId(UUID.randomUUID().toString());
            plan.setCreatedAt(now);
        }
        plan.setUpdatedAt(now);

        TestPlanEntity entity = TestPlanEntity.fromTestPlan(plan);
        if (isNew) {
            testPlanMapper.insert(entity);
        } else {
            testPlanMapper.updateById(entity);
        }
        return plan;
    }

    public Optional<TestPlan> getPlan(String id) {
        TestPlanEntity entity = testPlanMapper.selectById(id);
        return Optional.ofNullable(entity).map(TestPlanEntity::toTestPlan);
    }

    public List<TestPlan> listPlans() {
        return testPlanMapper.selectList(null)
                .stream()
                .map(TestPlanEntity::toTestPlan)
                .toList();
    }

    public void deletePlan(String id) {
        testPlanMapper.deleteById(id);
    }

    public Run createRun(String planId, String planName) {
        String runId = UUID.randomUUID().toString();
        Run run = new Run();
        run.setRunId(runId);
        run.setPlanId(planId);
        run.setPlanName(planName);
        run.setStatus(RunStatus.QUEUED);
        run.setStartedAt(Instant.now());
        run.setStats(new RunStats(0, 0, 0, 0, 0));

        runMapper.insert(RunEntity.fromRun(run));
        return run;
    }

    public Run getRun(String runId) {
        RunEntity entity = runMapper.selectById(runId);
        return entity != null ? entity.toRun() : null;
    }

    public void updateRun(String runId, Consumer<Run> updater) {
        RunEntity entity = runMapper.selectById(runId);
        if (entity != null) {
            Run run = entity.toRun();
            updater.accept(run);
            runMapper.updateById(RunEntity.fromRun(run));
        }
    }

    public List<Run> listRuns(String planId, String status, Instant from, Instant to) {
        QueryWrapper<RunEntity> qw = new QueryWrapper<>();
        if (planId != null && !planId.isBlank()) {
            qw.eq("plan_id", planId);
        }
        if (status != null && !status.isBlank()) {
            qw.eq("status", status.toUpperCase());
        }
        if (from != null) {
            qw.ge("started_at", from);
        }
        if (to != null) {
            qw.le("started_at", to);
        }
        qw.orderByDesc("started_at");

        return runMapper.selectList(qw)
                .stream()
                .map(RunEntity::toRun)
                .toList();
    }

    public String getLastRunId(String planId) {
        return runMapper.selectLatestRunIdByPlanId(planId);
    }
}
