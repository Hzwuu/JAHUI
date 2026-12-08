package com.moontarot.common.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * DeepSeek Provider 配置。密钥只允许来自环境变量,禁止写入配置文件或仓库。
 */
@ConfigurationProperties(prefix = "app.ai.deepseek")
public class DeepSeekProperties {

    private String baseUrl = "https://api.deepseek.com";
    private String apiKey = "";
    private String model = "";
    private int connectTimeoutSeconds = 10;
    private int overallTimeoutSeconds = 150;
    private int maxOutputTokens = 4000;
    private AiReasoningEffort reasoningEffort = AiReasoningEffort.HIGH;

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public int getConnectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) {
        this.connectTimeoutSeconds = connectTimeoutSeconds;
    }

    public int getOverallTimeoutSeconds() {
        return overallTimeoutSeconds;
    }

    public void setOverallTimeoutSeconds(int overallTimeoutSeconds) {
        this.overallTimeoutSeconds = overallTimeoutSeconds;
    }

    public int getMaxOutputTokens() {
        return maxOutputTokens;
    }

    public void setMaxOutputTokens(int maxOutputTokens) {
        this.maxOutputTokens = maxOutputTokens;
    }

    public AiReasoningEffort getReasoningEffort() {
        return reasoningEffort;
    }

    public void setReasoningEffort(AiReasoningEffort reasoningEffort) {
        this.reasoningEffort = reasoningEffort;
    }
}
