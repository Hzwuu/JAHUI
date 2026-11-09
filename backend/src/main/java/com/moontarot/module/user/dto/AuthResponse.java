package com.moontarot.module.user.dto;

/**
 * 登录/注册成功响应。
 *
 * @param token     JWT Access Token(Authorization: Bearer &lt;token&gt;)
 * @param expiresIn 有效期(秒)
 * @param user      用户信息
 */
public record AuthResponse(String token, long expiresIn, UserProfile user) {
}
