package com.moontarot.module.reading.ai;

import com.moontarot.common.ai.AiProvider;
import com.moontarot.common.ai.AiProviderException;
import com.moontarot.common.ai.AiProviderRequest;
import com.moontarot.common.ai.AiProviderResponse;
import com.moontarot.common.ai.DeepSeekProperties;
import com.moontarot.common.enums.InterpretationErrorCode;
import com.moontarot.module.reading.dto.InterpretationContent;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * 异步解读 Worker:领取任务 -> 服务端快照 -> Prompt -> Provider -> Validator -> 持久化。
 *
 * <p>Provider HTTP 调用不占用数据库事务;租约由 claim 时的条件更新保护。
 * 不自动重试 Provider 失败;租约过期由 Reconciler 标记 FAILED,用户走显式 retry API。
 */
@Component
public class InterpretationWorker {

    private static final Logger log = LoggerFactory.getLogger(InterpretationWorker.class);

    private final InterpretationExecutionStore store;
    private final ReadingSnapshotLoader snapshotLoader;
    private final InterpretationPromptBuilder promptBuilder;
    private final AiProvider provider;
    private final InterpretationValidator validator;
    private final DeepSeekProperties properties;
    private final ThreadPoolTaskExecutor executor;
    private final Semaphore permits;
    private final int maxAttempts;
    private final int leaseSeconds;
    private final boolean enabled;
    @Value("${app.ai.worker.call-limit:-1}")
    private int callLimit = -1;
    @Value("${app.ai.worker.budget-file:}")
    private String budgetFile = "";
    private final java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();

