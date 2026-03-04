package com.schemathesis.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TestPlanConfig {
    private String id;

    @NotBlank
    private String name;

    @NotNull
    @Valid
    private SchemaSource schema;

    private String baseUrl;

    private Object workers;  // Integer 1-64 or "auto"

    private List<String> phases;  // examples, coverage, fuzzing, stateful

    private List<String> suppressHealthCheck;
    private Object warnings;  // "off" or list of missing_auth, missing_test_data, validation_mismatch

    private List<String> checks;
    private List<String> excludeChecks;
    private Integer maxFailures;
    private Boolean continueOnFailure;
    private Double maxResponseTime;

    private Double waitForSchema;

    private FilterConfig filters;
    private NetworkConfig network;
    private GenerationConfig generation;
    private ReportConfig report;
}
