package com.moontarot.common.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;

/**
 * JwtService 单元测试:签发/解析/过期/篡改/密钥策略。
 */
class JwtServiceTest {

    private static Environment devEnv() {
        Environment env = mock(Environment.class);
        when(env.getActiveProfiles()).thenReturn(new String[0]);
        return env;
    }

    private static Environment prodEnv() {
        Environment env = mock(Environment.class);
        when(env.getActiveProfiles()).thenReturn(new String[]{"prod"});
        return env;
    }

    @Test
    @DisplayName("生成后可解析,subject 为用户 ID,含用户名")
    void generateAndParse() {
        JwtService service = new JwtService("unit-test-secret-0123456789", 7200, devEnv());
        String token = service.generateToken(42L, "alice");

        Claims claims = service.parseToken(token);
        assertEquals("42", claims.getSubject());
        assertEquals("alice", claims.get("username", String.class));
        assertNotNull(claims.getExpiration());
        assertTrue(claims.getExpiration().getTime() > System.currentTimeMillis());
    }

    @Test
    @DisplayName("过期令牌解析抛出 ExpiredJwtException")
    void expiredTokenRejected() throws InterruptedException {
        JwtService service = new JwtService("unit-test-secret-0123456789", 1, devEnv());
        String token = service.generateToken(1L, "alice");
        Thread.sleep(1100);

        assertThrows(ExpiredJwtException.class, () -> service.parseToken(token));
    }

    @Test
    @DisplayName("篡改后的令牌解析失败")
    void tamperedTokenRejected() {
        JwtService service = new JwtService("unit-test-secret-0123456789", 7200, devEnv());
        String token = service.generateToken(1L, "alice");
        String tampered = token.substring(0, token.length() - 3) + "xyz";

        assertThrows(JwtException.class, () -> service.parseToken(tampered));
    }

    @Test
    @DisplayName("不同密钥签发的令牌无法通过校验")
    void wrongKeyRejected() {
        JwtService serviceA = new JwtService("secret-aaaa", 7200, devEnv());
        JwtService serviceB = new JwtService("secret-bbbb", 7200, devEnv());
        String token = serviceA.generateToken(1L, "alice");

        assertThrows(JwtException.class, () -> serviceB.parseToken(token));
    }

    @Test
    @DisplayName("生产环境缺少 JWT_SECRET 时启动失败")
    void productionRequiresSecret() {
        assertThrows(IllegalStateException.class,
                () -> new JwtService("", 7200, prodEnv()));
        assertThrows(IllegalStateException.class,
                () -> new JwtService("   ", 7200, prodEnv()));
    }

    @Test
    @DisplayName("开发环境缺少密钥时使用临时密钥,签发解析仍可用")
    void devFallbackSecretWorks() {
        JwtService service = new JwtService("", 7200, devEnv());
        String token = service.generateToken(7L, "bob");
        assertEquals("7", service.parseToken(token).getSubject());
    }
}
