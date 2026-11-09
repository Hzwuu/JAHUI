package com.moontarot.module.user.controller;

import com.moontarot.common.api.Result;
import com.moontarot.common.security.CurrentUser;
import com.moontarot.module.user.dto.AuthResponse;
import com.moontarot.module.user.dto.LoginRequest;
import com.moontarot.module.user.dto.RegisterRequest;
import com.moontarot.module.user.dto.UserProfile;
import com.moontarot.module.user.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证 API。
 *
 * <ul>
 *   <li>POST /api/auth/register 注册(公开)</li>
 *   <li>POST /api/auth/login 登录(公开)</li>
 *   <li>GET /api/auth/me 当前用户信息(需 JWT)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public Result<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return Result.ok(authService.register(request));
    }

    @PostMapping("/login")
    public Result<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request));
    }

    @GetMapping("/me")
    public Result<UserProfile> me() {
        return Result.ok(authService.me(CurrentUser.userId()));
    }
}
