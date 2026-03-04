package com.schemathesis.model.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GenerationConfig {
    private String mode;           // positive, negative, all
    private Integer maxExamples;
    private Integer seed;
    private Boolean noShrink;
    private Boolean generationDeterministic;
    private Boolean generationAllowX00;
    private String generationCodec;
    private Boolean generationWithSecurityParameters;
    private Boolean generationUniqueInputs;
    private String generationDatabase;  // none, :memory:, or path
}
