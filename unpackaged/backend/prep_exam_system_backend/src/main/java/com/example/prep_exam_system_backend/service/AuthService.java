package com.example.prep_exam_system_backend.service;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.ExamCalendar;
import com.example.prep_exam_system_backend.dto.AuthDtos.LoginRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.LoginResponse;
import com.example.prep_exam_system_backend.dto.AuthDtos.PasswordRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.ProfileRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.RegisterRequest;
import com.example.prep_exam_system_backend.dto.AuthDtos.UserVO;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final AuditLogService auditLogService;
    private final CategoryService categoryService;
    private final SmartService smartService;

    public LoginResponse register(RegisterRequest req) {
        String username = req.username().trim();
        Long count = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (count != null && count > 0) {
            throw new BusinessException("用户名已存在，请更换后重试");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(BCrypt.hashpw(req.password(), BCrypt.gensalt(10)));
        user.setNickname(req.nickname() == null || req.nickname().isBlank() ? username : req.nickname().trim());
        user.setRole("student");
        // 注册必须选择报考大类（或对照表中的具体专业），系统据此只展示该大类相关内容
        String major = categoryService.requireValidMajor(req.targetMajor(), true);
        user.setTargetMajor(major);
        // 考试年份优先：后端自动换算成当年考试日期；兼容旧客户端直接传 examDate
        LocalDate examDate = req.examYear() != null ? ExamCalendar.examDate(req.examYear()) : req.examDate();
        user.setExamDate(examDate);
        user.setDailyGoal(20);
        user.setStatus(1);
        LocalDateTime now = LocalDateTime.now();
        user.setCreateTime(now);
        user.setUpdateTime(now);
        userMapper.insert(user);
        StpUtil.login(user.getId());
        auditLogService.record("auth", "register", username, "注册成功，自动登录学生端");
        return new LoginResponse(StpUtil.getTokenValue(), toVO(user));
    }

    public LoginResponse login(LoginRequest req) {
        String username = req.username().trim();
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || !BCrypt.checkpw(req.password(), user.getPassword())) {
            throw new BusinessException("用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException("账号已被禁用，请联系管理员");
        }
        StpUtil.login(user.getId());
        auditLogService.record("auth", "login", username, "登录成功");
        return new LoginResponse(StpUtil.getTokenValue(), toVO(user));
    }

    public void logout() {
        StpUtil.logout();
    }

    public UserVO me(Long userId) {
        User user = requireUser(userId);
        return toVO(user);
    }

    public UserVO updateProfile(Long userId, ProfileRequest req) {
        User user = requireUser(userId);
        boolean changed = false;
        if (req.nickname() != null && !req.nickname().isBlank()) {
            user.setNickname(req.nickname().trim());
            changed = true;
        }
        // 教师端/管理员端不维护学生的报考信息、考试日期与刷题目标
        boolean student = user.getRole() == null || "student".equals(user.getRole());
        if (student) {
            if (req.targetMajor() != null) {
                String major = categoryService.requireValidMajor(req.targetMajor(), false);
                user.setTargetMajor(major);
                changed = true;
            }
            if (req.examYear() != null) {
                user.setExamDate(ExamCalendar.examDate(req.examYear()));
                changed = true;
            } else if (req.examDate() != null) {
                user.setExamDate(req.examDate());
                changed = true;
            }
            if (req.dailyGoal() != null) {
                user.setDailyGoal(req.dailyGoal());
                changed = true;
            }
        }
        if (changed) {
            user.setUpdateTime(LocalDateTime.now());
            userMapper.updateById(user);
            // 报考大类 / 考试年份变化后，学情报告缓存里的科目范围需要重建
            smartService.evictUserCache(userId);
        }
        return toVO(user);
    }

    public void changePassword(Long userId, PasswordRequest req) {
        User user = requireUser(userId);
        if (!BCrypt.checkpw(req.oldPassword(), user.getPassword())) {
            throw new BusinessException("原密码不正确");
        }
        user.setPassword(BCrypt.hashpw(req.newPassword(), BCrypt.gensalt(10)));
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        auditLogService.record("auth", "password", user.getUsername(), "修改登录密码");
        // 改密后使旧登录态失效，前端会引导重新登录
        try {
            StpUtil.logout(userId);
        } catch (Exception ignored) {
            // 忽略未登录等异常
        }
    }

    public User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(401, "用户不存在或登录已失效");
        }
        return user;
    }

    public UserVO toVO(User user) {
        return new UserVO(user.getId(), user.getUsername(), user.getNickname(), user.getRole(), user.getAvatar(),
                user.getExamDate(), user.getTargetMajor(), user.getDailyGoal(), user.getCreateTime(),
                categoryService.resolveCategory(user.getTargetMajor()),
                user.getExamDate() == null ? null : user.getExamDate().getYear());
    }
}
