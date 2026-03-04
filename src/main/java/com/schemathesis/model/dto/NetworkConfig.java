package com.schemathesis.model.dto;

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
public class NetworkConfig {
    private List<HeaderEntry> headers;
    private String auth;           // "user:pass" - 敏感信息仅后端存储
    private String proxy;
    private Object tlsVerify;      // Boolean or String path to CA
    private String rateLimit;     // e.g. "100/m", "5/s"
    private Integer maxRedirects;
    private Double requestTimeout;
    private String requestCert;
    private String requestCertKey;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class HeaderEntry {
        private String name;
        private String value;
    }
}
