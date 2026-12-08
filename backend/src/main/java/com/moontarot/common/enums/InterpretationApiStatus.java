package com.moontarot.common.enums;

/**
 * 对前端暴露的 AI 解读状态。NONE 表示尚未生成,不持久化。
 */
public enum InterpretationApiStatus {

    /** 尚未生成 */
    NONE,

    /** 已创建任务，等待 Worker 领取 */
    PENDING,
    /** Worker 已领取任务 */
    RUNNING,

    /** 已生成 */
    SUCCESS,

    /** 生成失败 */
    FAILED;

    public static InterpretationApiStatus from(InterpretationStatus status, boolean claimed) {
        return switch (status) {
            case PENDING -> claimed ? RUNNING : PENDING;
            case SUCCESS -> SUCCESS;
            case FAILED -> FAILED;
        };
    }

    public boolean isActive() {
        return this == PENDING || this == RUNNING;
    }
}
