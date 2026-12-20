package com.moontarot.module.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.moontarot.common.exception.BizException;
import com.moontarot.common.security.JwtService;
import com.moontarot.module.user.dto.AuthResponse;
import com.moontarot.module.user.dto.LoginRequest;
import com.moontarot.module.user.dto.RegisterRequest;
import com.moontarot.module.user.dto.UserProfile;
import com.moontarot.module.user.entity.User;
import com.moontarot.module.user.entity.UserSetting;
import com.moontarot.module.user.mapper.UserMapper;
import com.moontarot.module.user.mapper.UserSettingMapper;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 认证:注册(用户 + 默认设置同一事务)、登录(BCrypt 校验 + JWT 签发)、当前用户信息。
 */
@Service
public class AuthService {

    private final UserMapper userMapper;
    private final UserSettingMapper settingMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    @Value("${app.registration.require-invite:false}")
    private boolean requireInvite;

    @Value("${app.registration.invite-code:}")
    private String configuredInviteCode = "";

    public AuthService(UserMapper userMapper, UserSettingMapper settingMapper,
                       PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userMapper = userMapper;
        this.settingMapper = settingMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    /** 注册:创建用户与默认设置,同一事务;用户名/邮箱重复返回 409。 */
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        verifyInviteCode(req.inviteCode());
        String username = req.username().trim();
        String email = req.email() == null || req.email().isBlank()
                ? null : req.email().trim().toLowerCase(Locale.ROOT);

        if (userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username)) > 0) {
            throw new BizException(409, "用户名已被注册");
        }
        if (email != null && userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getEmail, email)) > 0) {
            throw new BizException(409, "邮箱已被注册");
        }

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setNickname(req.nickname() == null || req.nickname().isBlank()
                ? username : req.nickname().trim());
        user.setRole("USER");
        user.setStatus(1);
        user.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        try {
            userMapper.insert(user);
        } catch (DataIntegrityViolationException e) {
            // 唯一索引兜底(并发注册同名)
            throw new BizException(409, "用户名已被注册");
        }

        UserSetting setting = new UserSetting();
        setting.setUserId(user.getId());
        setting.setTheme("auto");
        setting.setLanguage("zh-CN");
        settingMapper.insert(setting);

        return buildAuthResponse(user);
    }

    private void verifyInviteCode(String provided) {
        if (!requireInvite) return;
        if (configuredInviteCode == null || configuredInviteCode.isBlank()
                || provided == null || provided.isBlank()
                || !MessageDigest.isEqual(
                configuredInviteCode.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8))) {
            throw new BizException(403, "邀请码无效或已失效");
        }
    }

    /** 登录:账号不存在与密码错误统一返回 401,不泄露账号是否存在。 */
    public AuthResponse login(LoginRequest req) {
        String username = req.username().trim();
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || user.getPasswordHash() == null
                || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new BizException(401, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(403, "账号已被禁用");
        }
        return buildAuthResponse(user);
    }

    /** 当前用户信息(用户 ID 来自认证上下文)。 */
    public UserProfile me(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(401, "账号不存在或已注销");
        }
        return UserProfile.from(user);
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user.getId(), user.getUsername());
        return new AuthResponse(token, jwtService.getExpireSeconds(), UserProfile.from(user));
    }
}
