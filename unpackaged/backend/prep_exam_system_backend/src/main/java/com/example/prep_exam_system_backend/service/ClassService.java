package com.example.prep_exam_system_backend.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.dto.ClassDtos.ClassRequest;
import com.example.prep_exam_system_backend.dto.ClassDtos.ClassVO;
import com.example.prep_exam_system_backend.dto.ClassDtos.StudentBriefVO;
import com.example.prep_exam_system_backend.entity.Assignment;
import com.example.prep_exam_system_backend.entity.AssignmentSubmission;
import com.example.prep_exam_system_backend.entity.TeachingClass;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.AssignmentMapper;
import com.example.prep_exam_system_backend.mapper.AssignmentSubmissionMapper;
import com.example.prep_exam_system_backend.mapper.TeachingClassMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 教学班级：教师管理自己的班级并把学生分配进班；管理员可管理全部班级。
 */
@Service
@RequiredArgsConstructor
public class ClassService {

    private final TeachingClassMapper teachingClassMapper;
    private final UserMapper userMapper;
    private final AssignmentMapper assignmentMapper;
    private final AssignmentSubmissionMapper assignmentSubmissionMapper;
    private final AuditLogService auditLogService;

    private boolean isAdmin() {
        List<String> roles = StpUtil.getRoleList();
        return roles != null && roles.contains("admin");
    }

    /** 教师自己的班级 */
    public List<ClassVO> listByTeacher(Long teacherId) {
        return toVOs(teachingClassMapper.selectList(new LambdaQueryWrapper<TeachingClass>()
                .eq(TeachingClass::getTeacherId, teacherId)
                .orderByDesc(TeachingClass::getCreateTime)));
    }

    /** 管理员：全部班级 */
    public List<ClassVO> listAll() {
        return toVOs(teachingClassMapper.selectList(new LambdaQueryWrapper<TeachingClass>()
                .orderByDesc(TeachingClass::getCreateTime)));
    }

    private List<ClassVO> toVOs(List<TeachingClass> classes) {
        if (classes.isEmpty()) return List.of();
        List<Long> ids = classes.stream().map(TeachingClass::getId).toList();
        List<User> students = userMapper.selectList(new LambdaQueryWrapper<User>()
                .eq(User::getRole, "student").in(User::getClassId, ids));
        Map<Long, Integer> countByClass = new HashMap<>();
        for (User u : students) {
            if (u.getClassId() != null) countByClass.merge(u.getClassId(), 1, Integer::sum);
        }
        List<Long> teacherIds = classes.stream().map(TeachingClass::getTeacherId).filter(Objects::nonNull).distinct().toList();
        Map<Long, User> teacherMap = new HashMap<>();
        if (!teacherIds.isEmpty()) {
            for (User t : userMapper.selectBatchIds(teacherIds)) teacherMap.put(t.getId(), t);
        }
        List<ClassVO> list = new ArrayList<>();
        for (TeachingClass c : classes) {
            User t = teacherMap.get(c.getTeacherId());
            String teacherName = t == null ? "未分配" : (t.getNickname() == null || t.getNickname().isBlank() ? t.getUsername() : t.getNickname());
            list.add(new ClassVO(c.getId(), c.getName(), c.getDescription(), teacherName, c.getTeacherId(),
                    countByClass.getOrDefault(c.getId(), 0), c.getCreateTime()));
        }
        return list;
    }

    public ClassVO create(Long operatorId, ClassRequest req) {
        TeachingClass c = new TeachingClass();
        c.setName(req.name().trim());
        c.setDescription(req.description() == null ? null : req.description().trim());
        c.setTeacherId(operatorId);
        c.setStatus(1);
        c.setCreateTime(LocalDateTime.now());
        teachingClassMapper.insert(c);
        auditLogService.record("class", "create", String.valueOf(c.getId()), c.getName());
        return new ClassVO(c.getId(), c.getName(), c.getDescription(), null, c.getTeacherId(), 0, c.getCreateTime());
    }

