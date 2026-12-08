package com.moontarot.module.reading.ai;

import com.moontarot.common.enums.InterpretationErrorCode;

/**
 * 模型输出校验失败。message 为内部安全文案,不包含用户问题或模型原文。
 */
public class InterpretationValidationException extends RuntimeException {

    private final InterpretationErrorCode errorCode;
    private final String diagnosticReason;
    private final String diagnosticSummary;

    public InterpretationValidationException(InterpretationErrorCode errorCode, String message) {
        this(errorCode, message, "UNSPECIFIED", "");
    }

    public InterpretationValidationException(InterpretationErrorCode errorCode, String message,
                                             String diagnosticReason, String diagnosticSummary) {
        super(message);
        this.errorCode = errorCode;
        this.diagnosticReason = diagnosticReason;
        this.diagnosticSummary = diagnosticSummary;
    }

    public InterpretationErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDiagnosticReason() {
        return diagnosticReason;
    }

    public String getDiagnosticSummary() {
        return diagnosticSummary;
    }
}
