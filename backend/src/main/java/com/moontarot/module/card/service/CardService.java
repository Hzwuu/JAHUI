package com.moontarot.module.card.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.moontarot.common.api.PageResult;
import com.moontarot.common.enums.Arcana;
import com.moontarot.common.enums.Orientation;
import com.moontarot.common.enums.Suit;
import com.moontarot.common.exception.BizException;
import com.moontarot.module.card.dto.CardDetail;
import com.moontarot.module.card.dto.CardSummary;
import com.moontarot.module.card.entity.TarotCard;
import com.moontarot.module.card.entity.TarotCardMeaning;
import com.moontarot.module.card.mapper.TarotCardMapper;
import com.moontarot.module.card.mapper.TarotCardMeaningMapper;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 牌库查询:分页 + 大类/花色筛选;详情含正逆位牌义。
 */
@Service
public class CardService {

    private final TarotCardMapper cardMapper;
    private final TarotCardMeaningMapper meaningMapper;

    public CardService(TarotCardMapper cardMapper, TarotCardMeaningMapper meaningMapper) {
        this.cardMapper = cardMapper;
        this.meaningMapper = meaningMapper;
    }

    /**
     * 分页查询牌库。
     *
     * <p>排序:大阿尔卡那在前(0-21),小阿尔卡那按 权杖→圣杯→宝剑→星币、牌序升序。
     */
    public PageResult<CardSummary> list(String arcanaParam, String suitParam, long page, long size) {
        Arcana arcana = parseArcana(arcanaParam);
        Suit suit = parseSuit(suitParam);

        LambdaQueryWrapper<TarotCard> wrapper = new LambdaQueryWrapper<TarotCard>()
                .eq(arcana != null, TarotCard::getArcana, arcana)
                .eq(suit != null, TarotCard::getSuit, suit)
                // 排序:大类(MAJOR 在前)→ 花色按传统顺序(权杖/圣杯/宝剑/星币)→ 牌序。
                // CASE 表达式与列名全部硬编码,无注入风险
                .last("ORDER BY arcana, CASE suit WHEN 'WANDS' THEN 0 WHEN 'CUPS' THEN 1 "
                        + "WHEN 'SWORDS' THEN 2 WHEN 'PENTACLES' THEN 3 ELSE 4 END, number");

        Page<TarotCard> pageResult = cardMapper.selectPage(new Page<>(page, size), wrapper);
        List<CardSummary> records = pageResult.getRecords().stream().map(CardSummary::from).toList();
        return PageResult.of(pageResult, records);
    }

    /** 卡牌详情(含正逆位牌义);不存在返回 404。 */
    public CardDetail detail(String code) {
        TarotCard card = cardMapper.selectOne(
                new LambdaQueryWrapper<TarotCard>().eq(TarotCard::getCode, code));
        if (card == null) {
            throw new BizException(404, "卡牌不存在");
        }
        List<TarotCardMeaning> meanings = meaningMapper.selectList(
                new LambdaQueryWrapper<TarotCardMeaning>().eq(TarotCardMeaning::getCardId, card.getId()));
        String upright = null;
        String reversed = null;
        for (TarotCardMeaning m : meanings) {
            if (m.getOrientation() == Orientation.UPRIGHT) {
                upright = m.getMeaning();
            } else if (m.getOrientation() == Orientation.REVERSED) {
                reversed = m.getMeaning();
            }
        }
        return CardDetail.from(card, upright, reversed);
    }

    private static Arcana parseArcana(String param) {
        if (param == null || param.isBlank()) {
            return null;
        }
        Arcana arcana = Arcana.fromCode(param);
        if (arcana == null) {
            throw new BizException(400, "无效的 arcana 参数,可选值:MAJOR / MINOR");
        }
        return arcana;
    }

    private static Suit parseSuit(String param) {
        if (param == null || param.isBlank()) {
            return null;
        }
        Suit suit = Suit.fromCode(param);
        if (suit == null) {
            throw new BizException(400, "无效的 suit 参数,可选值:WANDS / CUPS / SWORDS / PENTACLES");
        }
        return suit;
    }
}
