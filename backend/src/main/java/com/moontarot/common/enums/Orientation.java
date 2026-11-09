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

    /** 按 code 解析(大小写不敏感),未匹配返回 null。 */
    public static Orientation fromCode(String code) {
        for (Orientation v : values()) {
            if (v.code.equalsIgnoreCase(code)) {
                return v;
            }
        }
        return null;
    }
}
