package com.moontarot.module.reading.ai;

import java.util.List;

/**
 * 服务端已有的真实抽牌快照,是 Prompt 的唯一数据来源。
 * 前端不能提交牌面来决定 AI 解读内容。
 */
public record ReadingSnapshot(
        Long sessionId,
        String spreadCode,
        String spreadNameZh,
        String spreadDescription,
        String question,
        List<DrawSnapshot> draws) {

    public ReadingSnapshot {
        draws = draws == null ? List.of() : List.copyOf(draws);
    }

    /**
     * 单个位置的抽牌快照。
     */
    public record DrawSnapshot(
            int positionOrder,
            String positionName,
            String positionMeaning,
            String cardCode,
            String cardNameZh,
            String cardNameEn,
            String orientation,
            String baseMeaning) {
    }
}
