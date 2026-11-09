package com.moontarot.module.spread.dto;

import com.moontarot.module.spread.entity.TarotSpread;
import com.moontarot.module.spread.entity.TarotSpreadPosition;
import java.util.List;

/**
 * 牌阵详情:基础信息 + 按顺序排列的位置定义。
 *
 * @param positions 位置列表,按 positionOrder 升序
 */
public record SpreadDetail(String code, String nameZh, String nameEn, String description,
                           Integer cardCount, List<SpreadPositionDto> positions) {

    public static SpreadDetail from(TarotSpread spread, List<TarotSpreadPosition> positions) {
        List<SpreadPositionDto> dtos = positions.stream().map(SpreadPositionDto::from).toList();
        return new SpreadDetail(spread.getCode(), spread.getNameZh(), spread.getNameEn(),
                spread.getDescription(), spread.getCardCount(), dtos);
    }

    /** 单个位置定义。 */
    public record SpreadPositionDto(int positionOrder, String positionName, String positionMeaning) {

        public static SpreadPositionDto from(TarotSpreadPosition position) {
            return new SpreadPositionDto(position.getPositionOrder(), position.getPositionName(),
                    position.getPositionMeaning());
        }
    }
}
