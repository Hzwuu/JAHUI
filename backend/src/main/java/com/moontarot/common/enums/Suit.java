package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 小阿尔卡那花色(大阿尔卡那无花色,对应列为 NULL)。
 */
public enum Suit {

    /** 权杖(火) */
    WANDS("WANDS"),

    /** 圣杯(水) */
    CUPS("CUPS"),

    /** 宝剑(风) */
    SWORDS("SWORDS"),

    /** 星币(土) */
    PENTACLES("PENTACLES");

    @EnumValue
    private final String code;

    Suit(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    /** 按 code 解析(大小写不敏感),未匹配返回 null。 */
    public static Suit fromCode(String code) {
        for (Suit v : values()) {
            if (v.code.equalsIgnoreCase(code)) {
                return v;
            }
        }
        return null;
    }
}
