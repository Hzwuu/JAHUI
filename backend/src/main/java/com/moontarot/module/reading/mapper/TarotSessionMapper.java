package com.moontarot.module.reading.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.moontarot.module.reading.entity.TarotSession;
import org.apache.ibatis.annotations.Mapper;

/**
 * 占卜会话 Mapper。
 */
@Mapper
public interface TarotSessionMapper extends BaseMapper<TarotSession> {
}
