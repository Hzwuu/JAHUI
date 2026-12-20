package com.moontarot.module.user.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;

/**
 * 注册请求。
 *
 * @param username 用户名:3-32 位字母/数字/下划线
 * @param password 密码:8-64 位
 * @param email    邮箱(可选)
 * @param nickname 昵称(可选,默认取用户名)
 * @param inviteCode 公网邀请注册码(可选;由服务端配置决定是否必填)
 */
public record RegisterRequest(
        @NotBlank(message = "用户名不能为空")
        @Pattern(regexp = "^[a-zA-Z0-9_]{3,32}$", message = "用户名需为 3-32 位字母、数字或下划线")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度需为 8-64 位")
        String password,

        @Email(message = "邮箱格式不正确")
        @Size(max = 128, message = "邮箱最长 128 个字符")
        String email,

        @Size(max = 32, message = "昵称最长 32 个字符")
        String nickname,

        @Size(max = 128, message = "邀请码最长 128 个字符")
        String inviteCode) {

    /** 保留本地测试与旧调用方的四参数构造方式。 */
    public RegisterRequest(String username, String password, String email, String nickname) {
        this(username, password, email, nickname, null);
    }

    @AssertTrue(message = "密码的 UTF-8 编码不能超过 72 字节")
    public boolean isPasswordWithinByteLimit() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
