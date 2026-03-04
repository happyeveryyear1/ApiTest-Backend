package com.schemathesis.controller;

import com.schemathesis.model.api.RunCaseResultDto;
import com.schemathesis.model.api.RunResponse;
import com.schemathesis.model.domain.RunCaseResult;
import com.schemathesis.service.ReportService;
import com.schemathesis.service.RunStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/runs/{runId}")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;
    private final RunStore runStore;

    @GetMapping("/summary")
    public ResponseEntity<RunResponse> getSummary(@PathVariable String runId) {
        log.info("[GET /api/runs/{runId}/summary] 请求入参: runId={}", runId);
        var run = reportService.getRunSummary(runId);
        if (run == null) {
            log.warn("[GET /api/runs/{runId}/summary] 未找到执行记录: runId={}", runId);
            return ResponseEntity.notFound().build();
        }
        log.info("[GET /api/runs/{runId}/summary] 返回执行摘要: runId={}, planId={}, status={}", runId, run.getPlanId(), run.getStatus());
        return ResponseEntity.ok(RunResponse.from(run));
    }

    @GetMapping("/cases")
    public List<RunCaseResultDto> getCases(
        @PathVariable String runId,
        @RequestParam(required = false) String status
    ) {
        log.info("[GET /api/runs/{runId}/cases] 请求入参: runId={}, status={}", runId, status);
        List<RunCaseResult> list = reportService.getRunCases(runId, status);
        List<RunCaseResultDto> result = list.stream().map(RunCaseResultDto::from).toList();
        log.info("[GET /api/runs/{runId}/cases] 返回用例列表: runId={}, 数量={}", runId, result.size());
        return result;
    }

    @GetMapping("/artifacts/{artifact}")
    public ResponseEntity<Resource> getArtifact(
        @PathVariable String runId,
        @PathVariable String artifact
    ) {
        log.info("[GET /api/runs/{runId}/artifacts/{artifact}] 请求入参: runId={}, artifact={}", runId, artifact);
        Path path = reportService.getReportArtifactPath(runId, artifact);
        if (path == null || !path.toFile().exists()) {
            log.warn("[GET /api/runs/{runId}/artifacts/{artifact}] 资源不存在: runId={}, artifact={}", runId, artifact);
            return ResponseEntity.notFound().build();
        }
        try {
            Resource resource = new UrlResource(path.toUri());
            String contentType = artifact.equalsIgnoreCase("junit")
                ? "application/xml" : "application/octet-stream";
            log.info("[GET /api/runs/{runId}/artifacts/{artifact}] 返回文件: runId={}, artifact={}, filename={}", runId, artifact, path.getFileName());
            return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + path.getFileName() + "\"")
                .body(resource);
        } catch (Exception e) {
            log.error("[GET /api/runs/{runId}/artifacts/{artifact}] 读取资源失败: runId={}, artifact={}, error={}", runId, artifact, e.getMessage());
            return ResponseEntity.notFound().build();
        }
    }
}
