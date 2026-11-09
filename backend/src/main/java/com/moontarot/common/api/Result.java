package com.moontarot.common.api;

import java.io.Serializable;

/**
 * 统一响应体。
 *
 * @param code    业务码,0 表示成功
 * @param message 提示信息
 * @param data    业务数据
 */
public record Result<T>(int code, String message, T data) implements Serializable {

    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "success", data);
    }

    public static Result<Void> ok() {
        return new Result<>(0, "success", null);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }
}
