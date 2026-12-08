package com.moontarot.module.reading.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.moontarot.common.api.PageResult;
import com.moontarot.common.enums.InterpretationApiStatus;
import com.moontarot.common.enums.Orientation;
import com.moontarot.common.enums.SessionStatus;
import com.moontarot.common.exception.BizException;
import com.moontarot.module.card.dto.CardSummary;
import com.moontarot.module.card.entity.TarotCard;
import com.moontarot.module.card.entity.TarotCardMeaning;
import com.moontarot.module.card.mapper.TarotCardMapper;
import com.moontarot.module.card.mapper.TarotCardMeaningMapper;
import com.moontarot.module.reading.dto.CreateReadingRequest;
import com.moontarot.module.reading.dto.ReadingDetail;
import com.moontarot.module.reading.dto.ReadingDetail.DrawDetail;
import com.moontarot.module.reading.dto.ReadingSummary;
import com.moontarot.module.reading.entity.TarotDraw;
import com.moontarot.module.reading.entity.TarotInterpretation;
import com.moontarot.module.reading.entity.TarotSession;
import com.moontarot.module.reading.mapper.TarotDrawMapper;
import com.moontarot.module.reading.mapper.TarotInterpretationMapper;
import com.moontarot.module.reading.mapper.TarotSessionMapper;
import com.moontarot.module.spread.entity.TarotSpread;
import com.moontarot.module.spread.entity.TarotSpreadPosition;
import com.moontarot.module.spread.mapper.TarotSpreadMapper;
import com.moontarot.module.spread.mapper.TarotSpreadPositionMapper;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 抽牌与历史:登录用户抽牌(SecureRandom Fisher-Yates 洗牌、独立随机正逆位),
 * 会话与抽牌记录同一事务落库;历史仅限所属用户读取。
 */
@Service
public class ReadingService {

    private final TarotSessionMapper sessionMapper;
    private final TarotDrawMapper drawMapper;
    private final TarotCardMapper cardMapper;
    private final TarotCardMeaningMapper meaningMapper;
    private final TarotSpreadMapper spreadMapper;
    private final TarotSpreadPositionMapper positionMapper;
    private final TarotInterpretationMapper interpretationMapper;

    private final SecureRandom secureRandom = new SecureRandom();

    public ReadingService(TarotSessionMapper sessionMapper, TarotDrawMapper drawMapper,
                          TarotCardMapper cardMapper, TarotCardMeaningMapper meaningMapper,
                          TarotSpreadMapper spreadMapper, TarotSpreadPositionMapper positionMapper,
                          TarotInterpretationMapper interpretationMapper) {
        this.sessionMapper = sessionMapper;
        this.drawMapper = drawMapper;
        this.cardMapper = cardMapper;
        this.meaningMapper = meaningMapper;
        this.spreadMapper = spreadMapper;
        this.positionMapper = positionMapper;
        this.interpretationMapper = interpretationMapper;
    }

    /** 抽牌:从全部 78 张中无重复抽取,每张独立随机正逆位,会话 + 抽牌记录同一事务。 */
    @Transactional
    public ReadingDetail create(Long userId, CreateReadingRequest req) {
        Layout layout = layout(req.spreadCode());
        int count = layout.positions().size();
        List<TarotCard> pool = shuffledDeck();
        if (pool.size() < count) {
            throw new BizException(500, "卡牌数据不足");
        }
        return save(userId, req.question(), !Boolean.FALSE.equals(req.allowReversed()),
                layout, pool.subList(0, count));
    }

    Layout layout(String spreadCode) {
        TarotSpread spread = spreadMapper.selectOne(
                new LambdaQueryWrapper<TarotSpread>()
                        .eq(TarotSpread::getCode, spreadCode.trim())
                        .eq(TarotSpread::getIsActive, 1));
        if (spread == null) {
            throw new BizException(404, "牌阵不存在");
        }
        List<TarotSpreadPosition> positions = positionMapper.selectList(
                new LambdaQueryWrapper<TarotSpreadPosition>()
                        .eq(TarotSpreadPosition::getSpreadId, spread.getId())
                        .orderByAsc(TarotSpreadPosition::getPositionOrder));
        if (positions.isEmpty()) {
            throw new BizException(500, "牌阵位置数据缺失");
        }

        return new Layout(spread, positions);
    }

    List<TarotCard> shuffledDeck() {
        List<TarotCard> pool = new ArrayList<>(cardMapper.selectList(null));
        Collections.shuffle(pool, secureRandom);
        return pool;
    }

