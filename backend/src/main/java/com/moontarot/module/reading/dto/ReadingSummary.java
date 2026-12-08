package com.moontarot.module.reading.dto;

import com.moontarot.common.enums.InterpretationApiStatus;
import java.time.LocalDateTime;

/**
 * 历史列表项。
 *
 * @param sessionId    会话 ID
 * @param spreadCode   牌阵标识
 * @param spreadNameZh 牌阵中文名
 * @param question     占卜提问(可为 null)
 * @param drawCount    抽牌数量
 * @param createdAt    创建时间
 */
public record ReadingSummary(Long sessionId, String spreadCode, String spreadNameZh,
                             String question, int drawCount, LocalDateTime createdAt,
                             InterpretationApiStatus interpretationStatus) {
}
