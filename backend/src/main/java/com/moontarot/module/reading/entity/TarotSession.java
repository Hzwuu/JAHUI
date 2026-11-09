package com.moontarot.module.reading.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.moontarot.common.enums.SessionStatus;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 占卜会话。
 * 归属模型:注册用户走 user_id;游客走 client_token;二者至少其一(数据库 CHECK 约束)。
 */
@TableName("tarot_sessions")
public class TarotSession implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 注册用户 ID(游客为 null) */
    private Long userId;

    /** 游客匿名标识(注册用户为 null) */
    private String clientToken;

    /** 所用牌阵 ID → tarot_spreads.id */
    private Long spreadId;

    /** 占卜提问(允许为空) */
    private String question;

    /** 状态:DRAFT/COMPLETED */
    private SessionStatus status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getClientToken() { return clientToken; }
    public void setClientToken(String clientToken) { this.clientToken = clientToken; }

    public Long getSpreadId() { return spreadId; }
    public void setSpreadId(Long spreadId) { this.spreadId = spreadId; }

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public SessionStatus getStatus() { return status; }
    public void setStatus(SessionStatus status) { this.status = status; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