    public InterpretationWorker(InterpretationExecutionStore store,
                                ReadingSnapshotLoader snapshotLoader,
                                InterpretationPromptBuilder promptBuilder,
                                AiProvider provider,
                                InterpretationValidator validator,
                                DeepSeekProperties properties,
                                @Qualifier("interpretationWorkerExecutor")
                                ThreadPoolTaskExecutor executor,
                                @Value("${app.ai.worker.concurrency:2}") int concurrency,
                                @Value("${app.ai.worker.max-attempts:3}") int maxAttempts,
                                @Value("${app.ai.worker.execution-lease-seconds:180}")
                                int leaseSeconds,
                                @Value("${app.ai.worker.enabled:false}") boolean enabled) {
        this.store = store;
        this.snapshotLoader = snapshotLoader;
        this.promptBuilder = promptBuilder;
        this.provider = provider;
        this.validator = validator;
        this.properties = properties;
        this.executor = executor;
        this.permits = new Semaphore(Math.max(1, concurrency));
        this.maxAttempts = Math.max(1, maxAttempts);
        this.leaseSeconds = Math.max(1, leaseSeconds);
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${app.ai.worker.poll-ms:2000}")
    public void poll() {
        // Still settle already-admitted claims when budget runs out; do not leave PENDING forever.
        if (!enabled) {
            return;
        }
        while (permits.tryAcquire()) {
            Optional<InterpretationExecutionStore.Claim> claim;
            try {
                claim = store.claimNext(LocalDateTime.now(), maxAttempts, leaseSeconds);
            } catch (RuntimeException e) {
                permits.release();
                log.error("解读任务 claim 失败", e);
                return;
            }
            if (claim.isEmpty()) {
                permits.release();
                return;
            }

            InterpretationExecutionStore.Claim claimed = claim.get();
            try {
                executor.execute(() -> {
                    try {
                        executeClaim(claimed);
                    } catch (RuntimeException e) {
                        log.error("解读任务执行未处理异常 interpretationId={}",
                                claimed.interpretationId(), e);
                    } finally {
                        permits.release();
                    }
                });
            } catch (TaskRejectedException e) {
                permits.release();
                fail(claimed, InterpretationErrorCode.EXECUTOR_REJECTED,
                        "解读执行器繁忙,请稍后重试", null, null, null, null);
                log.warn("解读执行器拒绝任务 interpretationId={}", claimed.interpretationId());
                return;
            }
        }
    }

    /**
     * 执行一次 claim。供 Worker 调度与单元测试直接调用。
     */
    public void executeClaim(InterpretationExecutionStore.Claim claim) {
        PromptBundle bundle = null;
        AiProviderResponse response = null;
        long started = System.nanoTime();
        try {
            ReadingSnapshot snapshot = snapshotLoader.load(claim.sessionId());
            bundle = promptBuilder.build(snapshot);
            store.markRunning(claim, bundle, properties.getReasoningEffort().name(),
                    properties.getMaxOutputTokens(), LocalDateTime.now());

            AiProviderRequest request = new AiProviderRequest(
                    bundle.systemPrompt(), bundle.userPayload(), bundle.outputJsonSchema());
            int previous = calls.getAndUpdate(value -> callLimit < 0 || value < callLimit ? value + 1 : value);
            if ((callLimit >= 0 && previous >= callLimit) || !persistentBudget(true)) {
                fail(claim, InterpretationErrorCode.BUDGET_EXHAUSTED, PersistentCallBudget.EXHAUSTED_MESSAGE,
                        null, null, null, null);
                return;
            }
            response = provider.generate(request,
                    Duration.ofSeconds(Math.max(1, properties.getOverallTimeoutSeconds())));
            InterpretationContent content = validator.validate(response, snapshot);

            boolean completed = store.completeSuccess(claim, response, content, bundle,
                    LocalDateTime.now());
            long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
            if (!completed) {
                log.warn("解读结果已过期,未覆盖主表 interpretationId={} attemptNo={}",
                        claim.interpretationId(), claim.attemptNo());
                return;
            }
            log.info("解读成功 interpretationId={} attemptNo={} requestId={} elapsedMs={} usage={}",
                    claim.interpretationId(),
                    claim.attemptNo(),
                    response.providerRequestId(),
                    elapsedMs,
                    response.usage());
        } catch (StaleAttemptException e) {
            log.warn("解读 claim 已失效 interpretationId={} attemptNo={}",
                    claim.interpretationId(), claim.attemptNo());
        } catch (SnapshotInvalidException e) {
            fail(claim, InterpretationErrorCode.SNAPSHOT_INVALID,
                    e.getMessage(), null, null, null, bundle);
        } catch (IllegalArgumentException e) {
            // PromptBuilder 对快照的业务校验失败
            fail(claim, InterpretationErrorCode.SNAPSHOT_INVALID,
                    "抽牌快照不完整", null, null, null, bundle);
        } catch (AiProviderException e) {
            fail(claim, e.getErrorCode(), e.getMessage(), e.getFinishState(),
                    e.getProviderRequestId(), e.getUsage(), bundle);
        } catch (InterpretationValidationException e) {
            log.warn("解读输出校验失败 interpretationId={} attemptNo={} reason={} diagnostics={}",
                    claim.interpretationId(), claim.attemptNo(),
                    e.getDiagnosticReason(), e.getDiagnosticSummary());
            fail(claim, e.getErrorCode(), e.getMessage(),
                    response == null ? null : response.finishState(),
                    response == null ? null : response.providerRequestId(),
                    response == null ? null : response.usage(),
                    bundle);
        } catch (RuntimeException e) {
            log.error("解读执行异常 interpretationId={} attemptNo={}",
                    claim.interpretationId(), claim.attemptNo(), e);
            fail(claim, InterpretationErrorCode.PROVIDER_ERROR,
                    "AI 解读执行失败", null, null, null, bundle);
        }
    }

    private void fail(InterpretationExecutionStore.Claim claim,
                      InterpretationErrorCode errorCode,
                      String message,
                      com.moontarot.common.enums.InterpretationFinishState finishState,
                      String providerRequestId,
                      com.moontarot.common.ai.AiUsage usage,
                      PromptBundle bundle) {
        try {
            boolean failed = store.completeFailure(claim, errorCode, message, finishState,
                    providerRequestId, usage, bundle, LocalDateTime.now());
            if (!failed) {
                log.warn("解读失败状态已过期 interpretationId={} attemptNo={}",
                        claim.interpretationId(), claim.attemptNo());
            }
        } catch (RuntimeException e) {
            log.error("写入解读失败状态异常 interpretationId={} attemptNo={}",
                    claim.interpretationId(), claim.attemptNo(), e);
        }
    }

    private boolean persistentBudget(boolean reserve) {
        if (budgetFile.isBlank()) return true;
        try {
            return PersistentCallBudget.available(java.nio.file.Path.of(budgetFile), callLimit, reserve);
        } catch (java.io.IOException | RuntimeException e) {
            log.error("模型预算文件不可用，暂停调用");
            throw new AiProviderException(InterpretationErrorCode.PROVIDER_ERROR,
                    PersistentCallBudget.UNAVAILABLE_MESSAGE, false);
        }
    }
}
