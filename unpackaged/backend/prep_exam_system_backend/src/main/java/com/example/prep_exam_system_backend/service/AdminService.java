package com.example.prep_exam_system_backend.service;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.ScoreUtil;
import com.example.prep_exam_system_backend.dto.AdminDtos.AdminOverviewVO;
import com.example.prep_exam_system_backend.dto.AdminDtos.AdminUserVO;
import com.example.prep_exam_system_backend.dto.AdminDtos.ResetPasswordRequest;
import com.example.prep_exam_system_backend.dto.AdminDtos.UserCreateRequest;
import com.example.prep_exam_system_backend.dto.AdminDtos.UserRoleRequest;
import com.example.prep_exam_system_backend.entity.AnnouncementRead;
import com.example.prep_exam_system_backend.entity.ExamAnswer;
import com.example.prep_exam_system_backend.entity.ExamRecord;
import com.example.prep_exam_system_backend.entity.Favorite;
import com.example.prep_exam_system_backend.entity.KnowledgeMastery;
import com.example.prep_exam_system_backend.entity.StudyPlan;
import com.example.prep_exam_system_backend.entity.StudyRecord;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.entity.WrongQuestion;
import com.example.prep_exam_system_backend.mapper.AnnouncementReadMapper;
import com.example.prep_exam_system_backend.mapper.ExamAnswerMapper;
import com.example.prep_exam_system_backend.mapper.ExamRecordMapper;
import com.example.prep_exam_system_backend.mapper.FavoriteMapper;
import com.example.prep_exam_system_backend.mapper.KnowledgeMasteryMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.StudyPlanMapper;
import com.example.prep_exam_system_backend.mapper.StudyRecordMapper;
import com.example.prep_exam_system_backend.mapper.SubjectMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import com.example.prep_exam_system_backend.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 管理员端服务：系统账号与角色治理、启停、重置密码、系统概览。
 * 题库与教学数据由教师端负责，管理员不介入教学内容；学生端不涉及管理功能。
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    private static final Set<String> ROLES = Set.of("student", "teacher", "admin");

    private final UserMapper userMapper;
    private final SubjectMapper subjectMapper;
    private final QuestionMapper questionMapper;
    private final ExamRecordMapper examRecordMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final WrongQuestionMapper wrongQuestionMapper;
    private final FavoriteMapper favoriteMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final KnowledgeMasteryMapper knowledgeMasteryMapper;
    private final StudyPlanMapper studyPlanMapper;
    private final AnnouncementReadMapper announcementReadMapper;
    private final SmartService smartService;
    private final AuditLogService auditLogService;
    private final CategoryService categoryService;

    // ------------------------------------------------------------------ 系统概览

    public AdminOverviewVO overview() {
        List<User> users = userMapper.selectList(null);
        int studentCount = (int) users.stream().filter(u -> "student".equals(u.getRole())).count();
        int teacherCount = (int) users.stream().filter(u -> "teacher".equals(u.getRole())).count();
        int adminCount = (int) users.stream().filter(u -> "admin".equals(u.getRole())).count();
        int active = (int) users.stream().filter(u -> u.getStatus() != null && u.getStatus() == 1).count();
        Long subjectCount = subjectMapper.selectCount(null);
        Long questionCount = questionMapper.selectCount(null);
        Long activeQuestionCount = questionMapper.selectCount(new LambdaQueryWrapper<com.example.prep_exam_system_backend.entity.Question>()
                .eq(com.example.prep_exam_system_backend.entity.Question::getStatus, 1));
        List<ExamRecord> exams = examRecordMapper.selectList(new LambdaQueryWrapper<ExamRecord>().eq(ExamRecord::getStatus, 1));
        Long studyRecordCount = studyRecordMapper.selectCount(null);
        double avg = exams.stream().mapToDouble(e -> e.getScore() == null ? 0 : e.getScore().doubleValue()).average().orElse(0);
        return new AdminOverviewVO(users.size(), studentCount, teacherCount, adminCount, active, users.size() - active,
                subjectCount == null ? 0 : subjectCount.intValue(), questionCount == null ? 0 : questionCount.intValue(),
                activeQuestionCount == null ? 0 : activeQuestionCount.intValue(), exams.size(),
                studyRecordCount == null ? 0 : studyRecordCount, ScoreUtil.round1(avg));
    }

    // ------------------------------------------------------------------ 用户与角色管理

    public PageResult<AdminUserVO> pageUsers(int page, int size, String keyword, String role, Integer status) {
        String roleFilter = role == null || role.isBlank() ? null : role.trim().toLowerCase(Locale.ROOT);
        Page<User> p = userMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<User>()
                        .eq(roleFilter != null, User::getRole, roleFilter)
                        .eq(status != null, User::getStatus, status)
                        .and(keyword != null && !keyword.isBlank(), w -> w
                                .like(User::getUsername, keyword.trim()).or().like(User::getNickname, keyword.trim()))
                        .orderByDesc(User::getCreateTime));
        List<AdminUserVO> list = p.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(p, list);
    }

    public AdminUserVO createUser(UserCreateRequest req) {
        String role = normalizeRole(req.role());
        String username = req.username().trim();
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BusinessException("用户名已存在，请更换后重试");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(BCrypt.hashpw(req.password(), BCrypt.gensalt(10)));
        user.setNickname(req.nickname() == null || req.nickname().isBlank() ? username : req.nickname().trim());
        user.setRole(role);
        if ("student".equals(role)) {
            // 学生：考试年份 → 自动换算考试日期；报考大类需在专业对照表内（可只选大类）
            user.setExamDate(req.examYear() != null
                    ? com.example.prep_exam_system_backend.common.ExamCalendar.examDate(req.examYear())
                    : req.examDate());
            user.setTargetMajor(req.targetMajor() == null || req.targetMajor().isBlank()
                    ? null : categoryService.requireValidMajor(req.targetMajor(), false));
        } else {
            user.setExamDate(null);
            user.setTargetMajor(req.targetMajor() == null || req.targetMajor().isBlank() ? null : req.targetMajor().trim());
        }
        user.setDailyGoal(req.dailyGoal() == null ? 20 : req.dailyGoal());
        user.setStatus(1);
        LocalDateTime now = LocalDateTime.now();
        user.setCreateTime(now);
        user.setUpdateTime(now);
        userMapper.insert(user);
        auditLogService.record("admin", "user.create", username, "新建账号，角色=" + role);
        return toVO(user);
    }

    public AdminUserVO updateUserRole(Long operatorId, Long userId, UserRoleRequest req) {
        String role = normalizeRole(req.role());
        User user = requireUser(userId);
        if (userId.equals(operatorId)) {
            throw new BusinessException("不能修改当前登录管理员自己的角色");
        }
        if (role.equals(user.getRole())) {
            return toVO(user);
        }
        user.setRole(role);
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        forceLogout(userId);
        auditLogService.record("admin", "user.role", String.valueOf(userId), "角色由 " + user.getRole() + " 改为 " + role);
        return toVO(user);
    }

    public void updateUserStatus(Long operatorId, Long userId, Integer status) {
        User user = requireUser(userId);
        if (userId.equals(operatorId) && status != null && status == 0) {
            throw new BusinessException("不能禁用当前登录的管理员账号");
        }
        user.setStatus(status);
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        if (status != null && status == 0) {
            forceLogout(userId);
        }
        smartService.evictUserCache(userId);
        auditLogService.record("admin", "user.status", String.valueOf(userId), "状态改为 " + status);
    }

    public void resetPassword(Long operatorId, Long userId, ResetPasswordRequest req) {
        User user = requireUser(userId);
        if (userId.equals(operatorId)) {
            throw new BusinessException("请在个人设置中修改当前管理员自己的密码");
        }
        user.setPassword(BCrypt.hashpw(req.newPassword(), BCrypt.gensalt(10)));
        user.setUpdateTime(LocalDateTime.now());
        userMapper.updateById(user);
        forceLogout(userId);
        auditLogService.record("admin", "user.password", String.valueOf(userId), "管理员重置密码");
    }

    /**
     * 删除账号：同时清理该用户的答题记录、错题、收藏、模考、知识点掌握、学习计划与公告已读记录。
     * 保护规则：不能删除当前登录账号；不能删除最后一个管理员账号。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long operatorId, Long userId) {
        User user = requireUser(userId);
        if (userId.equals(operatorId)) {
            throw new BusinessException("不能删除当前登录的账号");
        }
        if ("admin".equals(user.getRole())) {
            Long remain = userMapper.selectCount(new LambdaQueryWrapper<User>()
                    .eq(User::getRole, "admin").ne(User::getId, userId));
            if (remain == null || remain == 0) {
                throw new BusinessException("系统至少需要保留一个管理员账号，无法删除");
            }
        }
        examAnswerMapper.delete(new LambdaQueryWrapper<ExamAnswer>().eq(ExamAnswer::getUserId, userId));
        examRecordMapper.delete(new LambdaQueryWrapper<ExamRecord>().eq(ExamRecord::getUserId, userId));
        studyRecordMapper.delete(new LambdaQueryWrapper<StudyRecord>().eq(StudyRecord::getUserId, userId));
        wrongQuestionMapper.delete(new LambdaQueryWrapper<WrongQuestion>().eq(WrongQuestion::getUserId, userId));
        favoriteMapper.delete(new LambdaQueryWrapper<Favorite>().eq(Favorite::getUserId, userId));
        knowledgeMasteryMapper.delete(new LambdaQueryWrapper<KnowledgeMastery>().eq(KnowledgeMastery::getUserId, userId));
        studyPlanMapper.delete(new LambdaQueryWrapper<StudyPlan>().eq(StudyPlan::getUserId, userId));
        announcementReadMapper.delete(new LambdaQueryWrapper<AnnouncementRead>().eq(AnnouncementRead::getUserId, userId));
        userMapper.deleteById(userId);
        forceLogout(userId);
        auditLogService.record("admin", "user.delete", user.getUsername(), "删除账号（角色=" + user.getRole() + "）");
    }

    private void forceLogout(Long userId) {
        try {
            StpUtil.kickout(userId);
        } catch (Exception ignored) {
            // 用户可能本来就未登录
        }
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        return user;
    }

    private String normalizeRole(String raw) {
        String role = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!ROLES.contains(role)) {
            throw new BusinessException("角色只能为 student（学生）、teacher（教师）或 admin（管理员）");
        }
        return role;
    }

    private AdminUserVO toVO(User u) {
        return new AdminUserVO(u.getId(), u.getUsername(), u.getNickname(), u.getRole(), u.getStatus(),
                u.getExamDate(), u.getTargetMajor(), u.getDailyGoal(), u.getCreateTime());
    }
}
