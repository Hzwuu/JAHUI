package com.moontarot.module.reading.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.moontarot.common.enums.Orientation;
import com.moontarot.common.enums.SessionStatus;
import com.moontarot.module.card.entity.TarotCard;
import com.moontarot.module.card.entity.TarotCardMeaning;
import com.moontarot.module.card.mapper.TarotCardMapper;
import com.moontarot.module.card.mapper.TarotCardMeaningMapper;
import com.moontarot.module.reading.entity.TarotDraw;
import com.moontarot.module.reading.entity.TarotSession;
import com.moontarot.module.reading.mapper.TarotDrawMapper;
import com.moontarot.module.reading.mapper.TarotSessionMapper;
import com.moontarot.module.spread.entity.TarotSpread;
import com.moontarot.module.spread.entity.TarotSpreadPosition;
import com.moontarot.module.spread.mapper.TarotSpreadMapper;
import com.moontarot.module.spread.mapper.TarotSpreadPositionMapper;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * 从服务端数据库组装 ReadingSnapshot。
 *
 * <p>这是 Phase 5.3 的唯一快照来源:牌、位置、正逆位、正逆位牌义均来自
 * tarot_sessions/tarot_draws/tarot_cards/tarot_card_meanings/tarot_spread_positions。
 * 不接受任何前端提交的牌面数据。
 */
@Service
public class ReadingSnapshotLoader {

    private final TarotSessionMapper sessionMapper;
    private final TarotDrawMapper drawMapper;
    private final TarotCardMapper cardMapper;
    private final TarotCardMeaningMapper meaningMapper;
    private final TarotSpreadMapper spreadMapper;
    private final TarotSpreadPositionMapper positionMapper;

    public ReadingSnapshotLoader(TarotSessionMapper sessionMapper,
                                 TarotDrawMapper drawMapper,
                                 TarotCardMapper cardMapper,
                                 TarotCardMeaningMapper meaningMapper,
                                 TarotSpreadMapper spreadMapper,
                                 TarotSpreadPositionMapper positionMapper) {
        this.sessionMapper = sessionMapper;
        this.drawMapper = drawMapper;
        this.cardMapper = cardMapper;
        this.meaningMapper = meaningMapper;
        this.spreadMapper = spreadMapper;
        this.positionMapper = positionMapper;
    }

    public ReadingSnapshot load(Long sessionId) {
        TarotSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new SnapshotInvalidException("占卜会话不存在");
        }
        if (session.getStatus() != SessionStatus.COMPLETED) {
            throw new SnapshotInvalidException("占卜会话尚未完成");
        }
        if (session.getSpreadId() == null) {
            throw new SnapshotInvalidException("占卜会话缺少牌阵");
        }

        TarotSpread spread = spreadMapper.selectById(session.getSpreadId());
        if (spread == null || isBlank(spread.getCode()) || isBlank(spread.getNameZh())) {
            throw new SnapshotInvalidException("牌阵信息不完整");
        }

        List<TarotSpreadPosition> positions = positionMapper.selectList(
                new LambdaQueryWrapper<TarotSpreadPosition>()
                        .eq(TarotSpreadPosition::getSpreadId, spread.getId())
                        .orderByAsc(TarotSpreadPosition::getPositionOrder));
        if (positions.isEmpty()) {
            throw new SnapshotInvalidException("牌阵位置数据缺失");
        }
        Map<Integer, TarotSpreadPosition> positionByOrder = positions.stream()
                .collect(Collectors.toMap(TarotSpreadPosition::getPositionOrder,
                        Function.identity(), (a, b) -> a, HashMap::new));

        List<TarotDraw> draws = drawMapper.selectList(
                new LambdaQueryWrapper<TarotDraw>()
                        .eq(TarotDraw::getSessionId, sessionId)
                        .orderByAsc(TarotDraw::getPositionOrder));
        if (draws.isEmpty()) {
            throw new SnapshotInvalidException("抽牌记录为空");
        }
        if (spread.getCardCount() != null && draws.size() != spread.getCardCount()) {
            throw new SnapshotInvalidException("抽牌数量与牌阵不一致");
        }
        if (draws.size() != positions.size()) {
            throw new SnapshotInvalidException("抽牌位置与牌阵不一致");
        }

        List<Long> cardIds = draws.stream().map(TarotDraw::getCardId).distinct().toList();
        if (cardIds.size() != draws.size() || cardIds.stream().anyMatch(id -> id == null)) {
            throw new SnapshotInvalidException("抽牌记录包含重复或缺失的卡牌");
        }
        Map<Long, TarotCard> cardById = cardMapper.selectBatchIds(cardIds).stream()
                .collect(Collectors.toMap(TarotCard::getId, Function.identity()));

        List<TarotCardMeaning> meanings = meaningMapper.selectList(
                new LambdaQueryWrapper<TarotCardMeaning>()
                        .in(TarotCardMeaning::getCardId, cardIds));
        Map<Long, Map<Orientation, String>> meaningByCard = new HashMap<>();
        for (TarotCardMeaning meaning : meanings) {
            meaningByCard.computeIfAbsent(meaning.getCardId(), key -> new HashMap<>())
                    .put(meaning.getOrientation(), meaning.getMeaning());
        }

        java.util.Set<Integer> seenOrders = new java.util.HashSet<>();
        java.util.List<ReadingSnapshot.DrawSnapshot> drawSnapshots =
                new java.util.ArrayList<>(draws.size());
        for (TarotDraw draw : draws) {
            if (draw.getPositionOrder() == null || !seenOrders.add(draw.getPositionOrder())) {
                throw new SnapshotInvalidException("抽牌位置顺序重复或缺失");
            }
            TarotSpreadPosition position = positionByOrder.get(draw.getPositionOrder());
            if (position == null || isBlank(position.getPositionName())) {
                throw new SnapshotInvalidException("抽牌位置缺少牌阵定义");
            }
            TarotCard card = cardById.get(draw.getCardId());
            if (card == null || isBlank(card.getCode()) || isBlank(card.getNameZh())) {
                throw new SnapshotInvalidException("抽牌卡牌信息缺失");
            }
            Orientation orientation = draw.getOrientation();
            if (orientation == null) {
                throw new SnapshotInvalidException("抽牌正逆位缺失");
            }
            String baseMeaning = meaningByCard
                    .getOrDefault(card.getId(), Map.of())
                    .get(orientation);
            if (isBlank(baseMeaning)) {
                throw new SnapshotInvalidException("卡牌正逆位牌义缺失");
            }
            drawSnapshots.add(new ReadingSnapshot.DrawSnapshot(
                    draw.getPositionOrder(),
                    position.getPositionName(),
                    position.getPositionMeaning(),
                    card.getCode(),
                    card.getNameZh(),
                    card.getNameEn(),
                    orientation.getCode(),
                    baseMeaning));
        }

        if (seenOrders.size() != positions.size()) {
            throw new SnapshotInvalidException("抽牌位置集合不完整");
        }

        return new ReadingSnapshot(
                session.getId(),
                spread.getCode(),
                spread.getNameZh(),
                spread.getDescription(),
                session.getQuestion(),
                drawSnapshots);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
