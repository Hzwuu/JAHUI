package com.moontarot.common.ai;

import com.moontarot.common.enums.InterpretationErrorCode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * DeepSeek Responses API 适配器。
 *
 * <p>只负责一次非流式调用:请求映射、整体超时、HTTP 错误分类与响应解析。
 * 不实现重试、异步 Worker、路由或数据库访问。
 */
@Component
public class DeepSeekProvider implements AiProvider {

    private final DeepSeekProperties properties;
    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;
    private final DeepSeekResponseParser responseParser;

    public DeepSeekProvider(DeepSeekProperties properties, JsonMapper jsonMapper,
                            @Qualifier("aiHttpClient") HttpClient httpClient,
                            DeepSeekResponseParser responseParser) {
        this.properties = properties;
        this.jsonMapper = jsonMapper;
        this.httpClient = httpClient;
        this.responseParser = responseParser;
    }

    @Override
    public String providerId() {
        return "deepseek";
    }

    @Override
    public AiProviderResponse generate(AiProviderRequest request, Duration overallTimeout) {
        ensureConfigured();
        Duration timeout = normalizeTimeout(overallTimeout);

        HttpRequest httpRequest;
        try {
            httpRequest = HttpRequest.newBuilder(URI.create(responsesUrl()))
                    .timeout(timeout)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .POST(HttpRequest.BodyPublishers.ofString(
                            buildRequestBody(request), StandardCharsets.UTF_8))
                    .build();
        } catch (RuntimeException e) {
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 服务配置无效", false, e);
        }

        org.slf4j.LoggerFactory.getLogger(DeepSeekProvider.class).info("DeepSeek request started");
        CompletableFuture<HttpResponse<String>> future = httpClient.sendAsync(
                httpRequest, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        HttpResponse<String> response;
        try {
            response = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new AiProviderException(InterpretationErrorCode.TIMEOUT,
                    "AI 请求超时", true, e);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            throw new AiProviderException(InterpretationErrorCode.INTERRUPTED,
                    "AI 请求被中断", false, e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof HttpTimeoutException) {
                throw new AiProviderException(InterpretationErrorCode.TIMEOUT,
                        "AI 请求超时", true, cause);
            }
            if (cause instanceof IOException) {
                throw new AiProviderException(InterpretationErrorCode.NETWORK,
                        "AI 服务网络连接失败", true, cause);
            }
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 服务调用失败", false, cause);
        }

        int status = response.statusCode();
        org.slf4j.LoggerFactory.getLogger(DeepSeekProvider.class).info("DeepSeek response HTTP={}", status);
        if (status != 200) {
            throw mapHttpError(status);
        }

        AiProviderResponse parsed = responseParser.parse(response.body());
        org.slf4j.LoggerFactory.getLogger(DeepSeekProvider.class).info("DeepSeek parsed finishState={}", parsed.finishState());
        if (parsed.model() == null || parsed.model().isBlank()) {
            return new AiProviderResponse(parsed.contentJson(), parsed.finishState(),
                    parsed.providerFinishReason(), parsed.usage(), parsed.providerRequestId(),
                    properties.getModel());
        }
        return parsed;
    }

    private String buildRequestBody(AiProviderRequest request) {
        Object schema;
        try {
            schema = jsonMapper.readValue(request.outputJsonSchema(), Object.class);
        } catch (RuntimeException e) {
            throw new AiProviderException(InterpretationErrorCode.INVALID_OUTPUT,
                    "输出 Schema 配置无效", false, e);
        }

        Map<String, Object> format = new LinkedHashMap<>();
        format.put("type", "json_schema");
        format.put("name", "jahui_interpretation");
        format.put("schema", schema);

        Map<String, Object> message = new LinkedHashMap<>();
        message.put("type", "message");
        message.put("role", "user");
        message.put("content", List.of(Map.of(
                "type", "input_text",
                "text", request.userPayload())));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.getModel());
        body.put("instructions", request.systemPrompt());
        body.put("input", List.of(message));
        body.put("reasoning", Map.of("effort", mapEffort(properties.getReasoningEffort())));
        body.put("max_output_tokens", properties.getMaxOutputTokens());
        body.put("text", Map.of("format", format));
        body.put("stream", false);

        try {
            return jsonMapper.writeValueAsString(body);
        } catch (RuntimeException e) {
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 请求构造失败", false, e);
        }
    }

    private void ensureConfigured() {
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            throw new AiProviderException(InterpretationErrorCode.AUTH,
                    "AI 服务未配置", false);
        }
        if (properties.getModel() == null || properties.getModel().isBlank()) {
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 模型未配置", false);
        }
        if (properties.getBaseUrl() == null || properties.getBaseUrl().isBlank()) {
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 服务地址未配置", false);
        }
        if (properties.getMaxOutputTokens() <= 0) {
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 输出上限配置无效", false);
        }
    }

    private String responsesUrl() {
        String base = properties.getBaseUrl().trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base.endsWith("/responses") ? base : base + "/responses";
    }

    private Duration normalizeTimeout(Duration requested) {
        if (requested != null && !requested.isZero() && !requested.isNegative()) {
            return requested;
        }
        int seconds = properties.getOverallTimeoutSeconds();
        return Duration.ofSeconds(seconds > 0 ? seconds : 150);
    }

    private String mapEffort(AiReasoningEffort effort) {
        if (effort == null) {
            return "high";
        }
        return switch (effort) {
            case OFF -> "none";
            case LOW -> "low";
            case HIGH -> "high";
            case MAX -> "max";
        };
    }

    private AiProviderException mapHttpError(int status) {
        if (status == 401 || status == 403) {
            return new AiProviderException(InterpretationErrorCode.AUTH,
                    "AI 服务认证失败", false);
        }
        if (status == 402) {
            return new AiProviderException(InterpretationErrorCode.INSUFFICIENT_BALANCE,
                    "AI 服务额度不足", false);
        }
        if (status == 408) {
            return new AiProviderException(InterpretationErrorCode.TIMEOUT,
                    "AI 请求超时", true);
        }
        if (status == 429) {
            return new AiProviderException(InterpretationErrorCode.RATE_LIMITED,
                    "AI 服务请求过于频繁", true);
        }
        if (status >= 500) {
            return new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 服务暂时不可用", true);
        }
        return new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                "AI 服务请求失败", false);
    }
}
