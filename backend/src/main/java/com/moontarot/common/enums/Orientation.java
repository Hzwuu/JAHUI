package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 塔罗牌方位:正位 / 逆位。
 * 用于牌义查询与抽牌记录。
 */
public enum Orientation {

    /** 正位 */
    UPRIGHT("UPRIGHT"),

    /** 逆位 */
    REVERSED("REVERSED");

    @EnumValue
    private final String code;

    Orientation(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
