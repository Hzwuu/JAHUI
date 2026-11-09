package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * AI 解读生成状态。
 */
public enum InterpretationStatus {

    /** 生成中 */
    PENDING("PENDING"),

    /** 生成成功 */
    SUCCESS("SUCCESS"),

    /** 生成失败 */
    FAILED("FAILED");

    @EnumValue
    private final String code;

    InterpretationStatus(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
