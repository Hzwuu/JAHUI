package com.moontarot.module.reading.ai;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.moontarot.common.ai.AiProvider;
import com.moontarot.common.ai.AiProviderException;
import com.moontarot.common.ai.AiProviderResponse;
import com.moontarot.common.ai.AiReasoningEffort;
import com.moontarot.common.ai.AiUsage;
import com.moontarot.common.ai.DeepSeekProperties;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.common.enums.InterpretationFinishState;
import com.moontarot.module.reading.dto.InterpretationContent;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Worker 单次执行:快照 -> Prompt -> RUNNING -> Provider -> Validator -> 成功/失败。
 * 使用 Mock Provider,不访问真实 API。
 */
@ExtendWith(MockitoExtension.class)
class InterpretationWorkerTest {
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path budgetDirectory;

    @Test void concurrentClaimsWithOneSlotMakeOnlyOneProviderCall() throws Exception {
        var file = budgetDirectory.resolve("budget");
        java.nio.file.Files.writeString(file, "4");
        org.springframework.test.util.ReflectionTestUtils.setField(worker, "budgetFile", file.toString());
        org.springframework.test.util.ReflectionTestUtils.setField(worker, "callLimit", 5);
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        when(provider.generate(any(), any(Duration.class))).thenThrow(
                new AiProviderException(InterpretationErrorCode.TIMEOUT, "合成超时", false));
        var other = new InterpretationExecutionStore.Claim(11L, 101L, 1, "token-2", 5L, "deepseek", "deepseek-flash");
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.<java.util.concurrent.Callable<Void>>of(
                    () -> { worker.executeClaim(claim); return null; },
                    () -> { worker.executeClaim(other); return null; }));
            for (var result : results) result.get();
        }
        verify(provider, org.mockito.Mockito.times(1)).generate(any(), any(Duration.class));
        verify(store).completeFailure(any(), eq(InterpretationErrorCode.BUDGET_EXHAUSTED),
                eq(PersistentCallBudget.EXHAUSTED_MESSAGE), eq(null), eq(null), eq(null), eq(null), any());
        org.junit.jupiter.api.Assertions.assertEquals("5", java.nio.file.Files.readString(file));
    }

    @Test void pollingSettlesAnAlreadyQueuedTaskAfterBudgetIsExhausted() {
        org.springframework.test.util.ReflectionTestUtils.setField(worker, "callLimit", 0);
        when(store.claimNext(any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(java.util.Optional.of(claim), java.util.Optional.empty());
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        org.mockito.Mockito.doAnswer(inv -> { inv.getArgument(0, Runnable.class).run(); return null; })
                .when(executor).execute(any(Runnable.class));
        worker.poll();
        verify(provider, never()).generate(any(), any(Duration.class));
        verify(store).completeFailure(eq(claim), eq(InterpretationErrorCode.BUDGET_EXHAUSTED),
                eq(PersistentCallBudget.EXHAUSTED_MESSAGE), eq(null), eq(null), eq(null), eq(null), any());
    }

    @Test void unreadableBudgetFailsSafelyWithoutCallingProvider() throws Exception {
        var file = budgetDirectory.resolve("budget");
        java.nio.file.Files.writeString(file, "broken");
        org.springframework.test.util.ReflectionTestUtils.setField(worker, "budgetFile", file.toString());
        org.springframework.test.util.ReflectionTestUtils.setField(worker, "callLimit", 5);
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        worker.executeClaim(claim);
        verify(provider, never()).generate(any(), any(Duration.class));
        verify(store).completeFailure(eq(claim), eq(InterpretationErrorCode.PROVIDER_ERROR),
                eq(PersistentCallBudget.UNAVAILABLE_MESSAGE), eq(null), eq(null), eq(null), eq(bundle), any());
        org.junit.jupiter.api.Assertions.assertEquals("broken", java.nio.file.Files.readString(file));
    }

    @Mock
    private InterpretationExecutionStore store;
    @Mock
    private ReadingSnapshotLoader snapshotLoader;
    @Mock
    private InterpretationPromptBuilder promptBuilder;
    @Mock
    private AiProvider provider;
    @Mock
    private InterpretationValidator validator;
    @Mock
    private DeepSeekProperties properties;
    @Mock
    private ThreadPoolTaskExecutor executor;

    private InterpretationWorker worker;

    private final ReadingSnapshot snapshot = new ReadingSnapshot(
            5L, "single", "单张牌阵", "说明", "问题",
            List.of(new ReadingSnapshot.DrawSnapshot(
                    1, "核心指引", "位置", "major-00", "愚者", "The Fool",
                    "UPRIGHT", "基础牌义")));
    private final PromptBundle bundle = new PromptBundle(
            "phase5.2-v1", 1, "system", "payload", "{}");
    private final InterpretationExecutionStore.Claim claim =
            new InterpretationExecutionStore.Claim(
                    10L, 100L, 1, "token-1", 5L, "deepseek", "deepseek-flash");

    @BeforeEach
    void setUp() {
        worker = new InterpretationWorker(store, snapshotLoader, promptBuilder, provider,
                validator, properties, executor, 2, 3, 180, true);
        lenient().when(properties.getReasoningEffort()).thenReturn(AiReasoningEffort.HIGH);
        lenient().when(properties.getMaxOutputTokens()).thenReturn(4000);
        lenient().when(properties.getOverallTimeoutSeconds()).thenReturn(150);
    }

    @Test
    void oneCallLimitStopsASecondProviderInvocation() {
        org.springframework.test.util.ReflectionTestUtils.setField(worker, "callLimit", 1);
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        when(provider.generate(any(), any(Duration.class))).thenThrow(
                new AiProviderException(InterpretationErrorCode.TIMEOUT, "合成超时", false));

        worker.executeClaim(claim);
        worker.executeClaim(claim);

        verify(provider, org.mockito.Mockito.times(1)).generate(any(), any(Duration.class));
    }

    @Test
    @DisplayName("成功路径写入主表与 attempt")
    void executesSuccessfully() {
        AiProviderResponse response = new AiProviderResponse(
                "{}", InterpretationFinishState.COMPLETED, "completed",
                new AiUsage(10, 20, 5, 30), "req-1", "deepseek-flash");
        InterpretationContent content = content();
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        when(provider.generate(any(), any(Duration.class))).thenReturn(response);
        when(validator.validate(response, snapshot)).thenReturn(content);
        when(store.completeSuccess(eq(claim), eq(response), eq(content), eq(bundle),
                any(LocalDateTime.class))).thenReturn(true);

        worker.executeClaim(claim);

        verify(store).markRunning(eq(claim), eq(bundle), eq("HIGH"), eq(4000),
                any(LocalDateTime.class));
        verify(provider).generate(any(), any(Duration.class));
        verify(store).completeSuccess(eq(claim), eq(response), eq(content), eq(bundle),
                any(LocalDateTime.class));
    }

    @Test
    @DisplayName("Provider 失败写入 TIMEOUT 与响应元数据")
    void writesProviderFailure() {
        AiUsage usage = new AiUsage(1, 2, 3, 6);
        AiProviderException failure = new AiProviderException(
                InterpretationErrorCode.TIMEOUT, "AI 请求超时", true,
                InterpretationFinishState.ERROR, "req-timeout", usage, "deepseek-flash");
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        when(provider.generate(any(), any(Duration.class))).thenThrow(failure);
        when(store.completeFailure(eq(claim), eq(InterpretationErrorCode.TIMEOUT),
                eq("AI 请求超时"), eq(InterpretationFinishState.ERROR),
                eq("req-timeout"), eq(usage), eq(bundle), any(LocalDateTime.class)))
                .thenReturn(true);

        worker.executeClaim(claim);

        verify(store).completeFailure(eq(claim), eq(InterpretationErrorCode.TIMEOUT),
                eq("AI 请求超时"), eq(InterpretationFinishState.ERROR),
                eq("req-timeout"), eq(usage), eq(bundle), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("Validator 失败使用 Provider 响应的 finishState/requestId/usage")
    void writesValidationFailureWithResponseMetadata() {
        AiUsage usage = new AiUsage(10, 20, 5, 30);
        AiProviderResponse response = new AiProviderResponse(
                "partial", InterpretationFinishState.TRUNCATED, "max_output_tokens",
                usage, "req-truncated", "deepseek-flash");
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        when(provider.generate(any(), any(Duration.class))).thenReturn(response);
        when(validator.validate(response, snapshot)).thenThrow(
                new InterpretationValidationException(
                        InterpretationErrorCode.OUTPUT_TRUNCATED, "AI 输出被截断"));
        when(store.completeFailure(eq(claim), eq(InterpretationErrorCode.OUTPUT_TRUNCATED),
                eq("AI 输出被截断"), eq(InterpretationFinishState.TRUNCATED),
                eq("req-truncated"), eq(usage), eq(bundle), any(LocalDateTime.class)))
                .thenReturn(true);

        worker.executeClaim(claim);

        verify(store).completeFailure(eq(claim),
                eq(InterpretationErrorCode.OUTPUT_TRUNCATED), eq("AI 输出被截断"),
                eq(InterpretationFinishState.TRUNCATED), eq("req-truncated"),
                eq(usage), eq(bundle), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("快照无效写入 SNAPSHOT_INVALID,不调用 Provider")
    void writesSnapshotFailure() {
        when(snapshotLoader.load(5L)).thenThrow(new SnapshotInvalidException("抽牌记录为空"));
        when(store.completeFailure(eq(claim), eq(InterpretationErrorCode.SNAPSHOT_INVALID),
                eq("抽牌记录为空"), eq(null), eq(null), eq(null), eq(null),
                any(LocalDateTime.class))).thenReturn(true);

        worker.executeClaim(claim);

        verify(provider, never()).generate(any(), any(Duration.class));
        verify(store).completeFailure(eq(claim),
                eq(InterpretationErrorCode.SNAPSHOT_INVALID), eq("抽牌记录为空"),
                eq(null), eq(null), eq(null), eq(null), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("markRunning 发现 claim 失效后不再写结果")
    void stopsWhenClaimIsStale() {
        when(snapshotLoader.load(5L)).thenReturn(snapshot);
        when(promptBuilder.build(snapshot)).thenReturn(bundle);
        doThrow(new StaleAttemptException("stale")).when(store)
                .markRunning(eq(claim), eq(bundle), eq("HIGH"), eq(4000),
                        any(LocalDateTime.class));

        worker.executeClaim(claim);

        verify(store, never()).completeSuccess(any(), any(), any(), any(), any());
        verify(store, never()).completeFailure(any(), any(), any(), any(), any(), any(),
                any(), any());
    }

    private static InterpretationContent content() {
        return new InterpretationContent(
                1, "主题", "摘要", List.of(), List.of(), List.of(), List.of(), "安全说明");
    }
}
