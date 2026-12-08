package com.moontarot.module.reading.ai;

import com.moontarot.common.ai.AiProviderResponse;
import com.moontarot.common.ai.AiUsage;
import com.moontarot.common.enums.InterpretationAttemptStatus;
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
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 解读任务 claim/状态转换/中断恢复的持久化边界。
 *
 * <p>所有状态转换都用条件更新校验 attempt_token;Provider HTTP 调用不在
 * 数据库事务内执行。
 */
@Service
public class InterpretationExecutionStore {

    private static final Logger log = LoggerFactory.getLogger(InterpretationExecutionStore.class);

    private final TarotInterpretationMapper interpretationMapper;
    private final TarotInterpretationAttemptMapper attemptMapper;
    private final JsonMapper jsonMapper;
    @org.springframework.beans.factory.annotation.Value("${app.ai.acceptance.session-id:-1}")
    private long acceptanceSessionId = -1;

    public InterpretationExecutionStore(TarotInterpretationMapper interpretationMapper,
                                        TarotInterpretationAttemptMapper attemptMapper,
                                        JsonMapper jsonMapper) {
        this.interpretationMapper = interpretationMapper;
        this.attemptMapper = attemptMapper;
        this.jsonMapper = jsonMapper;
    }

    public record Claim(
            Long interpretationId,
            Long attemptId,
            int attemptNo,
            String attemptToken,
            Long sessionId,
            String provider,
            String model) {
    }

    /**
     * 原子领取一个 PENDING 任务:条件更新主表 -> 重新读取 attempt_count ->
     * 插入本次 attempt。并发 claim 中只有一个能成功。
     */
    @Transactional
    public Optional<Claim> claimNext(LocalDateTime now, int maxAttempts, int leaseSeconds) {
        Long id = acceptanceSessionId < 0
                ? interpretationMapper.selectClaimableId(now, maxAttempts)
                : interpretationMapper.selectClaimableForSession(now, maxAttempts, acceptanceSessionId);
        if (id == null) {
            return Optional.empty();
        }

        String token = UUID.randomUUID().toString();
        LocalDateTime leaseUntil = now.plusSeconds(Math.max(1, leaseSeconds));
        int updated = interpretationMapper.claim(id, token, now, leaseUntil, maxAttempts);
        if (updated != 1) {
            return Optional.empty();
        }

        TarotInterpretation claimed = interpretationMapper.selectById(id);
        if (claimed == null || claimed.getAttemptCount() == null) {
            throw new IllegalStateException("claim 后无法读取解读任务");
        }

        TarotInterpretationAttempt attempt = new TarotInterpretationAttempt();
        attempt.setInterpretationId(claimed.getId());
        attempt.setAttemptNo(claimed.getAttemptCount());
        attempt.setAttemptToken(token);
        attempt.setProvider(claimed.getProvider());
        attempt.setModel(claimed.getModel());
        attempt.setStatus(InterpretationAttemptStatus.QUEUED);
        attempt.setQueuedAt(now);
        if (attemptMapper.insert(attempt) != 1) {
            throw new IllegalStateException("无法创建 attempt 记录");
        }

        return Optional.of(new Claim(
                claimed.getId(),
                attempt.getId(),
                attempt.getAttemptNo(),
                token,
                claimed.getSessionId(),
                claimed.getProvider(),
                claimed.getModel()));
    }

    @Transactional
    public void markRunning(Claim claim, PromptBundle bundle, String reasoningEffort,
                            Integer maxOutputTokens, LocalDateTime now) {
        if (interpretationMapper.lockActiveClaim(claim.interpretationId(), claim.attemptToken(), now) == null) {
            throw new StaleAttemptException("任务租约已失效");
        }
        int updated = attemptMapper.markRunning(
                claim.attemptId(),
                claim.attemptToken(),
                bundle.promptVersion(),
                bundle.schemaVersion(),
                reasoningEffort,
                maxOutputTokens,
                now);
        if (updated != 1) {
            throw new StaleAttemptException("attempt 已不再处于 QUEUED 状态");
        }
    }

