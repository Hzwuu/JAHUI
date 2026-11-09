package com.moontarot.module.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.moontarot.common.exception.BizException;
import com.moontarot.common.security.JwtService;
import com.moontarot.module.user.dto.AuthResponse;
import com.moontarot.module.user.dto.LoginRequest;
import com.moontarot.module.user.dto.RegisterRequest;
import com.moontarot.module.user.entity.User;
import com.moontarot.module.user.entity.UserSetting;
import com.moontarot.module.user.mapper.UserMapper;
import com.moontarot.module.user.mapper.UserSettingMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * AuthService 单元测试:注册事务、重复注册 409、登录统一 401、禁用 403。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserMapper userMapper;
    @Mock
    private UserSettingMapper settingMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    @Test
    @DisplayName("注册:创建用户与默认设置(同一事务路径),签发令牌")
    void registerCreatesUserAndSettings() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        doAnswer(inv -> {
            ((User) inv.getArgument(0)).setId(1L);
            return 1;
        }).when(userMapper).insert(any(User.class));
        when(jwtService.generateToken(1L, "alice")).thenReturn("token-1");
        when(jwtService.getExpireSeconds()).thenReturn(7200L);

        AuthResponse response = authService.register(
                new RegisterRequest("alice", "password123", null, null));

        assertEquals("token-1", response.token());
        assertEquals(7200L, response.expiresIn());
        assertEquals(1L, response.user().id());
        assertEquals("alice", response.user().nickname(), "昵称默认取用户名");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insert(userCaptor.capture());
        assertEquals("hashed", userCaptor.getValue().getPasswordHash(), "密码必须 BCrypt 哈希后落库");
        assertEquals(1, userCaptor.getValue().getStatus());

        ArgumentCaptor<UserSetting> settingCaptor = ArgumentCaptor.forClass(UserSetting.class);
        verify(settingMapper).insert(settingCaptor.capture());
        assertEquals(1L, settingCaptor.getValue().getUserId());
        assertEquals("auto", settingCaptor.getValue().getTheme());
    }

    @Test
    @DisplayName("注册:用户名重复返回 409")
    void registerRejectsDuplicateUsername() {
        when(userMapper.selectCount(any())).thenReturn(1L);
        BizException e = assertThrows(BizException.class,
                () -> authService.register(new RegisterRequest("alice", "password123", null, null)));
        assertEquals(409, e.getCode());
    }

    @Test
    @DisplayName("注册:邮箱重复返回 409")
    void registerRejectsDuplicateEmail() {
        when(userMapper.selectCount(any())).thenReturn(0L).thenReturn(1L);
        BizException e = assertThrows(BizException.class, () -> authService.register(
                new RegisterRequest("alice", "password123", "taken@example.com", null)));
        assertEquals(409, e.getCode());
    }

    @Test
    @DisplayName("登录:账号不存在与密码错误统一返回 401,不泄露账号是否存在")
    void loginUnified401() {
        when(userMapper.selectOne(any())).thenReturn(null);
        BizException notFound = assertThrows(BizException.class,
                () -> authService.login(new LoginRequest("ghost", "whatever123")));
        assertEquals(401, notFound.getCode());

        User user = userWithPassword("alice", "hashed");
        when(userMapper.selectOne(any())).thenReturn(user);
        when(passwordEncoder.matches("wrongpass", "hashed")).thenReturn(false);
        BizException wrongPassword = assertThrows(BizException.class,
                () -> authService.login(new LoginRequest("alice", "wrongpass")));
        assertEquals(401, wrongPassword.getCode());
        assertEquals("用户名或密码错误", wrongPassword.getMessage());
    }

    @Test
    @DisplayName("登录:成功签发令牌")
    void loginSuccess() {
        User user = userWithPassword("alice", "hashed");
        when(userMapper.selectOne(any())).thenReturn(user);
        when(passwordEncoder.matches("rightpass", "hashed")).thenReturn(true);
        when(jwtService.generateToken(9L, "alice")).thenReturn("token-9");
        when(jwtService.getExpireSeconds()).thenReturn(7200L);

        AuthResponse response = authService.login(new LoginRequest("alice", "rightpass"));
        assertEquals("token-9", response.token());
        assertEquals("alice", response.user().username());
    }

    @Test
    @DisplayName("登录:禁用账号返回 403")
    void loginRejectsDisabledUser() {
        User user = userWithPassword("alice", "hashed");
        user.setStatus(0);
        when(userMapper.selectOne(any())).thenReturn(user);
        when(passwordEncoder.matches("rightpass", "hashed")).thenReturn(true);

        BizException e = assertThrows(BizException.class,
                () -> authService.login(new LoginRequest("alice", "rightpass")));
        assertEquals(403, e.getCode());
    }

    @Test
    @DisplayName("me:用户不存在返回 401")
    void meMissingUser() {
        when(userMapper.selectById(1L)).thenReturn(null);
        BizException e = assertThrows(BizException.class, () -> authService.me(1L));
        assertEquals(401, e.getCode());
    }

    private static User userWithPassword(String username, String hash) {
        User user = new User();
        user.setId(9L);
        user.setUsername(username);
        user.setPasswordHash(hash);
        user.setNickname(username);
        user.setRole("USER");
        user.setStatus(1);
        return user;
    }
}
