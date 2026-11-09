package com.moontarot.module.card.dto;

import com.moontarot.module.card.entity.TarotCard;

/**
 * 卡牌详情:基础信息 + 正逆位牌义。
 *
 * @param uprightMeaning  正位牌义(数据缺失时为 null)
 * @param reversedMeaning 逆位牌义(数据缺失时为 null)
 */
public record CardDetail(String code, String nameZh, String nameEn, String arcana, String suit,
                         Integer number, String cardRank, String keywords, String imagePath,
                         String uprightMeaning, String reversedMeaning) {

    public static CardDetail from(TarotCard card, String uprightMeaning, String reversedMeaning) {
        return new CardDetail(
                card.getCode(),
                card.getNameZh(),
                card.getNameEn(),
                card.getArcana() == null ? null : card.getArcana().getCode(),
                card.getSuit() == null ? null : card.getSuit().getCode(),
                card.getNumber(),
                card.getCardRank(),
                card.getKeywords(),
                card.getImagePath(),
                uprightMeaning,
                reversedMeaning);
    }
}
