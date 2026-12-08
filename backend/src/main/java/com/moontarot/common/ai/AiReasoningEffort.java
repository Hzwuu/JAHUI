package com.moontarot.common.ai;

/**
 * 统一的推理强度。刻意不提供 MEDIUM:DeepSeek 的 medium 会映射为 high,
 * 不能伪装成独立的中等档位。
 */
public enum AiReasoningEffort {
    OFF,
    LOW,
    HIGH,
    MAX
}
