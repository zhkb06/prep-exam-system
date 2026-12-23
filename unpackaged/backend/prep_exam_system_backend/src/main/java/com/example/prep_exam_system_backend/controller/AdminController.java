package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.AdminDtos.AdminOverviewVO;
import com.example.prep_exam_system_backend.dto.AdminDtos.AdminUserVO;
import com.example.prep_exam_system_backend.dto.AdminDtos.ResetPasswordRequest;
import com.example.prep_exam_system_backend.dto.AdminDtos.UserCreateRequest;
import com.example.prep_exam_system_backend.dto.AdminDtos.UserRoleRequest;
import com.example.prep_exam_system_backend.dto.AdminDtos.UserStatusRequest;
import com.example.prep_exam_system_backend.service.AdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理员端：系统概览、账号与角色管理（不涉及题库与教学管理）。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@SaCheckRole("admin")
public class AdminController {

    private final AdminService adminService;

    @GetMapping("/overview")
    public Result<AdminOverviewVO> overview() {
        return Result.ok(adminService.overview());
    }

    @GetMapping("/users")
    public Result<PageResult<AdminUserVO>> users(@RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String role,
                                                 @RequestParam(required = false) Integer status) {
        return Result.ok(adminService.pageUsers(page, size, keyword, role, status));
    }

    @PostMapping("/users")
    public Result<AdminUserVO> createUser(@Valid @RequestBody UserCreateRequest req) {
        return Result.ok(adminService.createUser(req));
    }

    @PutMapping("/users/{id}/role")
    public Result<AdminUserVO> updateUserRole(@PathVariable Long id, @Valid @RequestBody UserRoleRequest req) {
        return Result.ok(adminService.updateUserRole(StpUtil.getLoginIdAsLong(), id, req));
    }

    @PutMapping("/users/{id}/status")
    public Result<Void> updateUserStatus(@PathVariable Long id, @Valid @RequestBody UserStatusRequest req) {
        adminService.updateUserStatus(StpUtil.getLoginIdAsLong(), id, req.status());
        return Result.ok();
    }

    @PutMapping("/users/{id}/password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest req) {
        adminService.resetPassword(StpUtil.getLoginIdAsLong(), id, req);
        return Result.ok();
    }

    @DeleteMapping("/users/{id}")
    public Result<Void> deleteUser(@PathVariable Long id) {
        adminService.deleteUser(StpUtil.getLoginIdAsLong(), id);
        return Result.ok();
    }
}
