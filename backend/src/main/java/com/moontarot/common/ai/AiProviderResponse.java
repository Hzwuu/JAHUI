package com.moontarot.common.ai;

import com.moontarot.common.enums.InterpretationFinishState;

/**
 * Provider 调用的统一响应。contentJson 为模型返回的原始 JSON 文本,
 * 最终结构由 InterpretationValidator 校验并补全。
 */
public record AiProviderResponse(
        String contentJson,
        InterpretationFinishState finishState,
        String providerFinishReason,
        AiUsage usage,
        String providerRequestId,
        String model) {
}
