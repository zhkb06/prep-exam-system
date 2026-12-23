package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.dto.MetaDtos.CategoryVO;
import com.example.prep_exam_system_backend.dto.MetaDtos.SubjectBriefVO;
import com.example.prep_exam_system_backend.entity.ExamMajor;
import com.example.prep_exam_system_backend.entity.Subject;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.ExamMajorMapper;
import com.example.prep_exam_system_backend.mapper.SubjectMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 报考大类服务：把 2026 河北专升本「专业对照表」归并为 10 个考试大类，
 * 每个大类对应一组考试科目（政治、英语两门公共文化课 + 该大类下所有专业考核科目）。
 *
 * 作用：
 *  1. 注册 / 个人中心只让考生选择大类（可再选具体专业），后端统一校验；
 *  2. 学生进入系统后，科目列表、练习、考试、学情分析只返回本大类相关科目；
 *  3. 考试年份 → 考试日期换算（{@link com.example.prep_exam_system_backend.common.ExamCalendar}）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryService {

    /** 公共文化课科目代码：政治、英语 */
    private static final Set<String> PUBLIC_CODES = Set.of("ZZ", "EN");
    private static final long CACHE_TTL_MS = 10 * 60 * 1000L;

    private final ExamMajorMapper examMajorMapper;
    private final SubjectMapper subjectMapper;
    private final UserMapper userMapper;

    private volatile Snapshot snapshot;

    private record Snapshot(
            List<CategoryVO> categories,
            Map<String, Set<Long>> subjectIdsByCategory,
            Map<String, String> categoryByMajor,
            Map<Long, String> subjectNameById) {
    }

    private static final class Acc {
        final Set<Long> subjectIds = new LinkedHashSet<>();
        final Set<String> majors = new LinkedHashSet<>();
        int rowCount;
    }

    private Snapshot snapshot() {
        Snapshot s = snapshot;
        if (s != null && System.currentTimeMillis() - loadedAt < CACHE_TTL_MS) {
            return s;
        }
        synchronized (this) {
            if (snapshot != null && System.currentTimeMillis() - loadedAt < CACHE_TTL_MS) {
                return snapshot;
            }
            Snapshot loaded = load();
            // 启动瞬间题库 / 专业对照表尚未初始化完成时结果为 0 条，不写入缓存，避免空列表被缓存 10 分钟
            if (loaded.categories().isEmpty()) {
                return loaded;
            }
            snapshot = loaded;
            loadedAt = System.currentTimeMillis();
            return loaded;
        }
    }

    private volatile long loadedAt;

    /** 清空大类缓存（专业对照表变更后可调用） */
    public void evict() {
        snapshot = null;
    }

    private Snapshot load() {
        List<Subject> subjects = subjectMapper.selectList(new LambdaQueryWrapper<Subject>()
                .orderByAsc(Subject::getSortNo).orderByAsc(Subject::getId));
        Map<Long, Subject> subjectById = new LinkedHashMap<>();
        for (Subject s : subjects) {
            subjectById.put(s.getId(), s);
        }
        List<Subject> publicSubjects = subjects.stream()
                .filter(s -> s.getCode() != null && PUBLIC_CODES.contains(s.getCode().toUpperCase()))
                .toList();
        Map<Long, String> subjectNameById = subjects.stream()
                .collect(Collectors.toMap(Subject::getId, Subject::getName, (a, b) -> a, LinkedHashMap::new));

        List<ExamMajor> rows = examMajorMapper.selectList(new LambdaQueryWrapper<ExamMajor>()
                .orderByAsc(ExamMajor::getSortNo).orderByAsc(ExamMajor::getId));

        Map<String, Acc> accByCategory = new LinkedHashMap<>();
        Map<String, String> categoryByMajor = new LinkedHashMap<>();
        for (ExamMajor row : rows) {
            String category = row.getCategory() == null ? "" : row.getCategory().trim();
            if (category.isEmpty()) {
                continue;
            }
            Acc acc = accByCategory.computeIfAbsent(category, k -> new Acc());
            acc.rowCount++;
            if (row.getMajors() != null) {
                for (String major : row.getMajors().split("/")) {
                    String m = major.trim();
                    if (!m.isEmpty()) {
                        acc.majors.add(m);
                        categoryByMajor.putIfAbsent(m, category);
                    }
                }
            }
            if (row.getExam1SubjectId() != null && subjectById.containsKey(row.getExam1SubjectId())) {
                acc.subjectIds.add(row.getExam1SubjectId());
            }
            if (row.getExam2SubjectId() != null && subjectById.containsKey(row.getExam2SubjectId())) {
                acc.subjectIds.add(row.getExam2SubjectId());
            }
        }

        List<CategoryVO> categories = new ArrayList<>();
        Map<String, Set<Long>> subjectIdsByCategory = new LinkedHashMap<>();
        for (Map.Entry<String, Acc> e : accByCategory.entrySet()) {
            Acc acc = e.getValue();
            List<SubjectBriefVO> briefs = new ArrayList<>();
            Set<Long> ids = new LinkedHashSet<>();
            // 公共文化课排在最前
            for (Subject p : publicSubjects) {
                if (ids.add(p.getId())) {
                    briefs.add(new SubjectBriefVO(p.getId(), p.getName(), true));
                }
            }
            // 专业考核科目按科目表顺序排列（高数、专业基础/综合等）
            for (Subject s : subjects) {
                if (acc.subjectIds.contains(s.getId()) && ids.add(s.getId())) {
                    briefs.add(new SubjectBriefVO(s.getId(), s.getName(), false));
                }
            }
            subjectIdsByCategory.put(e.getKey(), ids);
            categories.add(new CategoryVO(e.getKey(), acc.majors.size(), acc.rowCount, new ArrayList<>(acc.majors), briefs));
        }
        return new Snapshot(List.copyOf(categories),
                subjectIdsByCategory.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (a, b) -> a, LinkedHashMap::new)),
                categoryByMajor, subjectNameById);
    }

    /** 全部报考大类（按专业对照表顺序） */
    public List<CategoryVO> categories() {
        return snapshot().categories();
    }

    /** 判断一个名称是否为合法的大类或具体专业；合法返回所属大类，否则返回 null */
    public String resolveCategory(String targetMajor) {
        if (targetMajor == null || targetMajor.isBlank()) {
            return null;
        }
        String tm = targetMajor.trim();
        Snapshot s = snapshot();
        for (CategoryVO c : s.categories()) {
            if (c.category().equals(tm)) {
                return c.category();
            }
        }
        return s.categoryByMajor().get(tm);
    }

    /** 大类对应的科目 id 集合（未知名返回空集合） */
    public Set<Long> subjectIdsOfCategory(String category) {
        if (category == null) {
            return Set.of();
        }
        return snapshot().subjectIdsByCategory().getOrDefault(category, Set.of());
    }

    /**
     * 学生可访问的科目 id 集合。
     * 返回空集合表示「不做限制」（非学生、未填写报考大类或填报内容不在对照表中）。
     */
    public Set<Long> allowedSubjectIds(Long userId) {
        if (userId == null) {
            return Set.of();
        }
        User user = userMapper.selectById(userId);
        return allowedSubjectIds(user);
    }

    public Set<Long> allowedSubjectIds(User user) {
        if (user == null || (user.getRole() != null && !"student".equals(user.getRole()))) {
            return Set.of();
        }
        String category = resolveCategory(user.getTargetMajor());
        if (category == null) {
            return Set.of();
        }
        return subjectIdsOfCategory(category);
    }

    public String categoryOfUser(User user) {
        return user == null ? null : resolveCategory(user.getTargetMajor());
    }

    /** 校验学生是否可以选择某个科目：不属于本大类时抛出 403 */
    public void checkSubjectAllowed(Long userId, Long subjectId) {
        if (userId == null || subjectId == null) {
            return;
        }
        User user = userMapper.selectById(userId);
        if (user == null || (user.getRole() != null && !"student".equals(user.getRole()))) {
            return;
        }
        String category = resolveCategory(user.getTargetMajor());
        if (category == null) {
            return;
        }
        Set<Long> allowed = subjectIdsOfCategory(category);
        if (!allowed.isEmpty() && !allowed.contains(subjectId)) {
            String name = snapshot().subjectNameById().getOrDefault(subjectId, "该科目");
            throw new BusinessException(403, "「" + name + "」不属于你报考的「" + category + "」考试科目");
        }
    }

    /** 注册 / 修改资料时校验报考专业：必须是大类或对照表中的具体专业 */
    public String requireValidMajor(String targetMajor, boolean required) {
        if (targetMajor == null || targetMajor.isBlank()) {
            if (required) {
                throw new BusinessException("请选择报考大类");
            }
            return null;
        }
        String tm = targetMajor.trim();
        if (resolveCategory(tm) == null) {
            throw new BusinessException("报考大类不在 2026 河北专升本专业对照表中，请重新选择");
        }
        return tm;
    }
}
