package com.moontarot.module.reading.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.moontarot.common.enums.Orientation;
import com.moontarot.common.enums.SessionStatus;
import com.moontarot.common.exception.BizException;
import com.moontarot.module.card.entity.TarotCard;
import com.moontarot.module.card.entity.TarotCardMeaning;
import com.moontarot.module.card.mapper.TarotCardMapper;
import com.moontarot.module.card.mapper.TarotCardMeaningMapper;
import com.moontarot.module.reading.dto.CreateReadingRequest;
import com.moontarot.module.reading.dto.ReadingDetail;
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
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * ReadingService 单元测试(Mockito 模拟 Mapper,不依赖数据库):
 * 抽牌无重复、正逆位合法、会话归属、404 隔离。
 */
@ExtendWith(MockitoExtension.class)
class ReadingServiceTest {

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
    private ReadingService readingService;

    private TarotSpread spread;
    private List<TarotSpreadPosition> positions;
    private List<TarotCard> allCards;

    @BeforeEach
    void setUp() {
        spread = new TarotSpread();
        spread.setId(1L);
        spread.setCode("three");
        spread.setNameZh("三张牌阵");
        spread.setCardCount(3);
        spread.setIsActive(1);

        positions = new ArrayList<>();
        String[] names = {"过去", "现在", "未来"};
        for (int i = 1; i <= 3; i++) {
            TarotSpreadPosition p = new TarotSpreadPosition();
            p.setId((long) i);
            p.setSpreadId(1L);
            p.setPositionOrder(i);
            p.setPositionName(names[i - 1]);
            positions.add(p);
        }

        allCards = new ArrayList<>();
        for (long i = 1; i <= 78; i++) {
            TarotCard card = new TarotCard();
            card.setId(i);
            card.setCode("card-" + i);
            card.setNameZh("测试牌" + i);
            allCards.add(card);
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = {true, false})
    @DisplayName("抽牌:78 张中无重复抽取,正逆位合法,会话与抽牌同一事务落库")
    void createDrawsDistinctCardsWithValidOrientations(Boolean allowReversed) {
        when(spreadMapper.selectOne(any())).thenReturn(spread);
        when(positionMapper.selectList(any())).thenReturn(positions);
        when(cardMapper.selectList(isNull())).thenReturn(allCards);
        when(meaningMapper.selectList(any())).thenReturn(List.of());
        doAnswer(inv -> {
            ((TarotSession) inv.getArgument(0)).setId(100L);
            return 1;
        }).when(sessionMapper).insert(any(TarotSession.class));
        when(drawMapper.insert(any(TarotDraw.class))).thenReturn(1);

        ReadingDetail result = readingService.create(5L,
                new CreateReadingRequest("three", "我的事业如何?", allowReversed));

        // 会话归属与状态
        ArgumentCaptor<TarotSession> sessionCaptor = ArgumentCaptor.forClass(TarotSession.class);
        verify(sessionMapper).insert(sessionCaptor.capture());
        assertEquals(5L, sessionCaptor.getValue().getUserId());
        assertEquals(1L, sessionCaptor.getValue().getSpreadId());
        assertEquals(SessionStatus.COMPLETED, sessionCaptor.getValue().getStatus());
        assertEquals("我的事业如何?", sessionCaptor.getValue().getQuestion());

        // 抽牌数量、无重复、牌 ID 范围
        ArgumentCaptor<TarotDraw> drawCaptor = ArgumentCaptor.forClass(TarotDraw.class);
        verify(drawMapper, times(3)).insert(drawCaptor.capture());
        List<TarotDraw> inserted = drawCaptor.getAllValues();
        Set<Long> cardIds = inserted.stream().map(TarotDraw::getCardId).collect(Collectors.toSet());
        assertEquals(3, cardIds.size(), "抽牌不得重复");
        cardIds.forEach(id -> assertTrue(id >= 1 && id <= 78, "牌 ID 超出范围: " + id));

        // 位置顺序 1..3 各一次,正逆位合法
        Set<Integer> orders = inserted.stream().map(TarotDraw::getPositionOrder)
                .collect(Collectors.toSet());
        assertEquals(Set.of(1, 2, 3), orders);
        inserted.forEach(d -> assertNotNull(d.getOrientation(), "每张牌必须有正逆位"));
        inserted.forEach(d -> assertTrue(d.getOrientation() == Orientation.UPRIGHT
                || d.getOrientation() == Orientation.REVERSED));
        if (Boolean.FALSE.equals(allowReversed)) {
            inserted.forEach(d -> assertEquals(Orientation.UPRIGHT, d.getOrientation()));
        }

        // 返回详情完整
        assertEquals(3, result.draws().size());
        assertEquals("three", result.spreadCode());
        assertEquals("三张牌阵", result.spreadNameZh());
        assertNotNull(result.createdAt());
        assertEquals(Set.of(1, 2, 3),
                result.draws().stream().map(d -> d.positionOrder()).collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("牌阵不存在或停用时返回 404")
    void createRejectsUnknownSpread() {
        when(spreadMapper.selectOne(any())).thenReturn(null);
        BizException e = assertThrows(BizException.class,
                () -> readingService.create(5L, new CreateReadingRequest("nope", null, null)));
        assertEquals(404, e.getCode());
    }

    @Test
    @DisplayName("详情:不存在或非所属用户的记录统一返回 404")
    void detailIsolatedByOwner() {
        when(sessionMapper.selectById(1L)).thenReturn(null);
        assertThrows(BizException.class, () -> readingService.detail(5L, 1L));

        TarotSession others = new TarotSession();
        others.setId(2L);
        others.setUserId(99L);
        when(sessionMapper.selectById(2L)).thenReturn(others);
        BizException e = assertThrows(BizException.class,
                () -> readingService.detail(5L, 2L));
        assertEquals(404, e.getCode());
    }

    @Test
    @DisplayName("详情:所属用户可完整还原牌面(位置名、卡牌、正逆位牌义)")
    void detailRestoresFullReading() {
        TarotSession session = new TarotSession();
        session.setId(10L);
        session.setUserId(5L);
        session.setSpreadId(1L);
        session.setQuestion("q");
        session.setStatus(SessionStatus.COMPLETED);
        when(sessionMapper.selectById(10L)).thenReturn(session);
        when(spreadMapper.selectById(1L)).thenReturn(spread);
        when(positionMapper.selectList(any())).thenReturn(positions);

        List<TarotDraw> draws = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            TarotDraw draw = new TarotDraw();
            draw.setId((long) i);
            draw.setSessionId(10L);
            draw.setCardId((long) i);
            draw.setPositionOrder(i);
            draw.setOrientation(i % 2 == 1 ? Orientation.UPRIGHT : Orientation.REVERSED);
            draws.add(draw);
        }
        when(drawMapper.selectList(any())).thenReturn(draws);
        when(cardMapper.selectBatchIds(anyCollection())).thenReturn(allCards.subList(0, 3));

        List<TarotCardMeaning> meanings = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            meanings.add(meaning((long) i, Orientation.UPRIGHT, "正位含义" + i));
            meanings.add(meaning((long) i, Orientation.REVERSED, "逆位含义" + i));
        }
        when(meaningMapper.selectList(any())).thenReturn(meanings);

        ReadingDetail result = readingService.detail(5L, 10L);

        assertEquals(3, result.draws().size());
        assertEquals(Set.of("过去", "现在", "未来"),
                result.draws().stream().map(d -> d.positionName()).collect(Collectors.toSet()));
        assertEquals("正位含义1", result.draws().get(0).meaning());
        assertEquals("逆位含义2", result.draws().get(1).meaning());
        assertEquals("card-3", result.draws().get(2).card().code());
    }

    private static TarotCardMeaning meaning(long cardId, Orientation orientation, String text) {
        TarotCardMeaning m = new TarotCardMeaning();
        m.setCardId(cardId);
        m.setOrientation(orientation);
        m.setMeaning(text);
        return m;
    }
}
