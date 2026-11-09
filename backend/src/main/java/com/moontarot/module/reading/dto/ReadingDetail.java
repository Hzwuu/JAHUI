package com.moontarot.module.reading.dto;

import com.moontarot.module.card.dto.CardSummary;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 占卜详情:牌阵、提问与逐张抽牌结果,可完整还原历史牌面。
 *
 * @param sessionId    会话 ID
 * @param spreadCode   牌阵标识
 * @param spreadNameZh 牌阵中文名
 * @param question     占卜提问(可为 null)
 * @param createdAt    创建时间
 * @param draws        抽牌结果,按位置顺序排列
 */
public record ReadingDetail(Long sessionId, String spreadCode, String spreadNameZh,
                            String question, LocalDateTime createdAt, List<DrawDetail> draws) {

    /**
     * 单个位置的抽牌结果。
     *
     * @param positionOrder 位置顺序(1 起)
     * @param positionName  位置名称(如:过去/现在/未来)
     * @param card          卡牌信息
     * @param orientation   实际方位:UPRIGHT / REVERSED
     * @param meaning       该方位的基础牌义(数据缺失时为 null)
     */
    public record DrawDetail(int positionOrder, String positionName, CardSummary card,
                             String orientation, String meaning) {
    }
}
