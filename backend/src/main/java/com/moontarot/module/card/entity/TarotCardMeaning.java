package com.moontarot.module.card.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.moontarot.common.enums.Orientation;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 塔罗牌牌义(每张牌正位/逆位各一条)。
 */
@TableName("tarot_card_meanings")
public class TarotCardMeaning implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 塔罗牌 ID → tarot_cards.id */
    private Long cardId;

    /** 方位:UPRIGHT/REVERSED */
    private Orientation orientation;

    /** 牌义正文 */
    private String meaning;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCardId() { return cardId; }
    public void setCardId(Long cardId) { this.cardId = cardId; }

    public Orientation getOrientation() { return orientation; }
    public void setOrientation(Orientation orientation) { this.orientation = orientation; }

    public String getMeaning() { return meaning; }
    public void setMeaning(String meaning) { this.meaning = meaning; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
