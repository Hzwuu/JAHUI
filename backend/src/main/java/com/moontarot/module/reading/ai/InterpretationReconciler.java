package com.moontarot.module.reading.ai;

import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 解读任务对账器:
 * - 排队超时 -> FAILED(QUEUE_TIMEOUT)
 * - 执行租约过期/Worker 中断 -> FAILED(INTERRUPTED)
 *
 * <p>不自动重新调用 Provider,避免远端请求可能仍在计费时重复产生费用;
 * 用户可通过显式 retry API 重试。
 */
@Component
public class InterpretationReconciler {

    private static final Logger log = LoggerFactory.getLogger(InterpretationReconciler.class);

    private final InterpretationExecutionStore store;
    private final boolean enabled;
    private final int batchSize;

    public InterpretationReconciler(InterpretationExecutionStore store,
                                    @Value("${app.ai.reconciler.enabled:false}") boolean enabled,
                                    @Value("${app.ai.reconciler.batch-size:20}") int batchSize) {
        this.store = store;
        this.enabled = enabled;
        this.batchSize = Math.max(1, batchSize);
    }

    @Scheduled(fixedDelayString = "${app.ai.reconciler.poll-ms:30000}")
    public void poll() {
        if (!enabled) {
            return;
        }
        reconcile(LocalDateTime.now());
    }

    /**
     * 执行一轮对账,返回本轮状态变更数量。供调度与单元测试调用。
     */
    public int reconcile(LocalDateTime now) {
        try {
            int queueTimeouts = store.recoverQueueTimeouts(now, batchSize);
            int interrupted = store.recoverExpiredLeases(now, batchSize);
            int total = queueTimeouts + interrupted;
            if (total > 0) {
                log.info("解读对账完成 queueTimeout={} interrupted={}", queueTimeouts, interrupted);
            }
            return total;
        } catch (RuntimeException e) {
            log.error("解读对账失败", e);
            return 0;
        }
    }
}
