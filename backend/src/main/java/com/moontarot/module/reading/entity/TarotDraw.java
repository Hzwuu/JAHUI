package com.moontarot.module.reading.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.moontarot.common.enums.Orientation;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 抽牌记录:保存实际抽到的牌、正逆位与位置顺序,可完整还原历史牌阵。
 */
@TableName("tarot_draws")
public class TarotDraw implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 会话 ID → tarot_sessions.id */
    private Long sessionId;

    /** 抽到的牌 → tarot_cards.id */
    private Long cardId;

    /** 对应牌阵位置顺序(1 起) */
    private Integer positionOrder;

    /** 实际抽牌方位:UPRIGHT/REVERSED */
    private Orientation orientation;

    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }

    public Long getCardId() { return cardId; }
    public void setCardId(Long cardId) { this.cardId = cardId; }

    public Integer getPositionOrder() { return positionOrder; }
    public void setPositionOrder(Integer positionOrder) { this.positionOrder = positionOrder; }

    public Orientation getOrientation() { return orientation; }
    public void setOrientation(Orientation orientation) { this.orientation = orientation; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
