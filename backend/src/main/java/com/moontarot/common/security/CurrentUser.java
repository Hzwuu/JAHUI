package com.moontarot.common.security;

import com.moontarot.common.exception.BizException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户工具:身份由 {@link JwtAuthFilter} 校验后注入,这里只读取,不接受任何前端传入的归属参数。
 */
public final class CurrentUser {

    private CurrentUser() {
    }

    /** 当前认证用户 ID;未登录抛 401 业务异常。 */
    public static Long userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof Long id) {
            return id;
        }
        throw new BizException(401, "未登录或登录已过期");
    }
}
