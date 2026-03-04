package com.schemathesis.controller;

import com.schemathesis.service.AiAnalysisService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiAnalysisController {

    private final AiAnalysisService aiAnalysisService;

    @PostMapping(value = "/analyze-failure", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter analyzeFailure(@RequestBody AnalyzeFailureRequest request) {
        log.info("[POST /api/ai/analyze-failure] method={}, path={}, testCaseId={}",
                request.getMethod(), request.getPath(), request.getTestCaseId());
        return aiAnalysisService.streamAnalysis(
                request.getMethod(),
                request.getPath(),
                request.getFailureMessage(),
                request.getTestCaseId(),
                request.getFailureType()
        );
    }

    @Data
    public static class AnalyzeFailureRequest {
        private String method;
        private String path;
        private String failureMessage;
        private String testCaseId;
        private String failureType;
    }
}
