package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.AuthDtos.LoginRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.LoginResponse;
import com.example.prep_exam_system_backend.dto.AuthDtos.PasswordRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.ProfileRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.RegisterRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.UserVO;
import com.example.prep_exam_system_backend.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public Result<LoginResponse> register(@Valid @RequestBody RegisterRequest req) {
        return Result.ok(authService.register(req));
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        return Result.ok(authService.login(req));
    }

    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.ok(authService.me(StpUtil.getLoginIdAsLong()));
    }

    @PutMapping("/profile")
    public Result<UserVO> updateProfile(@Valid @RequestBody ProfileRequest req) {
        return Result.ok(authService.updateProfile(StpUtil.getLoginIdAsLong(), req));
    }

    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody PasswordRequest req) {
        authService.changePassword(StpUtil.getLoginIdAsLong(), req);
        return Result.ok();
    }
}
