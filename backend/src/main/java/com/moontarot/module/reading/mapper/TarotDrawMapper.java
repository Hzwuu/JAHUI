package com.moontarot.module.reading.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.moontarot.module.reading.entity.TarotDraw;
import org.apache.ibatis.annotations.Mapper;

/**
 * 抽牌记录 Mapper。
 */
@Mapper
public interface TarotDrawMapper extends BaseMapper<TarotDraw> {
}
