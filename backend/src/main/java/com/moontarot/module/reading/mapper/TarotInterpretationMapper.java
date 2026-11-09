package com.moontarot.module.reading.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.moontarot.module.reading.entity.TarotInterpretation;
import org.apache.ibatis.annotations.Mapper;

/**
 * AI 解读 Mapper。
 */
@Mapper
public interface TarotInterpretationMapper extends BaseMapper<TarotInterpretation> {
}
