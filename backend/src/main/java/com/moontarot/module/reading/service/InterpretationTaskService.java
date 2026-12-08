package com.moontarot.module.reading.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.moontarot.common.ai.DeepSeekProperties;
import com.moontarot.common.enums.InterpretationApiStatus;
import com.moontarot.common.enums.InterpretationStatus;
import com.moontarot.common.enums.SessionStatus;
import com.moontarot.common.exception.BizException;
import com.moontarot.module.reading.ai.ReadingSnapshotLoader;
import com.moontarot.module.reading.ai.PersistentCallBudget;
import com.moontarot.module.reading.ai.SnapshotInvalidException;
import com.moontarot.module.reading.dto.InterpretationContent;
import com.moontarot.module.reading.dto.InterpretationView;
import com.moontarot.module.reading.entity.TarotInterpretation;
import com.moontarot.module.reading.entity.TarotSession;
import com.moontarot.module.reading.mapper.TarotInterpretationMapper;
import com.moontarot.module.reading.mapper.TarotSessionMapper;
import com.moontarot.module.user.mapper.UserMapper;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 解读任务 API 的业务编排:创建、状态/结果查询、失败重试。
 *
 * <p>权限:会话必须属于当前 JWT 用户;客户端不能提交牌面、userId 或 attempt 信息。
 * 约束:单会话最多 3 次 claim;单用户最多 1 个 PENDING;SUCCESS 不覆盖。
 */
@Service
public class InterpretationTaskService {

    private static final Logger log = LoggerFactory.getLogger(InterpretationTaskService.class);
    private static final String PROVIDER = "deepseek";

    private final TarotSessionMapper sessionMapper;
    private final TarotInterpretationMapper interpretationMapper;
    private final UserMapper userMapper;
    private final ReadingSnapshotLoader snapshotLoader;
    private final DeepSeekProperties deepSeekProperties;
    private final JsonMapper jsonMapper;
    private final int maxAttempts;
    private final int queueTimeoutSeconds;
    private final long pollAfterMs;
    @Value("${app.ai.acceptance.session-id:-1}")
    private long acceptanceSessionId = -1;
    @Value("${app.ai.worker.budget-file:}")
    private String budgetFile = "";
    @Value("${app.ai.worker.call-limit:-1}")
    private int callLimit = -1;

    public InterpretationTaskService(TarotSessionMapper sessionMapper,
                                     TarotInterpretationMapper interpretationMapper,
                                     UserMapper userMapper,
                                     ReadingSnapshotLoader snapshotLoader,
                                     DeepSeekProperties deepSeekProperties,
                                     JsonMapper jsonMapper,
                                     @Value("${app.ai.worker.max-attempts:3}") int maxAttempts,
                                     @Value("${app.ai.worker.queue-timeout-seconds:120}")
                                     int queueTimeoutSeconds,
                                     @Value("${app.ai.poll-after-ms:2000}") long pollAfterMs) {
        this.sessionMapper = sessionMapper;
        this.interpretationMapper = interpretationMapper;
        this.userMapper = userMapper;
        this.snapshotLoader = snapshotLoader;
        this.deepSeekProperties = deepSeekProperties;
        this.jsonMapper = jsonMapper;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.queueTimeoutSeconds = Math.max(1, queueTimeoutSeconds);
        this.pollAfterMs = Math.max(500L, pollAfterMs);
    }

