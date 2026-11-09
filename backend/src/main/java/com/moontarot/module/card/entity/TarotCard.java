package com.moontarot.module.card.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.moontarot.common.enums.Arcana;
import com.moontarot.common.enums.Suit;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 塔罗牌基础信息(78 张;牌义见 {@link TarotCardMeaning})。
 */
@TableName("tarot_cards")
public class TarotCard implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 稳定唯一标识:major-00..major-21 / wands-01..wands-14 / cups-* / swords-* / pentacles-* */
    private String code;

    /** 中文名称 */
    private String nameZh;

    /** 英文名称 */
    private String nameEn;

    /** 大类:MAJOR/MINOR */
    private Arcana arcana;

    /** 花色(大牌为 null) */
    private Suit suit;

    /** 牌序:大牌 0-21;小牌 1-10,11 侍从 12 骑士 13 王后 14 国王 */
    private Integer number;

    /** 牌阶:ACE..TEN/PAGE/KNIGHT/QUEEN/KING(大牌为 null) */
    private String cardRank;

    /** 关键词,逗号分隔 */
    private String keywords;

    /** 牌面图片路径(后续阶段接入) */
    private String imagePath;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getNameZh() { return nameZh; }
    public void setNameZh(String nameZh) { this.nameZh = nameZh; }

    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }

    public Arcana getArcana() { return arcana; }
    public void setArcana(Arcana arcana) { this.arcana = arcana; }

    public Suit getSuit() { return suit; }
    public void setSuit(Suit suit) { this.suit = suit; }

    public Integer getNumber() { return number; }
    public void setNumber(Integer number) { this.number = number; }

    public String getCardRank() { return cardRank; }
    public void setCardRank(String cardRank) { this.cardRank = cardRank; }

    public String getKeywords() { return keywords; }
    public void setKeywords(String keywords) { this.keywords = keywords; }

    public String getImagePath() { return imagePath; }
    public void setImagePath(String imagePath) { this.imagePath = imagePath; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
