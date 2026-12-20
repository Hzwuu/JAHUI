package com.moontarot.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 轻量进程内 API 限流：为公网部署提供最小保护，不依赖外部中间件。
 * 正式环境的 Caddy 只把请求转给内部后端，因此 X-Forwarded-For 可用于区分客户端。
 * 多副本部署时应迁移到网关或共享限流存储，本过滤器不声称替代 WAF。
 */
@Component
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    @Value("${app.security.rate-limit.auth-per-minute:20}")
    private int authPerMinute;

    @Value("${app.security.rate-limit.api-per-minute:120}")
    private int apiPerMinute;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/")) {
            filterChain.doFilter(request, response);
            return;
        }

        boolean authEndpoint = "/api/auth/login".equals(path) || "/api/auth/register".equals(path);
        int limit = authEndpoint ? authPerMinute : apiPerMinute;
        if (limit <= 0 || allow(clientKey(request, authEndpoint), limit)) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(429);
        response.setHeader("Retry-After", "60");
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":429,\"message\":\"请求过于频繁，请稍后再试\",\"data\":null}");
    }

    private boolean allow(String key, int limit) {
        long minute = System.currentTimeMillis() / 60_000L;
        Window window = windows.compute(key, (ignored, old) -> {
            if (old == null || old.minute != minute) return new Window(minute);
            return old;
        });
        long count = window.count.incrementAndGet();
        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(entry -> entry.getValue().minute < minute - 1);
        }
        return count <= limit;
    }

    private static String clientKey(HttpServletRequest request, boolean authEndpoint) {
        // ForwardedHeaderFilter resolves the address in prod. Never re-read a
        // client-supplied forwarding header here; direct local requests use the socket IP.
        String ip = request.getRemoteAddr();
        return (authEndpoint ? "auth:" : "api:") + ip;
    }

    private static final class Window {
        private final long minute;
        private final AtomicLong count = new AtomicLong();

        private Window(long minute) {
            this.minute = minute;
        }
    }
}