    /**
     * 创建解读任务。若任务已存在则原样返回,不覆盖任何历史解读。
     */
    @Transactional
    public InterpretationView create(Long userId, Long sessionId) {
        requireAcceptanceSession(sessionId);
        // 必须在任何普通一致性读之前取得用户行锁。MySQL 默认 REPEATABLE READ,
        // 事务的读视图由首次普通 SELECT 建立;先读后锁会让 countPendingByUser
        // 继续使用旧快照,导致同一用户可同时创建两个 PENDING。
        lockUser(userId);
        TarotSession session = requireOwnedSession(userId, sessionId);
        TarotInterpretation existing = findBySession(sessionId);
        if (existing != null) {
            return toView(existing);
        }
        if (session.getStatus() != SessionStatus.COMPLETED) {
            throw new BizException(409, "占卜尚未完成,暂时无法生成解读");
        }
        validateSnapshot(sessionId);
        ensureAiConfigured();
        ensureBudgetAvailable();

        ensureNoPending(userId);

        LocalDateTime now = LocalDateTime.now();
        TarotInterpretation interpretation = new TarotInterpretation();
        interpretation.setSessionId(sessionId);
        interpretation.setProvider(PROVIDER);
        interpretation.setModel(deepSeekProperties.getModel());
        interpretation.setStatus(InterpretationStatus.PENDING);
        interpretation.setAttemptCount(0);
        interpretation.setQueuedAt(now);
        interpretation.setQueueDeadline(now.plusSeconds(queueTimeoutSeconds));
        try {
            if (interpretationMapper.insert(interpretation) != 1) {
                throw new BizException(500, "创建解读任务失败");
            }
        } catch (DuplicateKeyException e) {
            TarotInterpretation raced = findBySession(sessionId);
            if (raced != null) {
                return toView(raced);
            }
            throw e;
        }
        log.info("创建解读任务 sessionId={} interpretationId={}",
                sessionId, interpretation.getId());
        return toView(interpretation);
    }

    /**
     * 查询当前任务状态与结果;NONE 表示尚未创建,不是资源不存在。
     */
    public InterpretationView status(Long userId, Long sessionId) {
        requireOwnedSession(userId, sessionId);
        TarotInterpretation interpretation = findBySession(sessionId);
        return interpretation == null ? noneView(sessionId) : toView(interpretation);
    }

    /**
     * 显式重试失败任务。只有 FAILED 且未达到 3 次 claim 才能重试;
     * SUCCESS/PENDING 不允许重试,避免覆盖历史解读或重复占用 PENDING 名额。
     */
    @Transactional
    public InterpretationView retry(Long userId, Long sessionId) {
        requireAcceptanceSession(sessionId);
        // 与 create 相同:用户行锁必须是本事务的第一条数据库访问,
        // 保证后续普通 SELECT 建立的是锁定之后的新快照。
        lockUser(userId);
        requireOwnedSession(userId, sessionId);
        TarotInterpretation interpretation = findBySession(sessionId);
        if (interpretation == null) {
            throw new BizException(404, "解读任务不存在");
        }
        ensureRetryable(interpretation);

        ensureNoPending(userId);
        ensureAiConfigured();
        ensureBudgetAvailable();

        LocalDateTime now = LocalDateTime.now();
        int updated = interpretationMapper.retryFailed(
                interpretation.getId(), now, now.plusSeconds(queueTimeoutSeconds), maxAttempts);
        if (updated != 1) {
            TarotInterpretation reloaded = findBySession(sessionId);
            if (reloaded != null && reloaded.getStatus() == InterpretationStatus.PENDING) {
                return toView(reloaded);
            }
            throw new BizException(409, "任务状态已变化,请刷新后重试");
        }
        log.info("重试解读任务 sessionId={} interpretationId={}",
                sessionId, interpretation.getId());
        TarotInterpretation reloaded = findBySession(sessionId);
        if (reloaded == null) {
            throw new BizException(404, "解读任务不存在");
        }
        return toView(reloaded);
    }

    private void ensureRetryable(TarotInterpretation interpretation) {
        if (interpretation.getStatus() == InterpretationStatus.SUCCESS) {
            throw new BizException(409, "解读已成功,不覆盖已有结果");
        }
        if (interpretation.getStatus() == InterpretationStatus.PENDING) {
            throw new BizException(409, "解读正在生成中,请稍后再试");
        }
        int attempts = interpretation.getAttemptCount() == null
                ? 0 : interpretation.getAttemptCount();
        if (attempts >= maxAttempts) {
            throw new BizException(409, "已达到最大尝试次数,无法继续重试");
        }
    }

    private void requireAcceptanceSession(Long sessionId) {
        if (acceptanceSessionId >= 0 && !Long.valueOf(acceptanceSessionId).equals(sessionId)) {
            throw new BizException(503, "本次真实验收需先确认占卜记录，请提供历史详情地址");
        }
    }

