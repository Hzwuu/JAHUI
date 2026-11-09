package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 塔罗牌大类。
 */
public enum Arcana {

    /** 大阿尔卡那(22 张) */
    MAJOR("MAJOR"),

    /** 小阿尔卡那(56 张) */
    MINOR("MINOR");

    @EnumValue
    private final String code;

    Arcana(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
