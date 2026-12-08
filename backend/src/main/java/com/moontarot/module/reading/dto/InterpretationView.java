package com.moontarot.module.reading.dto;

import com.moontarot.common.enums.InterpretationApiStatus;
import com.moontarot.common.enums.InterpretationErrorCode;
import java.time.LocalDateTime;

/**
 * 对前端暴露的 AI 解读状态与内容。
 *
 * @param sessionId           会话 ID
 * @param status              NONE/PENDING/RUNNING/SUCCESS/FAILED
 * @param content             结构化解读(仅 SUCCESS)
 * @param errorCode           内部错误分类(可空)
 * @param errorMessage        已脱敏的用户可读错误信息
 * @param retryable           当前状态下是否允许显式重试
 * @param attemptCount        已 claim 次数
 * @param maxAttempts         允许的最大 claim 次数
 * @param pollAfterMs         建议轮询间隔(仅 PENDING)
 * @param provider            AI 服务商
 * @param model               最近一次使用的模型
 * @param queuedAt            进入队列时间
 * @param executionStartedAt  Worker 开始执行时间
 * @param completedAt         完成时间
 */
public record InterpretationView(
        Long sessionId,
        InterpretationApiStatus status,
        InterpretationContent content,
        InterpretationErrorCode errorCode,
        String errorMessage,
        boolean retryable,
        int attemptCount,
        int maxAttempts,
        Long pollAfterMs,
        String provider,
        String model,
        LocalDateTime queuedAt,
        LocalDateTime executionStartedAt,
        LocalDateTime completedAt) {
}
