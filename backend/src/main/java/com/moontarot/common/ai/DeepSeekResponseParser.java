package com.moontarot.common.ai;

import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 解析 DeepSeek Responses API 的非流式响应。
 *
 * <p>只提取 message/output_text;reasoning 文本会被忽略,不进入业务内容。
 * Provider 原始错误报文不会出现在异常消息中。
 */
@Component
public class DeepSeekResponseParser {

    private final JsonMapper jsonMapper;

    public DeepSeekResponseParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public AiProviderResponse parse(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            throw new AiProviderException(InterpretationErrorCode.EMPTY_RESPONSE,
                    "AI 服务返回空响应", false);
        }

        Map<String, Object> root;
        try {
            root = asMap(jsonMapper.readValue(responseBody, Map.class));
        } catch (Exception e) {
            throw new AiProviderException(InterpretationErrorCode.INVALID_OUTPUT,
                    "AI 返回格式错误", false);
        }
        if (root == null) {
            throw new AiProviderException(InterpretationErrorCode.EMPTY_RESPONSE,
                    "AI 服务返回空响应", false);
        }

        String providerRequestId = asString(root.get("id"));
        String providerModel = asString(root.get("model"));
        AiUsage usage = parseUsage(asMap(root.get("usage")));

        String status = asString(root.get("status"));
        InterpretationFinishState finishState;
        String finishReason;
        if ("completed".equals(status)) {
            finishState = InterpretationFinishState.COMPLETED;
            finishReason = "completed";
        } else if ("incomplete".equals(status)) {
            Map<String, Object> incompleteDetails = asMap(root.get("incomplete_details"));
            String reason = incompleteDetails == null
                    ? null : asString(incompleteDetails.get("reason"));
            finishReason = reason == null ? "incomplete" : reason;
            if ("max_output_tokens".equals(reason)) {
                finishState = InterpretationFinishState.TRUNCATED;
            } else if ("content_filter".equals(reason)) {
                finishState = InterpretationFinishState.FILTERED;
            } else {
                finishState = InterpretationFinishState.ERROR;
            }
        } else if ("failed".equals(status)) {
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 服务返回失败", false, InterpretationFinishState.ERROR,
                    providerRequestId, usage, providerModel);
        } else {
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 服务返回未知状态", false);
        }

        String content = extractMessageText(root.get("output"));
        org.slf4j.LoggerFactory.getLogger(DeepSeekResponseParser.class).info(
                "AI extraction layer=output.message.output_text textPresent={} finishState={}",
                content != null && !content.isBlank(), finishState);
        if (content == null) {
            if (finishState == InterpretationFinishState.COMPLETED) {
                throw new AiProviderException(InterpretationErrorCode.EMPTY_RESPONSE,
                        "AI 服务返回空响应", false, finishState,
                        providerRequestId, usage, providerModel);
            }
            content = "";
        } else if (content.isBlank() && finishState == InterpretationFinishState.COMPLETED) {
            throw new AiProviderException(InterpretationErrorCode.EMPTY_CONTENT,
                    "AI 返回内容为空", false, InterpretationFinishState.COMPLETED,
                    providerRequestId, usage, providerModel);
        }

        return new AiProviderResponse(
                content,
                finishState,
                finishReason,
                usage,
                providerRequestId,
                providerModel);
    }

    /**
     * 只读取 type=message 的 output_text;跳过 reasoning、function_call 等。
     *
     * @return null 表示没有 message 输出;空字符串表示有 message 但文本为空
     */
    private String extractMessageText(Object outputValue) {
        List<Object> output = asList(outputValue);
        if (output == null) {
            return null;
        }

        StringBuilder text = new StringBuilder();
        boolean messageFound = false;
        for (Object itemValue : output) {
            Map<String, Object> item = asMap(itemValue);
            if (item == null) {
                continue;
            }
            String type = asString(item.get("type"));
            if ("reasoning".equals(type)) {
                continue;
            }
            if (!"message".equals(type)) {
                continue;
            }
            messageFound = true;

            Object contentValue = item.get("content");
            if (contentValue instanceof String content) {
                text.append(content);
                continue;
            }
            List<Object> parts = asList(contentValue);
            if (parts == null) {
                continue;
            }
            for (Object partValue : parts) {
                Map<String, Object> part = asMap(partValue);
                if (part == null) {
                    continue;
                }
                String partType = asString(part.get("type"));
                if ("output_text".equals(partType) || "text".equals(partType)) {
                    String partText = asString(part.get("text"));
                    if (partText != null) {
                        text.append(partText);
                    }
                }
            }
        }
        return messageFound ? text.toString().trim() : null;
    }

    private AiUsage parseUsage(Map<String, Object> usage) {
        if (usage == null) {
            return new AiUsage(null, null, null, null);
        }
        Map<String, Object> outputDetails = asMap(usage.get("output_tokens_details"));
        return new AiUsage(
                asInt(usage.get("input_tokens")),
                asInt(usage.get("output_tokens")),
                outputDetails == null ? null : asInt(outputDetails.get("reasoning_tokens")),
                asInt(usage.get("total_tokens")));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> asList(Object value) {
        return value instanceof List<?> list ? (List<Object>) list : null;
    }

    private static String asString(Object value) {
        return value instanceof String string ? string : null;
    }

    private static Integer asInt(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }
}
