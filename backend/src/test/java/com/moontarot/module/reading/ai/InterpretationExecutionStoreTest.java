package com.moontarot.module.reading.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.moontarot.common.ai.AiProviderResponse;
import com.moontarot.common.ai.AiUsage;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import com.moontarot.module.reading.dto.InterpretationContent;
import com.moontarot.module.reading.entity.TarotInterpretation;
import com.moontarot.module.reading.entity.TarotInterpretationAttempt;
import com.moontarot.module.reading.mapper.TarotInterpretationAttemptMapper;
import com.moontarot.module.reading.mapper.TarotInterpretationMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

/**
 * Store 的条件 claim/成功/失败/恢复逻辑。真实数据库并发由条件 UPDATE 保证;
 * 这里验证“更新 0 行即失去 claim”等状态机分支。
 */
@ExtendWith(MockitoExtension.class)
class InterpretationExecutionStoreTest {
    @org.junit.jupiter.api.Test
    void scopesClaimToAcceptanceSession() {
        org.springframework.test.util.ReflectionTestUtils.setField(store, "acceptanceSessionId", 12L);
        var now = java.time.LocalDateTime.now();
        org.junit.jupiter.api.Assertions.assertTrue(store.claimNext(now, 1, 180).isEmpty());
        org.mockito.Mockito.verify(interpretationMapper).selectClaimableForSession(now, 1, 12L);
        org.mockito.Mockito.verify(interpretationMapper, org.mockito.Mockito.never())
                .selectClaimableId(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Mock
    private TarotInterpretationMapper interpretationMapper;
    @Mock
    private TarotInterpretationAttemptMapper attemptMapper;

    private InterpretationExecutionStore store;
    private final LocalDateTime now = LocalDateTime.of(2026, 11, 18, 12, 0);

    @BeforeEach
    void setUp() {
        store = new InterpretationExecutionStore(interpretationMapper, attemptMapper,
                new JsonMapper());
    }

    @Test
    @DisplayName("claim 成功时插入 attempt_no=1 并返回 token")
    void claimsTaskAndCreatesAttempt() {
        TarotInterpretation claimed = interpretation(10L, "deepseek-flash");
        claimed.setAttemptCount(1);
        when(interpretationMapper.selectClaimableId(now, 3)).thenReturn(10L);
        when(interpretationMapper.claim(eq(10L), anyString(), eq(now),
                any(LocalDateTime.class), eq(3))).thenReturn(1);
        when(interpretationMapper.selectById(10L)).thenReturn(claimed);
        when(attemptMapper.insert(any(TarotInterpretationAttempt.class))).thenAnswer(inv -> {
            inv.getArgument(0, TarotInterpretationAttempt.class).setId(100L);
            return 1;
        });

        Optional<InterpretationExecutionStore.Claim> claim = store.claimNext(now, 3, 180);

        assertTrue(claim.isPresent());
        assertEquals(1, claim.get().attemptNo());
        assertEquals(100L, claim.get().attemptId());
        assertEquals("deepseek-flash", claim.get().model());
        verify(attemptMapper).insert(any(TarotInterpretationAttempt.class));
    }

    @Test
    @DisplayName("条件 claim 更新 0 行时不插入 attempt")
    void doesNotCreateAttemptWhenClaimLost() {
        when(interpretationMapper.selectClaimableId(now, 3)).thenReturn(10L);
        when(interpretationMapper.claim(eq(10L), anyString(), eq(now),
                any(LocalDateTime.class), eq(3))).thenReturn(0);

        Optional<InterpretationExecutionStore.Claim> claim = store.claimNext(now, 3, 180);

        assertTrue(claim.isEmpty());
        verify(attemptMapper, never()).insert(any(TarotInterpretationAttempt.class));
    }

    @Test
    @DisplayName("成功写入主表与 attempt")
    void completesSuccess() {
        ClaimFixture fixture = fixture();
        when(interpretationMapper.markSuccess(eq(fixture.claim.interpretationId()),
                eq(fixture.claim.attemptToken()), anyString(), eq("deepseek-flash"),
                eq("phase5.2-v1"), eq(1), any(LocalDateTime.class))).thenReturn(1);
        when(attemptMapper.markSuccess(eq(fixture.claim.attemptId()),
                eq(fixture.claim.attemptToken()), eq("resp-1"), eq("COMPLETED"),
                eq(10), eq(20), eq(5), eq(30), any(LocalDateTime.class))).thenReturn(1);

        assertTrue(store.completeSuccess(fixture.claim, fixture.response,
                content(), bundle(), now));
    }

    @Test
    @DisplayName("主表成功更新 0 行时只标记 attempt STALE")
    void marksStaleWhenSuccessClaimLost() {
        ClaimFixture fixture = fixture();
        when(interpretationMapper.markSuccess(any(), anyString(), anyString(), anyString(),
                anyString(), anyInt(), any(LocalDateTime.class))).thenReturn(0);
        when(attemptMapper.markStale(eq(fixture.claim.attemptId()),
                eq(fixture.claim.attemptToken()), any(LocalDateTime.class))).thenReturn(1);

        assertFalse(store.completeSuccess(fixture.claim, fixture.response,
                content(), bundle(), now));

        verify(attemptMapper).markStale(eq(fixture.claim.attemptId()),
                eq(fixture.claim.attemptToken()), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("失败写入主表与 attempt,保留脱敏错误码")
    void completesFailure() {
        ClaimFixture fixture = fixture();
        when(interpretationMapper.markFailed(eq(fixture.claim.interpretationId()),
                eq(fixture.claim.attemptToken()), eq("TIMEOUT"), anyString(),
                eq("deepseek-flash"), eq("phase5.2-v1"), eq(1),
                any(LocalDateTime.class))).thenReturn(1);
        when(attemptMapper.markFailed(eq(fixture.claim.attemptId()),
                eq(fixture.claim.attemptToken()), eq("TIMEOUT"), eq("req-1"),
                eq("ERROR"), eq(1), eq(2), eq(3), eq(6),
                any(LocalDateTime.class))).thenReturn(1);

        assertTrue(store.completeFailure(fixture.claim, InterpretationErrorCode.TIMEOUT,
                "AI 请求超时", InterpretationFinishState.ERROR, "req-1",
                new AiUsage(1, 2, 3, 6), bundle(), now));
    }

    @Test
    @DisplayName("队列超时只更新主表,不自动重试")
    void recoversQueueTimeout() {
        when(interpretationMapper.selectQueueTimeoutIds(now, 20)).thenReturn(List.of(1L, 2L));
        when(interpretationMapper.markQueueTimeout(1L, now)).thenReturn(1);
        when(interpretationMapper.markQueueTimeout(2L, now)).thenReturn(0);

        assertEquals(1, store.recoverQueueTimeouts(now, 20));
    }

    @Test
    @DisplayName("租约过期标记主表 FAILED/attempt INTERRUPTED")
    void recoversExpiredLease() {
        TarotInterpretation interpretation = interpretation(1L, "deepseek-flash");
        interpretation.setAttemptToken("token-1");
        when(interpretationMapper.selectExpiredLeaseIds(now, 20)).thenReturn(List.of(1L));
        when(interpretationMapper.selectById(1L)).thenReturn(interpretation);
        when(interpretationMapper.markInterrupted(1L, "token-1", now)).thenReturn(1);
        when(attemptMapper.markInterrupted(1L, "token-1", now)).thenReturn(1);

        assertEquals(1, store.recoverExpiredLeases(now, 20));
    }

    private static ClaimFixture fixture() {
        InterpretationExecutionStore.Claim claim = new InterpretationExecutionStore.Claim(
                10L, 100L, 1, "token-1", 5L, "deepseek", "deepseek-flash");
        AiProviderResponse response = new AiProviderResponse(
                "{\"overallTheme\":\"主题\"}",
                InterpretationFinishState.COMPLETED,
                "completed",
                new AiUsage(10, 20, 5, 30),
                "resp-1",
                "deepseek-flash");
        return new ClaimFixture(claim, response);
    }

    private static InterpretationContent content() {
        return new InterpretationContent(
                1, "主题", "摘要", List.of(), List.of(), List.of(), List.of(), "安全说明");
    }

    private static PromptBundle bundle() {
        return new PromptBundle("phase5.2-v1", 1, "system", "payload", "{}");
    }

    private static TarotInterpretation interpretation(Long sessionId, String model) {
        TarotInterpretation interpretation = new TarotInterpretation();
        interpretation.setId(sessionId * 10);
        interpretation.setSessionId(sessionId);
        interpretation.setProvider("deepseek");
        interpretation.setModel(model);
        interpretation.setStatus(com.moontarot.common.enums.InterpretationStatus.PENDING);
        interpretation.setAttemptCount(1);
        interpretation.setQueuedAt(LocalDateTime.now());
        return interpretation;
    }

    private record ClaimFixture(InterpretationExecutionStore.Claim claim,
                                AiProviderResponse response) {
    }
}
