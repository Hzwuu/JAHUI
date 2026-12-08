package com.moontarot.module.reading.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Reconciler 只负责触发队列超时/租约恢复,并汇总数量。
 */
@ExtendWith(MockitoExtension.class)
class InterpretationReconcilerTest {

    @Mock
    private InterpretationExecutionStore store;

    @Test
    @DisplayName("汇总 queue timeout 与 interrupted 数量")
    void reportsRecoveredCounts() {
        LocalDateTime now = LocalDateTime.now();
        when(store.recoverQueueTimeouts(now, 20)).thenReturn(2);
        when(store.recoverExpiredLeases(now, 20)).thenReturn(1);
        InterpretationReconciler reconciler = new InterpretationReconciler(store, true, 20);

        assertEquals(3, reconciler.reconcile(now));
    }

    @Test
    @DisplayName("store 异常时本轮返回 0,不向外抛出")
    void toleratesStoreFailure() {
        LocalDateTime now = LocalDateTime.now();
        when(store.recoverQueueTimeouts(now, 20))
                .thenThrow(new RuntimeException("db down"));
        InterpretationReconciler reconciler = new InterpretationReconciler(store, true, 20);

        assertEquals(0, reconciler.reconcile(now));
    }
}
