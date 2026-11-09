package com.moontarot.module.spread.dto;

import com.moontarot.module.spread.entity.TarotSpread;

/**
 * 牌阵列表项。
 *
 * @param code        唯一标识:single / three / five / celtic-cross
 * @param nameZh      中文名称
 * @param nameEn      英文名称
 * @param description 牌阵说明
 * @param cardCount   所需抽牌数量
 */
public record SpreadSummary(String code, String nameZh, String nameEn, String description,
                            Integer cardCount) {

    public static SpreadSummary from(TarotSpread spread) {
        return new SpreadSummary(spread.getCode(), spread.getNameZh(), spread.getNameEn(),
                spread.getDescription(), spread.getCardCount());
    }
}