    /**
     * 成功写入主表与 attempt。主表条件更新失败说明 claim 已失效:
     * 只标记本次 attempt 为 STALE,不抛异常,让事务提交该审计记录。
     */
    @Transactional
    public boolean completeSuccess(Claim claim, AiProviderResponse response,
                                   InterpretationContent content, PromptBundle bundle,
                                   LocalDateTime now) {
        String contentJson;
        try {
            contentJson = jsonMapper.writeValueAsString(content);
        } catch (RuntimeException e) {
            throw new IllegalStateException("无法序列化解读内容", e);
        }

        String model = response.model() == null || response.model().isBlank()
                ? claim.model() : response.model();
        int mainUpdated = interpretationMapper.markSuccess(
                claim.interpretationId(),
                claim.attemptToken(),
                contentJson,
                model,
                bundle.promptVersion(),
                bundle.schemaVersion(),
                now);
        if (mainUpdated != 1) {
            attemptMapper.markStale(claim.attemptId(), claim.attemptToken(), now);
            return false;
        }

        AiUsage usage = response.usage();
        int attemptUpdated = attemptMapper.markSuccess(
                claim.attemptId(),
                claim.attemptToken(),
                response.providerRequestId(),
                response.finishState() == null ? InterpretationFinishState.COMPLETED.getCode()
                        : response.finishState().getCode(),
                usage == null ? null : usage.promptTokens(),
                usage == null ? null : usage.completionTokens(),
                usage == null ? null : usage.reasoningTokens(),
                usage == null ? null : usage.totalTokens(),
                now);
        if (attemptUpdated != 1) {
            throw new IllegalStateException("attempt 成功状态写入失败");
        }
        return true;
    }

    /**
     * 失败写入主表与 attempt。主表条件更新失败只标记 STALE;
     * 主表更新成功但 attempt 更新失败则回滚整个事务。
     */
    @Transactional
    public boolean completeFailure(Claim claim, InterpretationErrorCode errorCode,
                                   String message, InterpretationFinishState finishState,
                                   String providerRequestId, AiUsage usage,
                                   PromptBundle bundle, LocalDateTime now) {
        String promptVersion = bundle == null ? null : bundle.promptVersion();
        Integer schemaVersion = bundle == null ? null : bundle.schemaVersion();
        int mainUpdated = interpretationMapper.markFailed(
                claim.interpretationId(),
                claim.attemptToken(),
                errorCode.getCode(),
                safeMessage(message, errorCode),
                claim.model(),
                promptVersion,
                schemaVersion,
                now);
        if (mainUpdated != 1) {
            attemptMapper.markStale(claim.attemptId(), claim.attemptToken(), now);
            return false;
        }

        int attemptUpdated = attemptMapper.markFailed(
                claim.attemptId(),
                claim.attemptToken(),
                errorCode.getCode(),
                providerRequestId,
                finishState == null ? null : finishState.getCode(),
                usage == null ? null : usage.promptTokens(),
                usage == null ? null : usage.completionTokens(),
                usage == null ? null : usage.reasoningTokens(),
                usage == null ? null : usage.totalTokens(),
                now);
        if (attemptUpdated != 1) {
            throw new IllegalStateException("attempt 失败状态写入失败");
        }
        return true;
    }

    /**
     * 将排队截止仍未 claim 的任务标记为 FAILED(QUEUE_TIMEOUT)。
     * 不自动重试;用户可通过 retry API 显式重试。
     */
    @Transactional
    public int recoverQueueTimeouts(LocalDateTime now, int limit) {
        List<Long> ids = interpretationMapper.selectQueueTimeoutIds(now, Math.max(1, limit));
        int recovered = 0;
        for (Long id : ids) {
            if (interpretationMapper.markQueueTimeout(id, now) == 1) {
                recovered++;
            }
        }
        return recovered;
    }

    /**
     * 租约过期的执行任务标记为 FAILED(INTERRUPTED),对应 attempt 标记 INTERRUPTED。
     * 不自动重新调用 Provider,避免在远端请求可能仍计费时重复发起。
     */
    @Transactional
    public int recoverExpiredLeases(LocalDateTime now, int limit) {
        List<Long> ids = interpretationMapper.selectExpiredLeaseIds(now, Math.max(1, limit));
        int recovered = 0;
        for (Long id : ids) {
            TarotInterpretation interpretation = interpretationMapper.selectById(id);
            if (interpretation == null || interpretation.getAttemptToken() == null) {
                continue;
            }
            String token = interpretation.getAttemptToken();
            if (interpretationMapper.markInterrupted(id, token, now) != 1) {
                continue;
            }
            int attemptUpdated = attemptMapper.markInterrupted(id, token, now);
            if (attemptUpdated != 1) {
                log.warn("租约恢复:attempt 状态已变化 interpretationId={} attemptTokenPresent=true", id);
            }
            recovered++;
        }
        return recovered;
    }

    private static String safeMessage(String message, InterpretationErrorCode errorCode) {
        String value = message == null || message.isBlank() ? errorCode.getCode() : message;
        value = value.replace('\r', ' ').replace('\n', ' ').trim();
        if (value.length() > 500) {
            value = value.substring(0, 500);
        }
        return value;
    }
}
