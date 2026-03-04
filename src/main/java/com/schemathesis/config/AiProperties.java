package com.schemathesis.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "ai")
public class AiProperties {
    private String baseUrl = "https://api.siliconflow.cn/v1";
    private String apiKey;
    private String model = "deepseek-ai/DeepSeek-V3";
    private int maxTokens = 2048;
    private double temperature = 0.3;
}
