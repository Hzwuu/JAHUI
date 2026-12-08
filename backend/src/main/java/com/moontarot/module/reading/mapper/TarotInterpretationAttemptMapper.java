package com.moontarot.module.reading.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.moontarot.module.reading.entity.TarotInterpretationAttempt;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * AI 解读尝试记录 Mapper。
 */
@Mapper
public interface TarotInterpretationAttemptMapper extends BaseMapper<TarotInterpretationAttempt> {

    @Update("""
            UPDATE tarot_interpretation_attempts
            SET status = 'RUNNING',
                call_started_at = #{now},
                prompt_version = #{promptVersion},
                schema_version = #{schemaVersion},
                reasoning_effort = #{reasoningEffort},
                max_output_tokens = #{maxOutputTokens}
            WHERE id = #{id}
              AND attempt_token = #{token}
              AND status = 'QUEUED'
            """)
    int markRunning(@Param("id") Long id,
                    @Param("token") String token,
                    @Param("promptVersion") String promptVersion,
                    @Param("schemaVersion") Integer schemaVersion,
                    @Param("reasoningEffort") String reasoningEffort,
                    @Param("maxOutputTokens") Integer maxOutputTokens,
                    @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretation_attempts
            SET status = 'SUCCESS',
                error_code = NULL,
                provider_request_id = #{requestId},
                finish_state = #{finishState},
                prompt_tokens = #{promptTokens},
                completion_tokens = #{completionTokens},
                reasoning_tokens = #{reasoningTokens},
                total_tokens = #{totalTokens},
                completed_at = #{now}
            WHERE id = #{id}
              AND attempt_token = #{token}
              AND status IN ('QUEUED', 'RUNNING')
            """)
    int markSuccess(@Param("id") Long id,
                    @Param("token") String token,
                    @Param("requestId") String requestId,
                    @Param("finishState") String finishState,
                    @Param("promptTokens") Integer promptTokens,
                    @Param("completionTokens") Integer completionTokens,
                    @Param("reasoningTokens") Integer reasoningTokens,
                    @Param("totalTokens") Integer totalTokens,
                    @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretation_attempts
            SET status = 'FAILED',
                error_code = #{errorCode},
                provider_request_id = #{requestId},
                finish_state = #{finishState},
                prompt_tokens = #{promptTokens},
                completion_tokens = #{completionTokens},
                reasoning_tokens = #{reasoningTokens},
                total_tokens = #{totalTokens},
                completed_at = #{now}
            WHERE id = #{id}
              AND attempt_token = #{token}
              AND status IN ('QUEUED', 'RUNNING')
            """)
    int markFailed(@Param("id") Long id,
                   @Param("token") String token,
                   @Param("errorCode") String errorCode,
                   @Param("requestId") String requestId,
                   @Param("finishState") String finishState,
                   @Param("promptTokens") Integer promptTokens,
                   @Param("completionTokens") Integer completionTokens,
                   @Param("reasoningTokens") Integer reasoningTokens,
                   @Param("totalTokens") Integer totalTokens,
                   @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretation_attempts
            SET status = 'INTERRUPTED',
                error_code = 'INTERRUPTED',
                completed_at = #{now}
            WHERE interpretation_id = #{interpretationId}
              AND attempt_token = #{token}
              AND status IN ('QUEUED', 'RUNNING')
            """)
    int markInterrupted(@Param("interpretationId") Long interpretationId,
                        @Param("token") String token,
                        @Param("now") LocalDateTime now);

    @Update("""
            UPDATE tarot_interpretation_attempts
            SET status = 'FAILED',
                error_code = 'STALE_ATTEMPT',
                completed_at = #{now}
            WHERE id = #{id}
              AND attempt_token = #{token}
              AND status IN ('QUEUED', 'RUNNING')
            """)
    int markStale(@Param("id") Long id,
                  @Param("token") String token,
                  @Param("now") LocalDateTime now);
}
