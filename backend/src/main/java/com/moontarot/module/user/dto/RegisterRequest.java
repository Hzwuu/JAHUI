package com.moontarot.module.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 注册请求。
 *
 * @param username 用户名:3-32 位字母/数字/下划线
 * @param password 密码:8-64 位
 * @param email    邮箱(可选)
 * @param nickname 昵称(可选,默认取用户名)
 */
public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "^[a-zA-Z0-9_]{3,32}$", message = "用户名需为 3-32 位字母、数字或下划线")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度需为 8-64 位")
        String password,

        @Email(message = "邮箱格式不正确")
        String email,

        @Size(max = 32, message = "昵称最长 32 个字符")
        String nickname) {
}
