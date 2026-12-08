package com.moontarot.module.reading.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.moontarot.common.ai.DeepSeekProperties;
import com.moontarot.common.enums.InterpretationApiStatus;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationStatus;
import com.moontarot.common.enums.SessionStatus;
import com.moontarot.common.exception.BizException;
import com.moontarot.module.reading.ai.ReadingSnapshot;
import com.moontarot.module.reading.ai.ReadingSnapshotLoader;
import com.moontarot.module.reading.dto.InterpretationContent;
import com.moontarot.module.reading.dto.InterpretationView;
import com.moontarot.module.reading.entity.TarotInterpretation;
import com.moontarot.module.reading.entity.TarotSession;
import com.moontarot.module.reading.mapper.TarotInterpretationMapper;
import com.moontarot.module.reading.mapper.TarotSessionMapper;
import com.moontarot.module.user.mapper.UserMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

/**
 * 解读任务 API 业务规则:所有权、idempotent create、PENDING 限流、
 * SUCCESS 不覆盖、3 次上限与失败重试。
 */
@ExtendWith(MockitoExtension.class)
class InterpretationTaskServiceTest {
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path budgetDirectory;

    private java.nio.file.Path budget(String value) throws Exception {
        var file = budgetDirectory.resolve("budget");
        java.nio.file.Files.writeString(file, value);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "budgetFile", file.toString());
        org.springframework.test.util.ReflectionTestUtils.setField(service, "callLimit", 5);
        return file;
    }

    @Test void exhaustedBudgetRejectsCreateWithoutPendingInsert() throws Exception {
        var file = budget("5");
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(snapshotLoader.load(10L)).thenReturn(snapshot());
        assertEquals(429, assertThrows(BizException.class, () -> service.create(5L, 10L)).getCode());
        verify(interpretationMapper, never()).insert(any(TarotInterpretation.class));
        assertEquals("5", java.nio.file.Files.readString(file));
    }

    @Test void exhaustedBudgetRejectsRetryWithoutStateChange() throws Exception {
        budget("5");
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(interpretationMapper.selectOne(any())).thenReturn(interpretation(10L, InterpretationStatus.FAILED, 1));
        assertEquals(429, assertThrows(BizException.class, () -> service.retry(5L, 10L)).getCode());
        verify(interpretationMapper, never()).retryFailed(any(), any(), any(), anyInt());
    }

    @Test void exhaustedBudgetStillAllowsSuccessReadAndIdempotentCreate() throws Exception {
        budget("5");
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        var success = interpretation(10L, InterpretationStatus.SUCCESS, 1);
        success.setContentJson(jsonMapper.writeValueAsString(content()));
        when(interpretationMapper.selectOne(any())).thenReturn(success);
        assertNotNull(service.status(5L, 10L).content());
        assertEquals(InterpretationApiStatus.SUCCESS, service.create(5L, 10L).status());
        verify(interpretationMapper, never()).insert(any(TarotInterpretation.class));
    }

    @Test void corruptBudgetRejectsCreateWithoutPendingInsert() throws Exception {
        budget("broken");
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(snapshotLoader.load(10L)).thenReturn(snapshot());
        assertEquals(503, assertThrows(BizException.class, () -> service.create(5L, 10L)).getCode());
        verify(interpretationMapper, never()).insert(any(TarotInterpretation.class));
    }

    @Mock
    private TarotSessionMapper sessionMapper;
    @Mock
    private TarotInterpretationMapper interpretationMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private ReadingSnapshotLoader snapshotLoader;
    @Mock
    private DeepSeekProperties deepSeekProperties;

    private final JsonMapper jsonMapper = new JsonMapper();
    private InterpretationTaskService service;

    @BeforeEach
    void setUp() {
        service = new InterpretationTaskService(
                sessionMapper, interpretationMapper, userMapper, snapshotLoader,
                deepSeekProperties, jsonMapper, 3, 120, 2000);
        lenient().when(deepSeekProperties.getApiKey()).thenReturn("test-key-not-real");
        lenient().when(deepSeekProperties.getModel()).thenReturn("deepseek-flash");
    }

    @Test
    @DisplayName("首次创建:插入 PENDING 任务并返回轮询契约")
    void createsPendingTask() throws Exception {
        var budgetFile = budget("4");
        TarotSession session = session(10L, 5L, SessionStatus.COMPLETED);
        when(sessionMapper.selectById(10L)).thenReturn(session);
        when(interpretationMapper.selectOne(any())).thenReturn(null);
        when(snapshotLoader.load(10L)).thenReturn(snapshot());
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(interpretationMapper.countPendingByUser(5L)).thenReturn(0);
        when(interpretationMapper.insert(any(TarotInterpretation.class))).thenAnswer(inv -> {
            TarotInterpretation inserted = inv.getArgument(0);
            inserted.setId(77L);
            return 1;
        });

        InterpretationView view = service.create(5L, 10L);

        assertEquals(InterpretationApiStatus.PENDING, view.status());
        assertEquals(0, view.attemptCount());
        assertEquals(3, view.maxAttempts());
        assertEquals(2000L, view.pollAfterMs());
        assertNotNull(view.queuedAt());
        assertFalse(view.retryable());
        verify(interpretationMapper).insert(any(TarotInterpretation.class));
        assertEquals("4", java.nio.file.Files.readString(budgetFile));
    }

    @Test
    @DisplayName("create 在任何普通读取之前先锁定用户行")
    void createLocksUserBeforePlainReads() {
        TarotSession session = session(10L, 5L, SessionStatus.COMPLETED);
        when(sessionMapper.selectById(10L)).thenReturn(session);
        when(interpretationMapper.selectOne(any())).thenReturn(null);
        when(snapshotLoader.load(10L)).thenReturn(snapshot());
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(interpretationMapper.countPendingByUser(5L)).thenReturn(0);
        when(interpretationMapper.insert(any(TarotInterpretation.class))).thenAnswer(inv -> {
            inv.getArgument(0, TarotInterpretation.class).setId(77L);
            return 1;
        });

        service.create(5L, 10L);

        var order = inOrder(userMapper, sessionMapper, interpretationMapper);
        order.verify(userMapper).lockById(5L);
        order.verify(sessionMapper).selectById(10L);
        order.verify(interpretationMapper).countPendingByUser(5L);
    }

    @Test
    @DisplayName("已存在的 SUCCESS 原样返回,不覆盖")
    void createDoesNotOverwriteSuccess() {
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        TarotInterpretation success = interpretation(10L, InterpretationStatus.SUCCESS, 1);
        success.setContentJson(jsonMapper.writeValueAsString(content()));
        when(interpretationMapper.selectOne(any())).thenReturn(success);

        InterpretationView view = service.create(5L, 10L);

        assertEquals(InterpretationApiStatus.SUCCESS, view.status());
        assertNotNull(view.content());
        verify(interpretationMapper, never()).insert(any(TarotInterpretation.class));
    }

    @Test
    @DisplayName("非所属用户统一返回 404")
    void rejectsOtherUserSession() {
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 99L, SessionStatus.COMPLETED));

        BizException e = assertThrows(BizException.class, () -> service.status(5L, 10L));

        assertEquals(404, e.getCode());
    }

    @Test
    @DisplayName("单用户已有 PENDING 时拒绝创建")
    void rejectsSecondPendingTaskForUser() {
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(interpretationMapper.selectOne(any())).thenReturn(null);
        when(snapshotLoader.load(10L)).thenReturn(snapshot());
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(interpretationMapper.countPendingByUser(5L)).thenReturn(1);

        BizException e = assertThrows(BizException.class, () -> service.create(5L, 10L));

        assertEquals(409, e.getCode());
        verify(interpretationMapper, never()).insert(any(TarotInterpretation.class));
    }

    @Test
    @DisplayName("AI Key/Model 未配置时创建失败(503)")
    void rejectsMissingAiConfiguration() {
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(interpretationMapper.selectOne(any())).thenReturn(null);
        when(snapshotLoader.load(10L)).thenReturn(snapshot());
        when(deepSeekProperties.getApiKey()).thenReturn("");

        BizException e = assertThrows(BizException.class, () -> service.create(5L, 10L));

        assertEquals(503, e.getCode());
    }

    @Test
    @DisplayName("FAILED 且 attempts < 3 可显式重试")
    void retriesFailedTask() {
        TarotInterpretation failed = interpretation(10L, InterpretationStatus.FAILED, 1);
        failed.setErrorCode(InterpretationErrorCode.TIMEOUT);
        TarotInterpretation pending = interpretation(10L, InterpretationStatus.PENDING, 1);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(interpretationMapper.selectOne(any())).thenReturn(failed, pending);
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(interpretationMapper.countPendingByUser(5L)).thenReturn(0);
        when(interpretationMapper.retryFailed(any(), any(), any(), anyInt())).thenReturn(1);

        InterpretationView view = service.retry(5L, 10L);

        assertEquals(InterpretationApiStatus.PENDING, view.status());
        assertNotNull(view.queuedAt());
        assertTrue(view.pollAfterMs() >= 500);
    }

    @Test
    @DisplayName("SUCCESS 不覆盖,PENDING 与 attempts 用尽不可重试")
    void rejectsInvalidRetryStates() {
        when(userMapper.lockById(5L)).thenReturn(5L);
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(interpretationMapper.selectOne(any()))
                .thenReturn(interpretation(10L, InterpretationStatus.SUCCESS, 1));
        assertEquals(409, assertThrows(BizException.class, () -> service.retry(5L, 10L)).getCode());

        when(interpretationMapper.selectOne(any()))
                .thenReturn(interpretation(10L, InterpretationStatus.PENDING, 1));
        assertEquals(409, assertThrows(BizException.class, () -> service.retry(5L, 10L)).getCode());

        when(interpretationMapper.selectOne(any()))
                .thenReturn(interpretation(10L, InterpretationStatus.FAILED, 3));
        assertEquals(409, assertThrows(BizException.class, () -> service.retry(5L, 10L)).getCode());
    }

    @Test
    @DisplayName("无解读记录时状态为 NONE 而不是 404")
    void returnsNoneWhenNoTask() {
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(interpretationMapper.selectOne(any())).thenReturn(null);

        InterpretationView view = service.status(5L, 10L);

        assertEquals(InterpretationApiStatus.NONE, view.status());
        assertEquals(0, view.attemptCount());
        assertEquals(3, view.maxAttempts());
    }

    @Test
    void unconfirmedAcceptanceSessionCannotCreateOrRetry() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "acceptanceSessionId", 0L);
        assertEquals(503, assertThrows(BizException.class, () -> service.create(5L, 10L)).getCode());
        assertEquals(503, assertThrows(BizException.class, () -> service.retry(5L, 10L)).getCode());
        org.mockito.Mockito.verifyNoInteractions(sessionMapper, interpretationMapper, userMapper);
    }

    @Test
    void reportsClaimedTaskAsRunning() {
        var claimed = interpretation(10L, InterpretationStatus.PENDING, 1);
        claimed.setExecutionLeaseUntil(LocalDateTime.now().plusMinutes(1));
        when(sessionMapper.selectById(10L)).thenReturn(session(10L, 5L, SessionStatus.COMPLETED));
        when(interpretationMapper.selectOne(any())).thenReturn(claimed);

        var view = service.status(5L, 10L);

        assertEquals(InterpretationApiStatus.RUNNING, view.status());
        assertNotNull(view.pollAfterMs());
    }

    private static TarotSession session(Long id, Long userId, SessionStatus status) {
        TarotSession session = new TarotSession();
        session.setId(id);
        session.setUserId(userId);
        session.setSpreadId(1L);
        session.setStatus(status);
        return session;
    }

    private static TarotInterpretation interpretation(Long sessionId, InterpretationStatus status,
                                                      int attempts) {
        TarotInterpretation interpretation = new TarotInterpretation();
        interpretation.setId(77L);
        interpretation.setSessionId(sessionId);
        interpretation.setProvider("deepseek");
        interpretation.setModel("deepseek-flash");
        interpretation.setStatus(status);
        interpretation.setAttemptCount(attempts);
        interpretation.setQueuedAt(LocalDateTime.now());
        interpretation.setQueueDeadline(LocalDateTime.now().plusSeconds(120));
        return interpretation;
    }

    private static ReadingSnapshot snapshot() {
        return new ReadingSnapshot(
                10L, "single", "单张牌阵", "说明", "问题",
                List.of(new ReadingSnapshot.DrawSnapshot(
                        1, "核心指引", "位置", "major-00", "愚者", "The Fool",
                        "UPRIGHT", "基础牌义")));
    }

    private static InterpretationContent content() {
        return new InterpretationContent(
                1, "主题", "摘要", List.of(), List.of(), List.of(), List.of(), "安全说明");
    }
}
