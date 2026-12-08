package com.moontarot.common.ai;

/**
 * Provider 调用请求。模型 ID、token 上限、推理强度与超时来自服务端配置。
 */
public record AiProviderRequest(
        String systemPrompt,
        String userPayload,
        String outputJsonSchema) {

    public AiProviderRequest {
        if (systemPrompt == null || systemPrompt.isBlank()) {
            throw new IllegalArgumentException("systemPrompt 不能为空");
        }
        if (userPayload == null || userPayload.isBlank()) {
            throw new IllegalArgumentException("userPayload 不能为空");
        }
        if (outputJsonSchema == null || outputJsonSchema.isBlank()) {
            throw new IllegalArgumentException("outputJsonSchema 不能为空");
        }
    }
}
