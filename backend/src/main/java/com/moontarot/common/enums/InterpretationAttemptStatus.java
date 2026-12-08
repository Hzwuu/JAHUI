package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * AI 解读尝试状态(按单次 claim 记录,不是对外 API 状态)。
 */
public enum InterpretationAttemptStatus {

    /** 已 claim,尚未真正开始执行 */
    QUEUED("QUEUED"),

    /** Worker 已取得执行权,正在构造 Prompt / 调用 Provider */
    RUNNING("RUNNING"),

    /** 本次尝试成功 */
    SUCCESS("SUCCESS"),

    /** 本次尝试失败 */
    FAILED("FAILED"),

    /** 服务重启、租约过期或被新 attempt 接管 */
    INTERRUPTED("INTERRUPTED");

    @EnumValue
    private final String code;

    InterpretationAttemptStatus(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
