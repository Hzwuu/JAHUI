package com.moontarot.module.reading.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * ReadingSnapshotLoader:只从服务端抽牌数据组装完整快照,
 * 正逆位牌义必须匹配实际 orientation。
 */
@ExtendWith(MockitoExtension.class)
class ReadingSnapshotLoaderTest {

    @Mock
    private TarotSessionMapper sessionMapper;
    @Mock
    private TarotDrawMapper drawMapper;
    @Mock
    private TarotCardMapper cardMapper;
    @Mock
    private TarotCardMeaningMapper meaningMapper;
    @Mock
    private TarotSpreadMapper spreadMapper;
    @Mock
    private TarotSpreadPositionMapper positionMapper;

    @InjectMocks
    private ReadingSnapshotLoader loader;

    private TarotSession session;
    private TarotSpread spread;
    private List<TarotSpreadPosition> positions;
    private List<TarotDraw> draws;
    private List<TarotCard> cards;
    private List<TarotCardMeaning> meanings;

    @BeforeEach
    void setUp() {
        session = new TarotSession();
        session.setId(10L);
        session.setUserId(5L);
        session.setSpreadId(1L);
        session.setQuestion("我的事业如何?");
        session.setStatus(SessionStatus.COMPLETED);

        spread = new TarotSpread();
        spread.setId(1L);
        spread.setCode("three");
        spread.setNameZh("三张牌阵");
        spread.setDescription("时间之流");
        spread.setCardCount(3);

        positions = new ArrayList<>();
        String[] names = {"过去", "现在", "未来"};
        for (int i = 1; i <= 3; i++) {
            TarotSpreadPosition p = new TarotSpreadPosition();
            p.setSpreadId(1L);
            p.setPositionOrder(i);
            p.setPositionName(names[i - 1]);
            p.setPositionMeaning("位置含义" + i);
            positions.add(p);
        }

        draws = new ArrayList<>();
        cards = new ArrayList<>();
        meanings = new ArrayList<>();
        long[] ids = {100L, 101L, 102L};
        String[] codes = {"major-00", "cups-01", "swords-10"};
        String[] zh = {"愚者", "圣杯王牌", "宝剑十"};
        Orientation[] orientations = {Orientation.UPRIGHT, Orientation.REVERSED, Orientation.UPRIGHT};
        for (int i = 0; i < 3; i++) {
            TarotDraw draw = new TarotDraw();
            draw.setSessionId(10L);
            draw.setCardId(ids[i]);
            draw.setPositionOrder(i + 1);
            draw.setOrientation(orientations[i]);
            draws.add(draw);

            TarotCard card = new TarotCard();
            card.setId(ids[i]);
            card.setCode(codes[i]);
            card.setNameZh(zh[i]);
            card.setNameEn("Card " + i);
            cards.add(card);

            for (Orientation orientation : Orientation.values()) {
                TarotCardMeaning meaning = new TarotCardMeaning();
                meaning.setCardId(ids[i]);
                meaning.setOrientation(orientation);
                meaning.setMeaning(codes[i] + "-" + orientation.getCode());
                meanings.add(meaning);
            }
        }
    }

    @Test
    @DisplayName("成功组装快照并使用实际正逆位牌义")
    void loadsCompleteSnapshot() {
        stubQueries();

        ReadingSnapshot snapshot = loader.load(10L);

        assertEquals(10L, snapshot.sessionId());
        assertEquals("three", snapshot.spreadCode());
        assertEquals("三张牌阵", snapshot.spreadNameZh());
        assertEquals("我的事业如何?", snapshot.question());
        assertEquals(3, snapshot.draws().size());
        assertEquals(List.of(1, 2, 3),
                snapshot.draws().stream().map(ReadingSnapshot.DrawSnapshot::positionOrder).toList());
        assertEquals(List.of("UPRIGHT", "REVERSED", "UPRIGHT"),
                snapshot.draws().stream().map(ReadingSnapshot.DrawSnapshot::orientation).toList());
        assertEquals("cups-01-REVERSED", snapshot.draws().get(1).baseMeaning());
        assertEquals("愚者", snapshot.draws().get(0).cardNameZh());
    }

    @Test
    @DisplayName("缺少实际正逆位牌义时拒绝组装")
    void rejectsMissingOrientationMeaning() {
        meanings.removeIf(m -> m.getCardId() == 101L && m.getOrientation() == Orientation.REVERSED);
        stubQueries();

        SnapshotInvalidException e = assertThrows(SnapshotInvalidException.class,
                () -> loader.load(10L));
        assertEquals("卡牌正逆位牌义缺失", e.getMessage());
    }

    private void stubQueries() {
        when(sessionMapper.selectById(10L)).thenReturn(session);
        when(spreadMapper.selectById(1L)).thenReturn(spread);
        when(positionMapper.selectList(any())).thenReturn(positions);
        when(drawMapper.selectList(any())).thenReturn(draws);
        when(cardMapper.selectBatchIds(anyCollection())).thenReturn(cards);
        when(meaningMapper.selectList(any())).thenReturn(meanings);
    }
}
