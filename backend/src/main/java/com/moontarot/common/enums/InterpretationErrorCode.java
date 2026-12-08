package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * AI 解读内部错误分类。持久化为 VARCHAR,不直接展示给用户。
 */
public enum InterpretationErrorCode {

    /** Local real-call budget exhausted, including an admission/Worker race. */
    BUDGET_EXHAUSTED("BUDGET_EXHAUSTED"),

    /** Worker 未在排队截止前开始执行 */
    QUEUE_TIMEOUT("QUEUE_TIMEOUT"),

    /** 执行器拒绝任务 */
    EXECUTOR_REJECTED("EXECUTOR_REJECTED"),

    /** Provider 整体请求超时 */
    TIMEOUT("TIMEOUT"),

    /** 服务端抽牌快照不完整或不可用 */
    SNAPSHOT_INVALID("SNAPSHOT_INVALID"),

    /** 模型返回无法解析或字段不合规 */
    INVALID_OUTPUT("INVALID_OUTPUT"),

    /** 输出被 max tokens 截断 */
    OUTPUT_TRUNCATED("OUTPUT_TRUNCATED"),

    /** 模型返回空内容 */
    EMPTY_CONTENT("EMPTY_CONTENT"),

    /** Provider 返回空 choices */
    EMPTY_RESPONSE("EMPTY_RESPONSE"),

    /** 内容被 Provider 过滤 */
    CONTENT_FILTERED("CONTENT_FILTERED"),

    /** Provider 限流 */
    RATE_LIMITED("RATE_LIMITED"),

    /** Provider 余额不足 */
    INSUFFICIENT_BALANCE("INSUFFICIENT_BALANCE"),

    /** Provider 认证失败 */
    AUTH("AUTH"),

    /** Provider 其他错误 */
    PROVIDER_ERROR("PROVIDER_ERROR"),

    /** 网络连接失败 */
    NETWORK("NETWORK"),

    /** 服务重启、租约过期或中断 */
    INTERRUPTED("INTERRUPTED"),

    /** 旧 Worker 结果被新 attempt 取代 */
    STALE_ATTEMPT("STALE_ATTEMPT");

    @EnumValue
    private final String code;

    InterpretationErrorCode(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
