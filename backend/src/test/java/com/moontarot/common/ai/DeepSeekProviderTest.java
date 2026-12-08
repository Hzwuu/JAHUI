package com.moontarot.common.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * DeepSeekProvider 的 Mock HTTP 测试:请求映射、响应解析、HTTP 错误与整体超时。
 * 不访问真实 DeepSeek API,不使用真实密钥。
 */
class DeepSeekProviderTest {

    private final JsonMapper jsonMapper = new JsonMapper();
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    private final AtomicInteger requestCount = new AtomicInteger();

    private volatile int responseStatus = 200;
    private volatile String responseBody = "";
    private volatile long responseDelayMs = 0;

    private HttpServer server;
    private DeepSeekProperties properties;
    private DeepSeekProvider provider;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/responses", this::handle);
        server.start();

        properties = new DeepSeekProperties();
        properties.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        properties.setApiKey("test-key-not-real");
        properties.setModel("deepseek-v4-pro");
        properties.setMaxOutputTokens(1234);
        properties.setReasoningEffort(AiReasoningEffort.HIGH);
        properties.setConnectTimeoutSeconds(2);
        properties.setOverallTimeoutSeconds(5);

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        provider = new DeepSeekProvider(properties, jsonMapper, httpClient,
                new DeepSeekResponseParser(jsonMapper));
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("发送 Responses API 请求并解析 completed 响应")
    @SuppressWarnings("unchecked")
    void sendsResponsesRequestAndParsesResult() throws Exception {
        responseBody = completedBody();
        AiProviderRequest request = request();

        AiProviderResponse response = provider.generate(request, Duration.ofSeconds(3));

        assertEquals("deepseek", provider.providerId());
        assertEquals("{\"overallTheme\":\"主题\"}", response.contentJson());
        assertEquals(InterpretationFinishState.COMPLETED, response.finishState());
        assertEquals(10, response.usage().promptTokens());
        assertEquals(20, response.usage().completionTokens());
        assertEquals(5, response.usage().reasoningTokens());
        assertEquals(30, response.usage().totalTokens());
        assertEquals("resp-1", response.providerRequestId());
        assertEquals("deepseek-v4-pro", response.model());
        assertEquals(1, requestCount.get());
        assertEquals("Bearer test-key-not-real", lastAuthorization.get());

        Map<String, Object> body = jsonMapper.readValue(lastBody.get(), Map.class);
        assertEquals("deepseek-v4-pro", body.get("model"));
        assertEquals("system prompt", body.get("instructions"));
        assertEquals(Boolean.FALSE, body.get("stream"));
        assertEquals(1234, ((Number) body.get("max_output_tokens")).intValue());
        assertEquals("high", ((Map<String, Object>) body.get("reasoning")).get("effort"));

        List<Map<String, Object>> input = (List<Map<String, Object>>) body.get("input");
        assertEquals(1, input.size());
        assertEquals("message", input.get(0).get("type"));
        assertEquals("user", input.get(0).get("role"));
        List<Map<String, Object>> content =
                (List<Map<String, Object>>) input.get(0).get("content");
        assertEquals("input_text", content.get(0).get("type"));
        assertEquals(request.userPayload(), content.get(0).get("text"));

        Map<String, Object> format = (Map<String, Object>) ((Map<String, Object>)
                body.get("text")).get("format");
        assertEquals("json_schema", format.get("type"));
        assertEquals("jahui_interpretation", format.get("name"));
        assertTrue(format.get("schema") instanceof Map);
    }

    @Test
    @DisplayName("推理强度映射为 none/low/high/max,不存在 medium")
    @SuppressWarnings("unchecked")
    void mapsReasoningEffortWithoutMedium() throws Exception {
        responseBody = completedBody();
        Map<AiReasoningEffort, String> expected = Map.of(
                AiReasoningEffort.OFF, "none",
                AiReasoningEffort.LOW, "low",
                AiReasoningEffort.HIGH, "high",
                AiReasoningEffort.MAX, "max");

        for (Map.Entry<AiReasoningEffort, String> entry : expected.entrySet()) {
            properties.setReasoningEffort(entry.getKey());
            provider.generate(request(), Duration.ofSeconds(2));

            Map<String, Object> body = jsonMapper.readValue(lastBody.get(), Map.class);
            assertEquals(entry.getValue(),
                    ((Map<String, Object>) body.get("reasoning")).get("effort"));
        }
        assertEquals(4, requestCount.get());
    }

    @Test
    @DisplayName("未配置 API Key 时不发 HTTP 请求")
    void missingApiKeyFailsBeforeHttp() {
        properties.setApiKey("");

        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> provider.generate(request(), Duration.ofSeconds(2)));