    @Transactional
    public void delete(Long operatorId, Long classId) {
        TeachingClass c = requireOwned(classId, operatorId);
        // 学生出班
        List<User> students = userMapper.selectList(new LambdaQueryWrapper<User>().eq(User::getClassId, classId));
        for (User u : students) {
            u.setClassId(null);
            userMapper.updateById(u);
        }
        // 删除班级下的作业与提交
        List<Assignment> assignments = assignmentMapper.selectList(new LambdaQueryWrapper<Assignment>()
                .eq(Assignment::getClassId, classId));
        for (Assignment a : assignments) {
            assignmentSubmissionMapper.delete(new LambdaQueryWrapper<AssignmentSubmission>()
                    .eq(AssignmentSubmission::getAssignmentId, a.getId()));
        }
        assignmentMapper.delete(new LambdaQueryWrapper<Assignment>().eq(Assignment::getClassId, classId));
        teachingClassMapper.deleteById(classId);
        auditLogService.record("class", "delete", String.valueOf(classId), c.getName());
    }

    public List<StudentBriefVO> students(Long classId, Long operatorId) {
        requireOwned(classId, operatorId);
        TeachingClass c = teachingClassMapper.selectById(classId);
        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>()
                .eq(User::getRole, "student").eq(User::getClassId, classId)
                .orderByAsc(User::getCreateTime));
        List<StudentBriefVO> list = new ArrayList<>();
        for (User u : users) {
            list.add(new StudentBriefVO(u.getId(), u.getUsername(), u.getNickname(), u.getTargetMajor(),
                    u.getClassId(), c == null ? "" : c.getName(), u.getStatus()));
        }
        return list;
    }

    /** 班级可选学生：未分班或已在本班的学生 */
    public List<StudentBriefVO> assignableStudents(Long classId, Long operatorId) {
        requireOwned(classId, operatorId);
        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>()
                .eq(User::getRole, "student")
                .and(w -> w.isNull(User::getClassId).or().eq(User::getClassId, classId))
                .orderByAsc(User::getCreateTime));
        List<StudentBriefVO> list = new ArrayList<>();
        for (User u : users) {
            list.add(new StudentBriefVO(u.getId(), u.getUsername(), u.getNickname(), u.getTargetMajor(),
                    u.getClassId(), null, u.getStatus()));
        }
        return list;
    }

    @Transactional
    public void assignStudents(Long operatorId, Long classId, List<Long> studentIds) {
        requireOwned(classId, operatorId);
        int n = 0;
        for (Long sid : studentIds) {
            User u = userMapper.selectById(sid);
            if (u == null || !"student".equals(u.getRole())) continue;
            u.setClassId(classId);
            userMapper.updateById(u);
            n++;
        }
        auditLogService.record("class", "assign", String.valueOf(classId), "加入 " + n + " 名学生");
    }

    public void removeStudent(Long operatorId, Long classId, Long studentId) {
        requireOwned(classId, operatorId);
        User u = userMapper.selectById(studentId);
        if (u == null || !Objects.equals(u.getClassId(), classId)) {
            throw new BusinessException("该学生不在本班");
        }
        u.setClassId(null);
        userMapper.updateById(u);
        auditLogService.record("class", "remove-student", String.valueOf(classId), "移出 " + u.getUsername());
    }

    public TeachingClass requireOwned(Long classId, Long operatorId) {
        TeachingClass c = teachingClassMapper.selectById(classId);
        if (c == null) throw new BusinessException("班级不存在");
        if (!isAdmin() && !Objects.equals(c.getTeacherId(), operatorId)) {
            throw new BusinessException(403, "只能管理自己的班级");
        }
        return c;
    }

    /** 教师名下的班级 ID（用于学情过滤） */
    public List<Long> classIdsOfTeacher(Long teacherId) {
        return teachingClassMapper.selectList(new LambdaQueryWrapper<TeachingClass>()
                        .eq(TeachingClass::getTeacherId, teacherId))
                .stream().map(TeachingClass::getId).toList();
    }
}
