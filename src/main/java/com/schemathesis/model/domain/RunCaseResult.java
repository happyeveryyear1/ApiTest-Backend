package com.schemathesis.model.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RunCaseResult {
    private String id;
    private String operationId;
    private String method;
    private String path;
    private String status;  // passed, failed, error, skipped
    private Double duration;
    private String check;
    private String failureMessage;
    /** Schemathesis 报告中的 Test Case ID 列表（从 failure/error message 中解析 "Test Case ID: xxx"） */
    private List<String> testCaseIds;
    /** 该用例下的所有 failure/error 条目（JUnit 中一个 testcase 可有多个 failure 子元素） */
    private List<CaseFailure> failures;
    private RequestResponse request;
    private RequestResponse response;
    private String curl;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RequestResponse {
        private String method;
        private String path;
        private Map<String, String> headers;
        private String body;
        private Integer status;  // response only
    }

    /** 单条 failure/error 信息（含从 message 中解析的 Test Case ID） */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CaseFailure {
        private String type;   // "failure" or "error"
        private String message;
        private List<String> testCaseIds;
    }
}
