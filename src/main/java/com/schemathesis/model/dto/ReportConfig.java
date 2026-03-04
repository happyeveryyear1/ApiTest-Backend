package com.schemathesis.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportConfig {
    private List<String> report;   // junit, ndjson, har, vcr
    private String reportDir;
    private String reportJunitPath;
    private String reportNdjsonPath;
    private String reportHarPath;
    private String reportVcrPath;
    private Boolean outputSanitize;
    private Boolean outputTruncate;
}