    private TarotSession requireOwnedSession(Long userId, Long sessionId) {
        TarotSession session = sessionMapper.selectById(sessionId);
        if (session == null || userId == null || !userId.equals(session.getUserId())) {
            throw new BizException(404, "占卜记录不存在");
        }
        return session;
    }

    private TarotInterpretation findBySession(Long sessionId) {
        return interpretationMapper.selectOne(
                new LambdaQueryWrapper<TarotInterpretation>()
                        .eq(TarotInterpretation::getSessionId, sessionId));
    }

    private void lockUser(Long userId) {
        if (userMapper.lockById(userId) == null) {
            throw new BizException(401, "登录用户不存在");
        }
    }

    private void ensureNoPending(Long userId) {
        if (interpretationMapper.countPendingByUser(userId) > 0) {
            throw new BizException(409, "已有正在生成的解读,请稍后再试");
        }
    }

    private void ensureAiConfigured() {
        if (isBlank(deepSeekProperties.getApiKey())) {
            throw new BizException(503, "AI 解读服务未配置");
        }
        if (isBlank(deepSeekProperties.getModel())) {
            throw new BizException(503, "AI 解读模型未配置");
        }
    }

    // Admission is read-only; the Worker atomically reserves just before the real call.
    // Concurrent admissions may race, so Worker must also finish quota-blocked claims.
    private void ensureBudgetAvailable() {
        if (callLimit == 0) throw new BizException(429, PersistentCallBudget.EXHAUSTED_MESSAGE);
        if (budgetFile.isBlank()) return;
        try {
            if (!PersistentCallBudget.available(java.nio.file.Path.of(budgetFile), callLimit, false)) {
                throw new BizException(429, PersistentCallBudget.EXHAUSTED_MESSAGE);
            }
        } catch (java.io.IOException | IllegalArgumentException e) {
            throw new BizException(503, PersistentCallBudget.UNAVAILABLE_MESSAGE);
        }
    }

    private void validateSnapshot(Long sessionId) {
        try {
            snapshotLoader.load(sessionId);
        } catch (SnapshotInvalidException e) {
            throw new BizException(409, "抽牌数据不完整,暂时无法生成解读");
        }
    }

    private InterpretationView toView(TarotInterpretation interpretation) {
        InterpretationApiStatus apiStatus = InterpretationApiStatus.from(interpretation.getStatus(),
                interpretation.getExecutionLeaseUntil() != null);
        int attempts = interpretation.getAttemptCount() == null
                ? 0 : interpretation.getAttemptCount();
        boolean retryable = apiStatus == InterpretationApiStatus.FAILED
                && attempts < maxAttempts;
        InterpretationContent content = null;
        if (apiStatus == InterpretationApiStatus.SUCCESS) {
            content = parseContent(interpretation);
        }
        return new InterpretationView(
                interpretation.getSessionId(),
                apiStatus,
                content,
                interpretation.getErrorCode(),
                interpretation.getErrorMessage(),
                retryable,
                attempts,
                maxAttempts,
                apiStatus.isActive() ? pollAfterMs : null,
                interpretation.getProvider(),
                interpretation.getModel(),
                interpretation.getQueuedAt(),
                interpretation.getExecutionStartedAt(),
                interpretation.getCompletedAt());
    }

    private InterpretationContent parseContent(TarotInterpretation interpretation) {
        String contentJson = interpretation.getContentJson();
        if (isBlank(contentJson)) {
            throw new BizException(500, "解读内容不可用");
        }
        try {
            return jsonMapper.readValue(contentJson, InterpretationContent.class);
        } catch (RuntimeException e) {
            log.error("解读 content_json 无法解析 interpretationId={}",
                    interpretation.getId());
            throw new BizException(500, "解读内容不可用");
        }
    }

    private InterpretationView noneView(Long sessionId) {
        return new InterpretationView(
                sessionId,
                InterpretationApiStatus.NONE,
                null,
                null,
                null,
                false,
                0,
                maxAttempts,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
