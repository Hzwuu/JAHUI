package com.moontarot.module.reading.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.moontarot.common.exception.BizException;
import com.moontarot.module.card.entity.TarotCard;
import com.moontarot.module.reading.dto.ReadingDetail;
import com.moontarot.module.reading.mapper.ManualDrawMapper;
import com.moontarot.module.reading.mapper.ManualDrawMapper.Draft;
import com.moontarot.module.spread.entity.TarotSpread;
import com.moontarot.module.spread.entity.TarotSpreadPosition;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class ManualDrawServiceTest {
    private static final String ID = "12345678-0000-0000-0000-000000000000";
    private static final Long USER = 5L;
    private final ManualDrawMapper drafts = mock(ManualDrawMapper.class);
    private final ReadingService readings = mock(ReadingService.class);
    private final ManualDrawService service = new ManualDrawService(drafts, readings);

    @Test
    void mapsSelectedSlotsToTheirCardsInTapOrder() {
        String deck = LongStream.iterate(78, n -> n - 1).limit(78)
                .mapToObj(Long::toString).collect(Collectors.joining(","));
        var draft = new Draft(ID, USER, "three", "我的问题", false, deck, 3,
                LocalDateTime.now().plusMinutes(5), null, null);
        var layout = new ReadingService.Layout(new TarotSpread(),
                List.of(new TarotSpreadPosition(), new TarotSpreadPosition(), new TarotSpreadPosition()));
        List<TarotCard> cards = List.of(new TarotCard(), new TarotCard(), new TarotCard());
        var detail = new ReadingDetail(41L, "three", "三张", "我的问题", LocalDateTime.now(), List.of());
        when(drafts.lockOwned(ID, USER)).thenReturn(draft);
        when(readings.layout("three")).thenReturn(layout);
        when(readings.cardsInOrder(List.of(1L, 78L, 42L))).thenReturn(cards);
        when(readings.save(USER, "我的问题", false, layout, cards)).thenReturn(detail);

        assertSame(detail, service.finish(USER, ID, List.of(77, 0, 36)));
        verify(drafts).complete(ID, 41L, "77,0,36");
    }

    @Test
    void rejectsAnExpiredDeckBeforeSaving() {
        when(drafts.lockOwned(ID, USER)).thenReturn(new Draft(ID, USER, "single", null,
                false, "", 1, LocalDateTime.now().minusMinutes(1), null, null));

        assertEquals(410, assertThrows(BizException.class,
                () -> service.finish(USER, ID, List.of(4))).getCode());
        verifyNoInteractions(readings);
    }
}
