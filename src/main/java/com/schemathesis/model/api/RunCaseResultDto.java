package com.schemathesis.model.api;

import com.schemathesis.model.domain.RunCaseResult;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RunCaseResultDto {
    private String id;
    private String operationId;
    private String method;
    private String path;
    private String status;
    private Double duration;
    private String check;
    private String failureMessage;
    /** Schemathesis 报告中的 Test Case ID 列表 */
    private List<String> testCaseIds;
    /** 该用例下的所有 failure/error 条目 */
    private List<RunCaseResult.CaseFailure> failures;
    private RunCaseResult.RequestResponse request;
    private RunCaseResult.RequestResponse response;
    private String curl;

    public static RunCaseResultDto from(RunCaseResult c) {
        if (c == null) return null;
        return new RunCaseResultDto(
            c.getId(), c.getOperationId(), c.getMethod(), c.getPath(),
            c.getStatus(), c.getDuration(), c.getCheck(), c.getFailureMessage(),
            c.getTestCaseIds(), c.getFailures(), c.getRequest(), c.getResponse(), c.getCurl()
        );
    }
}