    List<TarotCard> cardsInOrder(List<Long> ids) {
        Map<Long, TarotCard> byId = cardMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(TarotCard::getId, Function.identity()));
        if (byId.size() != ids.size()) {
            throw new BizException(409, "牌组已更新，请重新开始抽牌");
        }
        return ids.stream().map(byId::get).toList();
    }

    record Layout(TarotSpread spread, List<TarotSpreadPosition> positions) {}

    // Both entry points call this method within the transaction that owns the draw.
    ReadingDetail save(Long userId, String question, boolean allowReversed,
                       Layout layout, List<TarotCard> drawn) {
        TarotSpread spread = layout.spread();
        List<TarotSpreadPosition> positions = layout.positions();
        int drawCount = positions.size();

        TarotSession session = new TarotSession();
        session.setUserId(userId);
        session.setSpreadId(spread.getId());
        session.setQuestion(question == null || question.isBlank() ? null : question.trim());
        session.setStatus(SessionStatus.COMPLETED);
        session.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        sessionMapper.insert(session);

        List<TarotDraw> draws = new ArrayList<>(drawCount);
        for (int i = 0; i < drawCount; i++) {
            TarotDraw draw = new TarotDraw();
            draw.setSessionId(session.getId());
            draw.setCardId(drawn.get(i).getId());
            draw.setPositionOrder(positions.get(i).getPositionOrder());
            draw.setOrientation(allowReversed && secureRandom.nextBoolean()
                    ? Orientation.REVERSED : Orientation.UPRIGHT);
            draws.add(draw);
        }
        for (TarotDraw draw : draws) {
            drawMapper.insert(draw);
        }

        return assembleDetail(session, spread, positions, drawn, draws);
    }

    /** 当前用户历史分页(按创建时间倒序)。 */
    public PageResult<ReadingSummary> list(Long userId, long page, long size) {
        Page<TarotSession> sessionPage = sessionMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<TarotSession>()
                        .eq(TarotSession::getUserId, userId)
                        .orderByDesc(TarotSession::getId));
        List<TarotSession> sessions = sessionPage.getRecords();
        if (sessions.isEmpty()) {
            return PageResult.of(sessionPage, List.of());
        }
        List<Long> sessionIds = sessions.stream().map(TarotSession::getId).toList();
        Map<Long, TarotSpread> spreads = spreadMapper.selectBatchIds(
                sessions.stream().map(TarotSession::getSpreadId).distinct().toList())
                .stream().collect(Collectors.toMap(TarotSpread::getId, Function.identity()));
        Map<Long, Long> drawCounts = drawMapper.selectList(
                new LambdaQueryWrapper<TarotDraw>().in(TarotDraw::getSessionId, sessionIds))
                .stream().collect(Collectors.groupingBy(TarotDraw::getSessionId, Collectors.counting()));
        Map<Long, InterpretationApiStatus> interpretationStatuses = interpretationMapper.selectList(
                new LambdaQueryWrapper<TarotInterpretation>()
                        .select(TarotInterpretation::getSessionId, TarotInterpretation::getStatus,
                                TarotInterpretation::getExecutionLeaseUntil)
                        .in(TarotInterpretation::getSessionId, sessionIds))
                .stream().collect(Collectors.toMap(TarotInterpretation::getSessionId,
                        item -> InterpretationApiStatus.from(item.getStatus(),
                                item.getExecutionLeaseUntil() != null)));

        List<ReadingSummary> records = sessions.stream().map(s -> {
            TarotSpread spread = spreads.get(s.getSpreadId());
            return new ReadingSummary(s.getId(),
                    spread == null ? null : spread.getCode(),
                    spread == null ? null : spread.getNameZh(),
                    s.getQuestion(),
                    drawCounts.getOrDefault(s.getId(), 0L).intValue(),
                    s.getCreatedAt(),
                    interpretationStatuses.getOrDefault(s.getId(), InterpretationApiStatus.NONE));
        }).toList();
        return PageResult.of(sessionPage, records);
    }

    /** 历史详情:不存在或不属于当前用户,统一返回 404。 */
    public ReadingDetail detail(Long userId, Long sessionId) {
        TarotSession session = sessionMapper.selectById(sessionId);
        if (session == null || session.getUserId() == null || !session.getUserId().equals(userId)) {
            throw new BizException(404, "占卜记录不存在");
        }
        TarotSpread spread = spreadMapper.selectById(session.getSpreadId());
        List<TarotSpreadPosition> positions = positionMapper.selectList(
                new LambdaQueryWrapper<TarotSpreadPosition>()
                        .eq(TarotSpreadPosition::getSpreadId, session.getSpreadId())
                        .orderByAsc(TarotSpreadPosition::getPositionOrder));
        List<TarotDraw> draws = drawMapper.selectList(
                new LambdaQueryWrapper<TarotDraw>()
                        .eq(TarotDraw::getSessionId, session.getId())
                        .orderByAsc(TarotDraw::getPositionOrder));
        List<TarotCard> cards = draws.isEmpty() ? List.of() : cardMapper.selectBatchIds(
                draws.stream().map(TarotDraw::getCardId).distinct().toList());
        return assembleDetail(session, spread, positions, cards, draws);
    }

    private ReadingDetail assembleDetail(TarotSession session, TarotSpread spread,
                                         List<TarotSpreadPosition> positions,
                                         List<TarotCard> cards, List<TarotDraw> draws) {
        Map<Long, TarotCard> cardById = cards.stream()
                .collect(Collectors.toMap(TarotCard::getId, Function.identity()));
        Map<Long, Map<Orientation, String>> meaningByCard = cards.isEmpty() ? Map.of()
                : meaningMapper.selectList(new LambdaQueryWrapper<TarotCardMeaning>()
                        .in(TarotCardMeaning::getCardId, cardById.keySet()))
                .stream().collect(Collectors.groupingBy(TarotCardMeaning::getCardId,
                        Collectors.toMap(TarotCardMeaning::getOrientation,
                                TarotCardMeaning::getMeaning, (a, b) -> a)));

        List<DrawDetail> detailDraws = new ArrayList<>(draws.size());
        for (TarotDraw draw : draws) {
            TarotCard card = cardById.get(draw.getCardId());
            String positionName = positions.stream()
                    .filter(p -> p.getPositionOrder().equals(draw.getPositionOrder()))
                    .map(TarotSpreadPosition::getPositionName)
                    .findFirst().orElse(null);
            String meaning = meaningByCard.getOrDefault(draw.getCardId(), Map.of())
                    .get(draw.getOrientation());
            detailDraws.add(new DrawDetail(draw.getPositionOrder(), positionName,
                    card == null ? null : CardSummary.from(card),
                    draw.getOrientation().getCode(), meaning));
        }
        return new ReadingDetail(session.getId(),
                spread == null ? null : spread.getCode(),
                spread == null ? null : spread.getNameZh(),
                session.getQuestion(), session.getCreatedAt(), detailDraws);
    }
}
