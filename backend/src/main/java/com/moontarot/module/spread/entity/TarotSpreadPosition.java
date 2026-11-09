package com.moontarot.module.spread.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 牌阵位置定义。
 */
@TableName("tarot_spread_positions")
public class TarotSpreadPosition implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 牌阵 ID → tarot_spreads.id */
    private Long spreadId;

    /** 位置顺序,从 1 开始 */
    private Integer positionOrder;

    /** 位置名称(如:过去/现在/未来) */
    private String positionName;

    /** 位置解释 */
    private String positionMeaning;

    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getSpreadId() { return spreadId; }
    public void setSpreadId(Long spreadId) { this.spreadId = spreadId; }

    public Integer getPositionOrder() { return positionOrder; }
    public void setPositionOrder(Integer positionOrder) { this.positionOrder = positionOrder; }

    public String getPositionName() { return positionName; }
    public void setPositionName(String positionName) { this.positionName = positionName; }

    public String getPositionMeaning() { return positionMeaning; }
    public void setPositionMeaning(String positionMeaning) { this.positionMeaning = positionMeaning; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
