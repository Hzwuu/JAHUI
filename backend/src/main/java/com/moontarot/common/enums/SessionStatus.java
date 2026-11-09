package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 占卜会话状态。
 */
public enum SessionStatus {

    /** 草稿(尚未抽牌或未完成) */
    DRAFT("DRAFT"),

    /** 已完成 */
    COMPLETED("COMPLETED");

    @EnumValue
    private final String code;

    SessionStatus(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
