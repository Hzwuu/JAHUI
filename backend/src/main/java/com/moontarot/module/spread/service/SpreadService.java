package com.moontarot.module.spread.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.moontarot.common.exception.BizException;
import com.moontarot.module.spread.dto.SpreadDetail;
import com.moontarot.module.spread.dto.SpreadSummary;
import com.moontarot.module.spread.entity.TarotSpread;
import com.moontarot.module.spread.entity.TarotSpreadPosition;
import com.moontarot.module.spread.mapper.TarotSpreadMapper;
import com.moontarot.module.spread.mapper.TarotSpreadPositionMapper;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 牌阵查询:列表仅返回启用牌阵;详情按位置顺序排序。
 */
@Service
public class SpreadService {

    private final TarotSpreadMapper spreadMapper;
    private final TarotSpreadPositionMapper positionMapper;

    public SpreadService(TarotSpreadMapper spreadMapper, TarotSpreadPositionMapper positionMapper) {
        this.spreadMapper = spreadMapper;
        this.positionMapper = positionMapper;
    }

    /** 启用中的牌阵列表。 */
    public List<SpreadSummary> list() {
        List<TarotSpread> spreads = spreadMapper.selectList(
                new LambdaQueryWrapper<TarotSpread>()
                        .eq(TarotSpread::getIsActive, 1)
                        .orderByAsc(TarotSpread::getId));
        return spreads.stream().map(SpreadSummary::from).toList();
    }

    /** 牌阵详情(位置按 position_order 升序);不存在返回 404。 */
    public SpreadDetail detail(String code) {
        TarotSpread spread = spreadMapper.selectOne(
                new LambdaQueryWrapper<TarotSpread>().eq(TarotSpread::getCode, code));
        if (spread == null) {
            throw new BizException(404, "牌阵不存在");
        }
        List<TarotSpreadPosition> positions = positionMapper.selectList(
                new LambdaQueryWrapper<TarotSpreadPosition>()
                        .eq(TarotSpreadPosition::getSpreadId, spread.getId())
                        .orderByAsc(TarotSpreadPosition::getPositionOrder));
        return SpreadDetail.from(spread, positions);
    }
}
