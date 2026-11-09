package com.moontarot.module.card.dto;

import com.moontarot.module.card.entity.TarotCard;

/**
 * 牌库列表项(不含牌义,列表场景轻量返回)。
 *
 * @param code      稳定唯一标识,如 major-00 / wands-01
 * @param nameZh    中文名称
 * @param nameEn    英文名称
 * @param arcana    大类:MAJOR / MINOR
 * @param suit      花色:WANDS / CUPS / SWORDS / PENTACLES(大牌为 null)
 * @param number    牌序
 * @param cardRank  牌阶:ACE..TEN / PAGE / KNIGHT / QUEEN / KING(大牌为 null)
 * @param keywords  关键词,逗号分隔
 * @param imagePath 牌面图片路径(后续阶段接入)
 */
public record CardSummary(String code, String nameZh, String nameEn, String arcana, String suit,
                          Integer number, String cardRank, String keywords, String imagePath) {

    public static CardSummary from(TarotCard card) {
        return new CardSummary(
                card.getCode(),
                card.getNameZh(),
                card.getNameEn(),
                card.getArcana() == null ? null : card.getArcana().getCode(),
                card.getSuit() == null ? null : card.getSuit().getCode(),
                card.getNumber(),
                card.getCardRank(),
                card.getKeywords(),
                card.getImagePath());
    }
}
