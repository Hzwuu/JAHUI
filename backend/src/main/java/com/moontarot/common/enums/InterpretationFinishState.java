package com.moontarot.common.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * Provider 结束状态的统一分类。
 */
public enum InterpretationFinishState {

    /** 正常完成 */
    COMPLETED("COMPLETED"),

    /** 因 max tokens 截断 */
    TRUNCATED("TRUNCATED"),

    /** 内容被过滤 */
    FILTERED("FILTERED"),

    /** 模型拒绝 */
    REFUSED("REFUSED"),

    /** 其他错误结束 */
    ERROR("ERROR");

    @EnumValue
    private final String code;

    InterpretationFinishState(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