        assertEquals(InterpretationErrorCode.AUTH, exception.getErrorCode());
        assertEquals(0, requestCount.get());
    }

    @Test
    @DisplayName("HTTP 401/402/429/500 映射为对应错误码且不泄露原始错误")
    void mapsHttpErrors() {
        assertHttpError(401, InterpretationErrorCode.AUTH, false);
        assertHttpError(402, InterpretationErrorCode.INSUFFICIENT_BALANCE, false);
        assertHttpError(429, InterpretationErrorCode.RATE_LIMITED, true);
        assertHttpError(500, InterpretationErrorCode.PROVIDER_ERROR, true);
    }

    @Test
    @DisplayName("整体超时取消本地请求并返回 TIMEOUT")
    void overallTimeoutMapsToTimeout() {
        responseDelayMs = 900;
        responseBody = completedBody();

        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> provider.generate(request(), Duration.ofMillis(150)));

        assertEquals(InterpretationErrorCode.TIMEOUT, exception.getErrorCode());
        assertTrue(exception.isRetryable());
    }

    @Test
    @DisplayName("200 但响应非法/文本空白/status failed 时正确报错")
    void handlesMalformedProviderBodies() {
        responseBody = "{bad json";
        assertError(InterpretationErrorCode.INVALID_OUTPUT);

        responseBody = """
                {
                  "id": "r",
                  "status": "completed",
                  "output": [{
                    "type": "message",
                    "content": [{ "type": "output_text", "text": "   " }]
                  }]
                }
                """;
        assertError(InterpretationErrorCode.EMPTY_CONTENT);

        responseBody = """
                {
                  "id": "r",
                  "status": "failed",
                  "error": { "code": "secret_code", "message": "raw provider secret" }
                }
                """;
        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> provider.generate(request(), Duration.ofSeconds(2)));
        assertEquals(InterpretationErrorCode.PROVIDER_ERROR, exception.getErrorCode());
        assertFalse(exception.getMessage().contains("raw provider secret"));
        assertFalse(exception.getMessage().contains("secret_code"));
    }

    @Test
    @DisplayName("reasoning 文本不会进入业务内容")
    void ignoresReasoningText() {
        responseBody = """
                {
                  "id": "r",
                  "status": "completed",
                  "output": [
                    {
                      "type": "reasoning",
                      "content": [{ "type": "reasoning_text", "text": "secret reasoning" }]
                    },
                    {
                      "type": "message",
                      "content": [
                        { "type": "output_text", "text": "{\\"overallTheme\\":\\"主题\\"}" }
                      ]
                    }
                  ]
                }
                """;

        AiProviderResponse response = provider.generate(request(), Duration.ofSeconds(2));

        assertFalse(response.contentJson().contains("secret reasoning"));
        assertEquals("{\"overallTheme\":\"主题\"}", response.contentJson());
    }

    private void assertHttpError(int status, InterpretationErrorCode expected, boolean retryable) {
        responseStatus = status;
        responseBody = """
                { "error": { "code": "secret_code", "message": "raw provider secret" } }
                """;

        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> provider.generate(request(), Duration.ofSeconds(2)));

        assertEquals(expected, exception.getErrorCode());
        assertEquals(retryable, exception.isRetryable());
        assertFalse(exception.getMessage().contains("raw provider secret"));
    }

    private void assertError(InterpretationErrorCode expected) {
        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> provider.generate(request(), Duration.ofSeconds(2)));
        assertEquals(expected, exception.getErrorCode());
    }

    private AiProviderRequest request() {
        return new AiProviderRequest(
                "system prompt",
                "{\"question\":\"我的事业如何?\"}",
                """
                        {
                          "type": "object",
                          "properties": {},
                          "additionalProperties": false
                        }
                        """);
    }

    private String completedBody() {
        return """
                {
                  "id": "resp-1",
                  "object": "response",
                  "status": "completed",
                  "model": "deepseek-v4-pro",
                  "output": [{
                    "type": "message",
                    "status": "completed",
                    "content": [{
                      "type": "output_text",
                      "text": "{\\"overallTheme\\":\\"主题\\"}"
                    }]
                  }],
                  "usage": {
                    "input_tokens": 10,
                    "output_tokens": 20,
                    "total_tokens": 30,
                    "output_tokens_details": { "reasoning_tokens": 5 }
                  }
                }
                """;
    }

    private void handle(HttpExchange exchange) throws IOException {
        requestCount.incrementAndGet();
        lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
        lastBody.set(new String(exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8));

        if (responseDelayMs > 0) {
            try {
                Thread.sleep(responseDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(responseStatus, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
