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
public class FilterConfig {
    private List<String> includePath;
    private List<String> includeMethod;
    private List<String> includeTag;
    private List<String> includeOperationId;
    private List<String> excludePath;
    private List<String> excludeMethod;
    private List<String> excludeTag;
    private List<String> excludeOperationId;
    private String includePathRegex;
    private String includeMethodRegex;
    private String includeTagRegex;
    private String includeOperationIdRegex;
    private String excludePathRegex;
    private String excludeMethodRegex;
    private String excludeTagRegex;
    private String excludeOperationIdRegex;
    private String includeBy;
    private String excludeBy;
    private Boolean excludeDeprecated;
}
