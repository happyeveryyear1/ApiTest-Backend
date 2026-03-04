package com.schemathesis.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.schemathesis.config.AiProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
@Slf4j
@RequiredArgsConstructor
public class AiAnalysisService {

    private final AiProperties aiProperties;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private static final String SYSTEM_PROMPT = """
            你是一名资深的API安全测试工程师和软件质量保障专家，拥有丰富的API模糊测试（Fuzz Testing）经验。\
            你正在分析 Schemathesis 工具生成的API模糊测试报告中的失败用例。\
            请对用户提供的API测试失败信息进行专业、精炼的分析。

            输出要求：
            - 使用中文回答
            - 使用 Markdown 格式
            - 严格按照下方模板结构输出，不要添加额外段落
            - 分析要具体、有针对性，避免泛泛而谈
            - 修复建议要给出可操作的具体方案

            输出模板：

            ### 🔍 问题摘要
            用一句简洁的话概括核心问题。

            ### 📋 详细分析

            **失败分类**：判断缺陷类型（如缺少响应头、未文档化的状态码、Schema 不一致、认证问题、服务端错误等）

            **根因分析**：分析导致此失败的可能根本原因

            **严重程度**：评估（Critical / Major / Minor / Info）并简要说明理由

            **影响评估**：该问题对 API 安全性、可靠性、合规性的潜在影响

            ### 🛠️ 修复建议
            给出具体可执行的修复方案，包括：
            - 后端代码修改建议
            - API 文档 / OpenAPI Schema 更新建议（如适用）
            - 配置调整建议（如适用）

            ### ✅ 验证方法
            修复后应如何验证问题已解决。
            """;

    public SseEmitter streamAnalysis(String method, String path,
                                     String failureMessage, String testCaseId,
                                     String failureType) {
        SseEmitter emitter = new SseEmitter(120_000L);

        executor.execute(() -> {
            try {
                String userPrompt = buildUserPrompt(method, path, failureMessage, testCaseId, failureType);
                String requestBody = buildRequestBody(userPrompt);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(aiProperties.getBaseUrl() + "/chat/completions"))
                        .header("Authorization", "Bearer " + aiProperties.getApiKey())
                        .header("Content-Type", "application/json")
                        .header("Accept", "text/event-stream")
                        .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8))
                        .timeout(Duration.ofSeconds(90))
                        .build();

                HttpResponse<java.io.InputStream> response = httpClient.send(
                        request, HttpResponse.BodyHandlers.ofInputStream());

                if (response.statusCode() != 200) {
                    String errorBody = new String(response.body().readAllBytes(), StandardCharsets.UTF_8);
                    log.error("SiliconFlow API error: status={}, body={}", response.statusCode(), errorBody);
                    emitter.send(SseEmitter.event().name("error")
                            .data("{\"error\":\"AI 服务调用失败: HTTP " + response.statusCode() + "\"}"));
                    emitter.complete();
                    return;
                }

                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.isBlank()) continue;
                        if (!line.startsWith("data: ")) continue;

                        String data = line.substring(6).trim();
                        if ("[DONE]".equals(data)) {
                            emitter.send(SseEmitter.event().name("done").data("{}"));
                            break;
                        }

                        try {
                            JsonNode node = objectMapper.readTree(data);
                            JsonNode delta = node.at("/choices/0/delta/content");
                            if (!delta.isMissingNode() && !delta.isNull()) {
                                String content = delta.asText();
                                emitter.send(SseEmitter.event()
                                        .name("chunk")
                                        .data(objectMapper.writeValueAsString(
                                                java.util.Map.of("content", content))));
                            }
                        } catch (Exception parseErr) {
                            log.debug("Skipping unparseable SSE data: {}", data);
                        }
                    }
                }
                emitter.complete();
            } catch (Exception e) {
                log.error("AI analysis stream error: {}", e.getMessage(), e);
                try {
                    emitter.send(SseEmitter.event().name("error")
                            .data("{\"error\":\"分析过程异常: " + e.getMessage() + "\"}"));
                } catch (Exception ignored) {}
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    private String buildUserPrompt(String method, String path,
                                   String failureMessage, String testCaseId,
                                   String failureType) {
        StringBuilder sb = new StringBuilder();
        sb.append("## 被测接口\n");
        sb.append("- **HTTP 方法**: ").append(method).append("\n");
        sb.append("- **请求路径**: ").append(path).append("\n");
        if (testCaseId != null && !testCaseId.isBlank()) {
            sb.append("- **Test Case ID**: ").append(testCaseId).append("\n");
        }
        sb.append("\n## 失败类型\n");
        sb.append(failureType != null && !failureType.isBlank() ? failureType : "failure");
        sb.append("\n\n## 失败详情\n```\n");
        sb.append(failureMessage != null ? failureMessage.trim() : "(无详细信息)");
        sb.append("\n```\n");
        return sb.toString();
    }

    private String buildRequestBody(String userPrompt) {
        try {
            var body = java.util.Map.of(
                    "model", aiProperties.getModel(),
                    "messages", java.util.List.of(
                            java.util.Map.of("role", "system", "content", SYSTEM_PROMPT),
                            java.util.Map.of("role", "user", "content", userPrompt)
                    ),
                    "stream", true,
                    "max_tokens", aiProperties.getMaxTokens(),
                    "temperature", aiProperties.getTemperature()
            );
            return objectMapper.writeValueAsString(body);
        } catch (Exception e) {
            throw new RuntimeException("Failed to build request body", e);
        }
    }
}
