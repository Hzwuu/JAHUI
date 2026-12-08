package com.moontarot.common.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * DeepSeek Responses API 响应解析测试:只读取 message/output_text,忽略 reasoning。
 */
class DeepSeekResponseParserTest {

    private final DeepSeekResponseParser parser = new DeepSeekResponseParser(new JsonMapper());

    @Test
    @DisplayName("completed 响应提取 message/output_text 与 usage,忽略 reasoning")
    void parsesCompletedResponse() {
        String body = """
                {
                  "id": "resp-1",
                  "object": "response",
                  "status": "completed",
                  "model": "deepseek-v4-pro",
                  "error": null,
                  "incomplete_details": null,
                  "output": [
                    {
                      "type": "reasoning",
                      "content": [{ "type": "reasoning_text", "text": "secret reasoning" }]
                    },
                    {
                      "type": "message",
                      "status": "completed",
                      "role": "assistant",
                      "content": [
                        { "type": "output_text", "text": "{\\"overallTheme\\":\\"主题\\"}" }
                      ]
                    }
                  ],
                  "usage": {
                    "input_tokens": 10,
                    "output_tokens": 20,
                    "total_tokens": 30,
                    "output_tokens_details": { "reasoning_tokens": 5 }
                  }
                }
                """;

        AiProviderResponse response = parser.parse(body);

        assertEquals("{\"overallTheme\":\"主题\"}", response.contentJson());
        assertFalse(response.contentJson().contains("secret"));
        assertEquals(InterpretationFinishState.COMPLETED, response.finishState());
        assertEquals("completed", response.providerFinishReason());
        assertEquals(10, response.usage().promptTokens());
        assertEquals(20, response.usage().completionTokens());
        assertEquals(5, response.usage().reasoningTokens());
        assertEquals(30, response.usage().totalTokens());
        assertEquals("resp-1", response.providerRequestId());
        assertEquals("deepseek-v4-pro", response.model());
    }

    @Test
    @DisplayName("incomplete max_output_tokens 映射为 TRUNCATED")
    void mapsMaxOutputTokensToTruncated() {
        AiProviderResponse response = parser.parse("""
                {
                  "id": "resp-2",
                  "status": "incomplete",
                  "incomplete_details": { "reason": "max_output_tokens" },
                  "output": [{
                    "type": "message",
                    "content": [{ "type": "output_text", "text": "partial" }]
                  }],
                  "usage": null
                }
                """);

        assertEquals(InterpretationFinishState.TRUNCATED, response.finishState());
        assertEquals("max_output_tokens", response.providerFinishReason());
        assertEquals("partial", response.contentJson());
        assertNull(response.usage().promptTokens());
    }

    @Test
    @DisplayName("incomplete content_filter 映射为 FILTERED")
    void mapsContentFilterToFiltered() {
        AiProviderResponse response = parser.parse("""
                {
                  "id": "resp-3",
                  "status": "incomplete",
                  "incomplete_details": { "reason": "content_filter" },
                  "output": [],
                  "usage": null
                }
                """);

        assertEquals(InterpretationFinishState.FILTERED, response.finishState());
        assertEquals("content_filter", response.providerFinishReason());
        assertEquals("", response.contentJson());
    }

    @Test
    @DisplayName("failed 响应抛出脱敏 PROVIDER_ERROR")
    void mapsFailedResponseWithoutLeakingProviderMessage() {
        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> parser.parse("""
                        {
                          "id": "resp-4",
                          "status": "failed",
                          "error": { "code": "insufficient_quota", "message": "raw provider secret" }
                        }
                        """));

        assertEquals(InterpretationErrorCode.PROVIDER_ERROR, exception.getErrorCode());
        assertFalse(exception.getMessage().contains("raw provider secret"));
        assertFalse(exception.getMessage().contains("insufficient_quota"));
    }

    @Test
    @DisplayName("failed 响应保留 requestId/model/usage 审计元数据")
    void failedResponseCarriesAuditMetadata() {
        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> parser.parse("""
                        {
                          "id": "resp-meta",
                          "status": "failed",
                          "model": "deepseek-v4-pro",
                          "error": { "code": "server_error", "message": "raw provider secret" },
                          "usage": {
                            "input_tokens": 7,
                            "output_tokens": 3,
                            "total_tokens": 10,
                            "output_tokens_details": { "reasoning_tokens": 2 }
                          }
                        }
                        """));

        assertEquals(InterpretationErrorCode.PROVIDER_ERROR, exception.getErrorCode());
        assertEquals(InterpretationFinishState.ERROR, exception.getFinishState());
        assertEquals("resp-meta", exception.getProviderRequestId());
        assertEquals("deepseek-v4-pro", exception.getProviderModel());
        assertEquals(7, exception.getUsage().promptTokens());
        assertEquals(3, exception.getUsage().completionTokens());
        assertEquals(2, exception.getUsage().reasoningTokens());
        assertEquals(10, exception.getUsage().totalTokens());
        assertFalse(exception.getMessage().contains("raw provider secret"));
    }

    @Test
    @DisplayName("空 output/空白文本/非法 JSON/未知状态分别报错")
    void handlesEmptyAndMalformedResponses() {
        assertError(InterpretationErrorCode.EMPTY_RESPONSE, """
                { "id": "r", "status": "completed", "output": [], "usage": null }
                """);
        assertError(InterpretationErrorCode.EMPTY_CONTENT, """
                {
                  "id": "r", "status": "completed",
                  "output": [{
                    "type": "message",
                    "content": [{ "type": "output_text", "text": "   " }]
                  }]
                }
                """);
        assertError(InterpretationErrorCode.INVALID_OUTPUT, "{bad json");
        assertError(InterpretationErrorCode.PROVIDER_ERROR, """
                { "id": "r", "status": "in_progress", "output": [] }
                """);
    }

    private void assertError(InterpretationErrorCode expected, String body) {
        AiProviderException exception = assertThrows(AiProviderException.class,
                () -> parser.parse(body));
        assertEquals(expected, exception.getErrorCode());
    }
}
