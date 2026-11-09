package com.moontarot.module.reading.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.moontarot.common.enums.InterpretationStatus;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * AI 解读(与牌义/抽牌分表;一个会话一份,重生成时覆盖)。
 */
@TableName("tarot_interpretations")
public class TarotInterpretation implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 会话 ID → tarot_sessions.id */
    private Long sessionId;

    /** AI 解读全文 */
    private String content;

    /** AI 服务商 */
    private String provider;

    /** 所用模型名 */
    private String model;

    /** 状态:PENDING/SUCCESS/FAILED */
    private InterpretationStatus status;

    /** 失败原因 */
    private String errorMessage;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public InterpretationStatus getStatus() { return status; }
    public void setStatus(InterpretationStatus status) { this.status = status; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
