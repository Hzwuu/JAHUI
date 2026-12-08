package com.moontarot.common.ai;

import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;

/**
 * Provider 调用异常。message 必须是脱敏后的可展示/可记录文案,
 * 不包含 Provider 原始错误报文、Authorization 或 API Key。
 *
 * <p>可选的响应元数据用于 Phase 5.3 attempts 审计:即使请求失败,
 * 也能记录 Provider 响应 ID、模型、token 用量和结束状态。
 */
public class AiProviderException extends RuntimeException {

    private final InterpretationErrorCode errorCode;
    private final boolean retryable;
    private final InterpretationFinishState finishState;
    private final String providerRequestId;
    private final AiUsage usage;
    private final String providerModel;

    public AiProviderException(InterpretationErrorCode errorCode, String message, boolean retryable) {
        this(errorCode, message, retryable, null, null, null, null);
    }

    public AiProviderException(InterpretationErrorCode errorCode, String message, boolean retryable,
                               Throwable cause) {
        this(errorCode, message, retryable, cause, null, null, null, null);
    }

    public AiProviderException(InterpretationErrorCode errorCode, String message, boolean retryable,
                               InterpretationFinishState finishState, String providerRequestId,
                               AiUsage usage, String providerModel) {
        this(errorCode, message, retryable, null, finishState, providerRequestId, usage, providerModel);
    }

    public AiProviderException(InterpretationErrorCode errorCode, String message, boolean retryable,
                               Throwable cause, InterpretationFinishState finishState,
                               String providerRequestId, AiUsage usage, String providerModel) {
        super(message, cause);
        this.errorCode = errorCode;
        this.retryable = retryable;
        this.finishState = finishState;
        this.providerRequestId = providerRequestId;
        this.usage = usage;
        this.providerModel = providerModel;
    }

    public InterpretationErrorCode getErrorCode() {
        return errorCode;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public InterpretationFinishState getFinishState() {
        return finishState;
    }

    public String getProviderRequestId() {
        return providerRequestId;
    }

    public AiUsage getUsage() {
        return usage;
    }

    public String getProviderModel() {
        return providerModel;
    }
}
