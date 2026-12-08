package com.moontarot.module.reading.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.moontarot.module.reading.entity.TarotInterpretation;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * AI 解读 Mapper。
 *
 * <p>claim/状态转换全部使用条件更新,保证多 Worker 并发时只有持有当前
 * attempt_token 的执行者能写入结果。
 */
@Mapper
public interface TarotInterpretationMapper extends BaseMapper<TarotInterpretation> {

    /**
     * 只返回 queue_deadline 尚未到达的任务。截止时刻本身视为过期;
     * 过期任务由 Reconciler 的 QUEUE_TIMEOUT 机制处理,Worker 不领取。
     */
    @Select("""
            SELECT id
            FROM tarot_interpretations
            WHERE status = 'PENDING'
              AND attempt_count < #{maxAttempts}
              AND attempt_token IS NULL
              AND queue_deadline IS NOT NULL
              AND queue_deadline > #{now}
            ORDER BY queued_at ASC, id ASC
            LIMIT 1
            """)
    Long selectClaimableId(@Param("now") LocalDateTime now,
                           @Param("maxAttempts") int maxAttempts);

    @Select("""
            SELECT id FROM tarot_interpretations
            WHERE session_id = #{sessionId} AND status = 'PENDING'
              AND attempt_count < #{maxAttempts} AND attempt_token IS NULL
              AND queue_deadline IS NOT NULL AND queue_deadline > #{now}
            ORDER BY queued_at, id LIMIT 1
            """)
    Long selectClaimableForSession(@Param("now") LocalDateTime now,
                                  @Param("maxAttempts") int maxAttempts,
                                  @Param("sessionId") long sessionId);

    /**
     * 原子 claim 的 UPDATE 也必须校验 queue_deadline,避免 select 与 update
     * 之间截止时间到达后仍被领取。截止时刻本身不允许 claim。
     */
    @Update("""
            UPDATE tarot_interpretations
            SET attempt_count = attempt_count + 1,
                attempt_token = #{token},
                execution_started_at = #{now},
                execution_lease_until = #{leaseUntil},
                error_code = NULL,
                error_message = NULL
            WHERE id = #{id}
              AND status = 'PENDING'
              AND attempt_count < #{maxAttempts}
              AND attempt_token IS NULL
              AND queue_deadline IS NOT NULL
              AND queue_deadline > #{now}
            """)
    int claim(@Param("id") Long id,
              @Param("token") String token,
              @Param("now") LocalDateTime now,
              @Param("leaseUntil") LocalDateTime leaseUntil,
              @Param("maxAttempts") int maxAttempts);

    @Select("""
            SELECT id FROM tarot_interpretations
            WHERE id = #{id} AND status = 'PENDING' AND attempt_token = #{token}
              AND execution_lease_until > #{now}
            FOR UPDATE
            """)
    Long lockActiveClaim(@Param("id") Long id, @Param("token") String token,
                         @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretations
            SET status = 'SUCCESS',
                content_json = #{contentJson},
                model = #{model},
                prompt_version = #{promptVersion},
                schema_version = #{schemaVersion},
                error_code = NULL,
                error_message = NULL,
                attempt_token = NULL,
                execution_lease_until = NULL,
                completed_at = #{now}
            WHERE id = #{id}
              AND status = 'PENDING'
              AND attempt_token = #{token}
              AND execution_lease_until > #{now}
            """)
    int markSuccess(@Param("id") Long id,
                    @Param("token") String token,
                    @Param("contentJson") String contentJson,
                    @Param("model") String model,
                    @Param("promptVersion") String promptVersion,
                    @Param("schemaVersion") Integer schemaVersion,
                    @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretations
            SET status = 'FAILED',
                error_code = #{errorCode},
                error_message = #{errorMessage},
                model = #{model},
                prompt_version = #{promptVersion},
                schema_version = #{schemaVersion},
                attempt_token = NULL,
                execution_lease_until = NULL,
                completed_at = #{now}
            WHERE id = #{id}
              AND status = 'PENDING'
              AND attempt_token = #{token}
              AND execution_lease_until > #{now}
            """)
    int markFailed(@Param("id") Long id,
                   @Param("token") String token,
                   @Param("errorCode") String errorCode,
                   @Param("errorMessage") String errorMessage,
                   @Param("model") String model,
                   @Param("promptVersion") String promptVersion,
                   @Param("schemaVersion") Integer schemaVersion,
                   @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretations
            SET status = 'FAILED',
                error_code = 'QUEUE_TIMEOUT',
                error_message = '排队超时,未能开始生成,请重试',
                attempt_token = NULL,
                execution_lease_until = NULL,
                completed_at = #{now}
            WHERE id = #{id}
              AND status = 'PENDING'
              AND attempt_token IS NULL
              AND queue_deadline IS NOT NULL
              AND queue_deadline <= #{now}
            """)
    int markQueueTimeout(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretations
            SET status = 'FAILED',
                error_code = 'INTERRUPTED',
                error_message = '生成过程中断或租约超时,请重试',
                attempt_token = NULL,
                execution_lease_until = NULL,
                completed_at = #{now}
            WHERE id = #{id}
              AND status = 'PENDING'
              AND attempt_token = #{token}
              AND (execution_lease_until IS NULL OR execution_lease_until <= #{now})
            """)
    int markInterrupted(@Param("id") Long id,
                        @Param("token") String token,
                        @Param("now") LocalDateTime now);

    @Select("""
            SELECT id
            FROM tarot_interpretations
            WHERE status = 'PENDING'
              AND attempt_token IS NULL
              AND queue_deadline IS NOT NULL
              AND queue_deadline <= #{now}
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<Long> selectQueueTimeoutIds(@Param("now") LocalDateTime now,
                                     @Param("limit") int limit);

    @Select("""
            SELECT id
            FROM tarot_interpretations
            WHERE status = 'PENDING'
              AND attempt_token IS NOT NULL
              AND (execution_lease_until IS NULL OR execution_lease_until <= #{now})
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<Long> selectExpiredLeaseIds(@Param("now") LocalDateTime now,
                                     @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*)
            FROM tarot_interpretations i
            JOIN tarot_sessions s ON s.id = i.session_id
            WHERE s.user_id = #{userId}
              AND i.status = 'PENDING'
            """)
    int countPendingByUser(@Param("userId") Long userId);

    @Update("""
            UPDATE tarot_interpretations
            SET status = 'PENDING',
                content_json = NULL,
                error_code = NULL,
                error_message = NULL,
                attempt_token = NULL,
                queued_at = #{now},
                queue_deadline = #{queueDeadline},
                execution_started_at = NULL,
                execution_lease_until = NULL,
                completed_at = NULL
            WHERE id = #{id}
              AND status = 'FAILED'
              AND attempt_count < #{maxAttempts}
            """)
    int retryFailed(@Param("id") Long id,
                    @Param("now") LocalDateTime now,
                    @Param("queueDeadline") LocalDateTime queueDeadline,
                    @Param("maxAttempts") int maxAttempts);
}
