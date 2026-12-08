package com.moontarot.module.reading.ai;

/**
 * 一次 Prompt 构造的结果,携带版本元数据供后续持久化/追溯。
 */
public record PromptBundle(
        String promptVersion,
        int schemaVersion,
        String systemPrompt,
        String userPayload,
        String outputJsonSchema) {
}
