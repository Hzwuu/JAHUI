package com.moontarot.module.user.dto;

import com.moontarot.module.user.entity.User;
import java.time.LocalDateTime;

/**
 * 用户公开信息(不含密码哈希等敏感字段)。
 */
public record UserProfile(Long id, String username, String email, String nickname, String role,
                          LocalDateTime createdAt) {

    public static UserProfile from(User user) {
        return new UserProfile(user.getId(), user.getUsername(), user.getEmail(),
                user.getNickname(), user.getRole(), user.getCreatedAt());
    }
}
