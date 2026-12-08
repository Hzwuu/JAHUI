package com.moontarot.module.reading.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationStatus;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 解读(一个会话一份)。
 *
 * <p>content_json 是唯一正式内容存储;原始模型响应不长期保存。
 * queue_deadline 只控制排队,execution_lease_until 在 Worker 真正开始执行时才设置。
 */
@TableName("tarot_interpretations")
public class TarotInterpretation implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 会话 ID → tarot_sessions.id */
    private Long sessionId;

    /** 校验后的结构化解读 JSON(仅 SUCCESS 写入) */
    private String contentJson;

    /** AI 服务商 */
    private String provider;

    /** 最近一次使用的模型 ID */
    private String model;

    /** 最近一次成功使用的 Prompt 版本 */
    private String promptVersion;

    /** 最近一次成功使用的 Schema 版本 */
    private Integer schemaVersion;

    /** 状态:PENDING/SUCCESS/FAILED */
    private InterpretationStatus status;

    /** 内部错误分类 */
    private InterpretationErrorCode errorCode;

    /** 已脱敏的可展示错误信息 */
    private String errorMessage;

    /** claim/重试计数(不是成本统计) */
    private Integer attemptCount;

    /** 当前 claim 的 UUID */
    private String attemptToken;

    /** 进入队列时间 */
    private LocalDateTime queuedAt;

    /** 排队截止时间 */
    private LocalDateTime queueDeadline;

    /** Worker 开始执行时间 */
    private LocalDateTime executionStartedAt;

    /** 执行租约截止时间 */
    private LocalDateTime executionLeaseUntil;

    /** 成功/失败完成时间 */
    private LocalDateTime completedAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }

    public String getContentJson() { return contentJson; }
    public void setContentJson(String contentJson) { this.contentJson = contentJson; }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public String getPromptVersion() { return promptVersion; }
    public void setPromptVersion(String promptVersion) { this.promptVersion = promptVersion; }

    public Integer getSchemaVersion() { return schemaVersion; }
    public void setSchemaVersion(Integer schemaVersion) { this.schemaVersion = schemaVersion; }

    public InterpretationStatus getStatus() { return status; }
    public void setStatus(InterpretationStatus status) { this.status = status; }

    public InterpretationErrorCode getErrorCode() { return errorCode; }
    public void setErrorCode(InterpretationErrorCode errorCode) { this.errorCode = errorCode; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public Integer getAttemptCount() { return attemptCount; }
    public void setAttemptCount(Integer attemptCount) { this.attemptCount = attemptCount; }

    public String getAttemptToken() { return attemptToken; }
    public void setAttemptToken(String attemptToken) { this.attemptToken = attemptToken; }

    public LocalDateTime getQueuedAt() { return queuedAt; }
    public void setQueuedAt(LocalDateTime queuedAt) { this.queuedAt = queuedAt; }

    public LocalDateTime getQueueDeadline() { return queueDeadline; }
    public void setQueueDeadline(LocalDateTime queueDeadline) { this.queueDeadline = queueDeadline; }

    public LocalDateTime getExecutionStartedAt() { return executionStartedAt; }
    public void setExecutionStartedAt(LocalDateTime executionStartedAt) {
        this.executionStartedAt = executionStartedAt;
    }

    public LocalDateTime getExecutionLeaseUntil() { return executionLeaseUntil; }
    public void setExecutionLeaseUntil(LocalDateTime executionLeaseUntil) {
        this.executionLeaseUntil = executionLeaseUntil;
    }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
