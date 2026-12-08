package com.moontarot.module.reading.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ManualDrawMapper {
    record Draft(String id, Long userId, String spreadCode, String question, boolean allowReversed,
                 String deck, int drawCount, LocalDateTime expiresAt, Long sessionId, String selectedSlots) {}

    @Insert("""
            INSERT INTO tarot_manual_draws
                (id, user_id, spread_code, question, allow_reversed, deck, draw_count, expires_at)
            VALUES (#{id}, #{userId}, #{spreadCode}, #{question}, #{allowReversed}, #{deck}, #{drawCount}, #{expiresAt})
            """)
    int insert(Draft draft);

    @Select("""
            SELECT id, user_id AS userId, spread_code AS spreadCode, question, allow_reversed AS allowReversed,
                   deck, draw_count AS drawCount, expires_at AS expiresAt, session_id AS sessionId,
                   selected_slots AS selectedSlots
            FROM tarot_manual_draws WHERE id = #{id} AND user_id = #{userId} FOR UPDATE
            """)
    Draft lockOwned(@Param("id") String id, @Param("userId") Long userId);

    @Update("""
            UPDATE tarot_manual_draws SET session_id = #{sessionId}, selected_slots = #{slots}, deck = ''
            WHERE id = #{id}
            """)
    int complete(@Param("id") String id, @Param("sessionId") Long sessionId, @Param("slots") String slots);

    @Delete("DELETE FROM tarot_manual_draws WHERE user_id = #{userId} AND expires_at <= #{now}")
    int deleteExpired(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
