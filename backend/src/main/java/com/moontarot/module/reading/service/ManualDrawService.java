package com.moontarot.module.reading.service;

import com.moontarot.common.exception.BizException;
import com.moontarot.module.card.entity.TarotCard;
import com.moontarot.module.reading.dto.CreateReadingRequest;
import com.moontarot.module.reading.dto.ManualDrawDraft;
import com.moontarot.module.reading.dto.ReadingDetail;
import com.moontarot.module.reading.mapper.ManualDrawMapper;
import com.moontarot.module.reading.mapper.ManualDrawMapper.Draft;
import com.moontarot.module.spread.entity.TarotSpreadPosition;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManualDrawService {
    private static final int DECK_SIZE = 78;
    private final ManualDrawMapper drafts;
    private final ReadingService readings;

    public ManualDrawService(ManualDrawMapper drafts, ReadingService readings) {
        this.drafts = drafts;
        this.readings = readings;
    }

    @Transactional
    public ManualDrawDraft start(Long userId, CreateReadingRequest request) {
        var layout = readings.layout(request.spreadCode());
        int count = layout.positions().size();
        if (count != 1 && count != 3) {
            throw new BizException(400, "手动抽牌支持单张和三张牌阵");
        }
        List<TarotCard> deck = readings.shuffledDeck();
        if (deck.size() != DECK_SIZE) {
            throw new BizException(500, "78 张牌组数据不完整");
        }
        LocalDateTime now = LocalDateTime.now();
        drafts.deleteExpired(userId, now);
        String id = UUID.randomUUID().toString();
        String deckIds = deck.stream().map(card -> card.getId().toString()).collect(Collectors.joining(","));
        drafts.insert(new Draft(id, userId, layout.spread().getCode(), request.question(),
                !Boolean.FALSE.equals(request.allowReversed()), deckIds, count, now.plusMinutes(30), null, null));
        return new ManualDrawDraft(id, DECK_SIZE,
                layout.positions().stream().map(TarotSpreadPosition::getPositionName).toList());
    }

    @Transactional
    public ReadingDetail finish(Long userId, String draftId, List<Integer> slots) {
        Draft draft = drafts.lockOwned(draftId, userId);
        if (draft == null) {
            throw new BizException(404, "这副牌已失效，请重新开始");
        }
        if (slots.size() != draft.drawCount() || new HashSet<>(slots).size() != slots.size()
                || slots.stream().anyMatch(slot -> slot == null || slot < 0 || slot >= DECK_SIZE)) {
            throw new BizException(400, "请选择正确数量且不重复的牌");
        }
        String selected = slots.stream().map(Object::toString).collect(Collectors.joining(","));
        if (draft.sessionId() != null) {
            if (!selected.equals(draft.selectedSlots())) {
                throw new BizException(409, "这副牌已完成，请打开历史记录");
            }
            return readings.detail(userId, draft.sessionId());
        }
        if (!draft.expiresAt().isAfter(LocalDateTime.now())) {
            throw new BizException(410, "这副牌已过期，请重新开始");
        }
        var layout = readings.layout(draft.spreadCode());
        if (layout.positions().size() != draft.drawCount()) {
            throw new BizException(409, "牌阵已更新，请重新开始");
        }
        String[] deck = draft.deck().split(",");
        List<Long> ids = slots.stream().map(slot -> Long.valueOf(deck[slot])).toList();
        ReadingDetail result = readings.save(userId, draft.question(), draft.allowReversed(),
                layout, readings.cardsInOrder(ids));
        drafts.complete(draftId, result.sessionId(), selected);
        return result;
    }
}
