package com.moontarot.common.ai;

/**
 * Provider 返回的 token 用量;字段可能缺失。
 */
public record AiUsage(
        Integer promptTokens,
        Integer completionTokens,
        Integer reasoningTokens,
        Integer totalTokens) {
}
