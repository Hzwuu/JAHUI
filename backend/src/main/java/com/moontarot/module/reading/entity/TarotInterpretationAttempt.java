package com.moontarot.module.reading.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.moontarot.common.enums.InterpretationAttemptStatus;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 解读尝试记录:每次 claim 一行。
 *
 * <p>只有真正发起 Provider HTTP 请求时才写入 call_started_at;
 * 不保存 Prompt、用户问题或模型完整响应。
 */
@TableName("tarot_interpretation_attempts")
public class TarotInterpretationAttempt implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 解读 ID → tarot_interpretations.id */
    private Long interpretationId;

    /** 第几次 claim(1 起) */
    private Integer attemptNo;

    /** 本次尝试的 UUID */
    private String attemptToken;

    /** AI 服务商 */
    private String provider;

    /** 本次使用的模型 ID */
    private String model;

    /** 本次使用的 Prompt 版本 */
    private String promptVersion;

    /** 本次使用的 Schema 版本 */
    private Integer schemaVersion;

    /** 本次使用的推理强度 */
    private String reasoningEffort;

    /** 本次使用的输出上限 */
    private Integer maxOutputTokens;

    /** QUEUED/RUNNING/SUCCESS/FAILED/INTERRUPTED */
    private InterpretationAttemptStatus status;

    /** 内部错误分类 */
    private InterpretationErrorCode errorCode;

    /** Provider 响应 ID 或 request-id */
    private String providerRequestId;

    /** COMPLETED/TRUNCATED/FILTERED/REFUSED/ERROR */
    private InterpretationFinishState finishState;

    /** 输入 token 数 */
    private Integer promptTokens;

    /** 输出 token 数 */
    private Integer completionTokens;

    /** 思考 token 数(Provider 有则记录) */
    private Integer reasoningTokens;

    /** 总 token 数 */
    private Integer totalTokens;

    /** claim 时间 */
    private LocalDateTime queuedAt;

    /** 真正发起 Provider HTTP 请求时间 */
    private LocalDateTime callStartedAt;

    /** 尝试结束时间 */
    private LocalDateTime completedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getInterpretationId() { return interpretationId; }
    public void setInterpretationId(Long interpretationId) { this.interpretationId = interpretationId; }

    public Integer getAttemptNo() { return attemptNo; }
    public void setAttemptNo(Integer attemptNo) { this.attemptNo = attemptNo; }

    public String getAttemptToken() { return attemptToken; }
    public void setAttemptToken(String attemptToken) { this.attemptToken = attemptToken; }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }

    public Integer getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(Integer schemaVersion) { this.schemaVersion = schemaVersion; }

    public String getReasoningEffort() { return reasoningEffort; }
    public void setReasoningEffort(String reasoningEffort) { this.reasoningEffort = reasoningEffort; }

    public Integer getMaxOutputTokens() { return maxOutputTokens; }
    public void setMaxOutputTokens(Integer maxOutputTokens) { this.maxOutputTokens = maxOutputTokens; }

    public InterpretationAttemptStatus getStatus() { return status; }
    public void setStatus(InterpretationAttemptStatus status) { this.status = status; }

    public InterpretationErrorCode getErrorCode() { return errorCode; }
    public void setErrorCode(InterpretationErrorCode errorCode) { this.errorCode = errorCode; }

    public String getProviderRequestId() { return providerRequestId; }
    public void setProviderRequestId(String providerRequestId) {
        this.providerRequestId = providerRequestId;
    }

    public InterpretationFinishState getFinishState() { return finishState; }
    public void setFinishState(InterpretationFinishState finishState) {
        this.finishState = finishState;
    }

    public Integer getPromptTokens() { return promptTokens; }
    public void setPromptTokens(Integer promptTokens) { this.promptTokens = promptTokens; }

    public Integer getCompletionTokens() { return completionTokens; }
    public void setCompletionTokens(Integer completionTokens) {
        this.completionTokens = completionTokens;
    }

    public Integer getReasoningTokens() { return reasoningTokens; }
    public void setReasoningTokens(Integer reasoningTokens) { this.reasoningTokens = reasoningTokens; }

    public Integer getTotalTokens() { return totalTokens; }
    public void setTotalTokens(Integer totalTokens) { this.totalTokens = totalTokens; }

    public LocalDateTime getQueuedAt() { return queuedAt; }
    public void setQueuedAt(LocalDateTime queuedAt) { this.queuedAt = queuedAt; }

    public LocalDateTime getCallStartedAt() { return callStartedAt; }
    public void setCallStartedAt(LocalDateTime callStartedAt) {
        this.callStartedAt = callStartedAt;
    }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
}
