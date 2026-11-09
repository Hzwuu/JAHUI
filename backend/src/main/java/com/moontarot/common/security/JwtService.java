package com.moontarot.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import javax.crypto.SecretKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * JWT 签发与校验(HS256)。
 *
 * <p>密钥策略:
 * <ul>
 *   <li>从环境变量 JWT_SECRET 读取(经 SHA-256 归一化为 32 字节 HS256 密钥,任意长度配置均可)</li>
 *   <li>生产环境(prod profile)缺少密钥 → 启动失败</li>
 *   <li>开发环境缺少密钥 → 安全随机临时密钥 + 警告(重启后已签发令牌全部失效)</li>
 * </ul>
 */
@Component
public class JwtService {

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final SecretKey key;
    private final long expireSeconds;

    public JwtService(@Value("${app.jwt.secret:}") String configuredSecret,
                      @Value("${app.jwt.expire-seconds:7200}") long expireSeconds,
                      Environment environment) {
        this.expireSeconds = expireSeconds > 0 ? expireSeconds : 7200L;
        String secret = configuredSecret;
        if (secret == null || secret.isBlank()) {
            boolean production = Arrays.asList(environment.getActiveProfiles()).contains("prod");
            if (production) {
                throw new IllegalStateException("生产环境必须配置 JWT_SECRET 环境变量,拒绝启动");
            }
            byte[] random = new byte[64];
            new SecureRandom().nextBytes(random);
            secret = Base64.getEncoder().encodeToString(random);
            log.warn("JWT_SECRET 未配置:当前使用安全随机临时密钥,服务重启后所有已签发令牌将失效。"
                    + "如需保持登录状态,请配置 JWT_SECRET 环境变量。");
        }
        this.key = hmacKeyFrom(secret);
    }

    private static SecretKey hmacKeyFrom(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            return Keys.hmacShaKeyFor(digest);
        } catch (Exception e) {
            throw new IllegalStateException("JWT 密钥初始化失败", e);
        }
    }

    /** 签发 Access Token(sub = 用户 ID)。 */
    public String generateToken(Long userId, String username) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expireSeconds * 1000);
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("username", username)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    /** 解析并验证签名与有效期;失败(签名错误/过期/格式非法)抛出 JwtException。 */
    public Claims parseToken(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public long getExpireSeconds() {
        return expireSeconds;
    }
}
