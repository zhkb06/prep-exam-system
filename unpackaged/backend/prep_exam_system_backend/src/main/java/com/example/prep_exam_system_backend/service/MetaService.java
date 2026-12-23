package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.prep_exam_system_backend.cache.CacheService;
import com.example.prep_exam_system_backend.dto.MetaDtos.ChapterVO;
import com.example.prep_exam_system_backend.dto.MetaDtos.KnowledgePointVO;
import com.example.prep_exam_system_backend.dto.MetaDtos.MajorVO;
import com.example.prep_exam_system_backend.dto.MetaDtos.SubjectVO;
import com.example.prep_exam_system_backend.entity.Chapter;
import com.example.prep_exam_system_backend.entity.KnowledgePoint;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.Subject;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.ChapterMapper;
import com.example.prep_exam_system_backend.mapper.KnowledgePointMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.entity.ExamMajor;
import com.example.prep_exam_system_backend.mapper.ExamMajorMapper;
import com.example.prep_exam_system_backend.mapper.SubjectMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 科目 / 章节 / 知识点元数据服务，使用 Redis 缓存科目树。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MetaService {

    public static final String CACHE_SUBJECTS = "meta:subjects";

    private final SubjectMapper subjectMapper;
    private final ExamMajorMapper examMajorMapper;
    private final ChapterMapper chapterMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final QuestionMapper questionMapper;
    private final CacheService cacheService;
    private final JsonMapper jsonMapper;
    private final UserMapper userMapper;
    private final CategoryService categoryService;

    /**
     * 按登录用户过滤后的科目列表：学生只返回其报考大类对应的科目（公共文化课 + 本大类专业考核科目）；
     * 未登录、教师 / 管理员、或学生尚未填写大类时返回全部科目。
     */
    public List<SubjectVO> listSubjectsForUser(Long userId) {
        List<SubjectVO> all = listSubjects();
        if (userId == null) {
            return all;
        }
        User user = userMapper.selectById(userId);
        if (user == null || (user.getRole() != null && !"student".equals(user.getRole()))) {
            return all;
        }
        Set<Long> allowed = categoryService.allowedSubjectIds(user);
        if (allowed.isEmpty()) {
            return all;
        }
        return all.stream().filter(s -> allowed.contains(s.id())).toList();
    }

    public List<SubjectVO> listSubjects() {
        String cached = cacheService.get(CACHE_SUBJECTS);
        if (cached != null) {
            try {
                return jsonMapper.readValue(cached, new TypeReference<List<SubjectVO>>() {
                });
            } catch (Exception e) {
                log.warn("科目缓存解析失败，回源数据库: {}", e.getMessage());
            }
        }
        List<Subject> subjects = subjectMapper.selectList(
                new LambdaQueryWrapper<Subject>().orderByAsc(Subject::getSortNo).orderByAsc(Subject::getId));
        List<Chapter> chapters = chapterMapper.selectList(
                new LambdaQueryWrapper<Chapter>().orderByAsc(Chapter::getSubjectId).orderByAsc(Chapter::getSortNo));
        List<KnowledgePoint> kps = knowledgePointMapper.selectList(
                new LambdaQueryWrapper<KnowledgePoint>().orderByAsc(KnowledgePoint::getChapterId).orderByAsc(KnowledgePoint::getSortNo));

        Map<Long, List<KnowledgePoint>> kpByChapter = kps.stream().collect(Collectors.groupingBy(KnowledgePoint::getChapterId));
        Map<Long, List<Chapter>> chapterBySubject = chapters.stream().collect(Collectors.groupingBy(Chapter::getSubjectId));
        Map<Long, Long> questionCountBySubject = questionMapper.selectList(
                        new LambdaQueryWrapper<Question>()
                                .eq(Question::getStatus, 1)
                                .select(Question::getId, Question::getSubjectId))
                .stream().collect(Collectors.groupingBy(Question::getSubjectId, Collectors.counting()));

        List<SubjectVO> result = new ArrayList<>();
        for (Subject s : subjects) {
            List<ChapterVO> chapterVOs = new ArrayList<>();
            for (Chapter c : chapterBySubject.getOrDefault(s.getId(), List.of())) {
                List<KnowledgePointVO> kpVOs = kpByChapter.getOrDefault(c.getId(), List.of()).stream()
                        .map(k -> new KnowledgePointVO(k.getId(), k.getChapterId(), k.getSubjectId(), k.getName(), k.getDescription(), k.getSortNo()))
                        .toList();
                chapterVOs.add(new ChapterVO(c.getId(), c.getSubjectId(), c.getName(), c.getDescription(), c.getSortNo(), kpVOs));
            }
            result.add(new SubjectVO(s.getId(), s.getName(), s.getCode(), s.getDescription(), s.getColor(),
                    questionCountBySubject.getOrDefault(s.getId(), 0L).intValue(), chapterVOs));
        }
        // 题库仍在初始化（结果为 0 个科目）时不写入缓存，避免启动瞬间的空列表被缓存 10 分钟
        if (!result.isEmpty()) {
            try {
                cacheService.set(CACHE_SUBJECTS, jsonMapper.writeValueAsString(result), Duration.ofMinutes(10));
            } catch (Exception e) {
                log.warn("写入科目缓存失败: {}", e.getMessage());
            }
        }
        return result;
    }

    /** 2026 河北专升本专业对照表（大类 → 专业门类 → 联考专业 → 两门专业考核科目） */
    public List<MajorVO> listMajors() {
        return examMajorMapper.selectList(new LambdaQueryWrapper<ExamMajor>()
                        .orderByAsc(ExamMajor::getSortNo).orderByAsc(ExamMajor::getId))
                .stream().map(m -> new MajorVO(m.getId(), m.getCategory(), m.getName(), m.getMajors(),
                        m.getExam1SubjectId(), m.getExam1Name(), m.getExam2SubjectId(), m.getExam2Name()))
                .toList();
    }

    /** 清空科目缓存（题库变更时调用） */
    public void evictSubjects() {
        cacheService.delete(CACHE_SUBJECTS);
    }

    public Map<Long, Subject> subjectMap() {
        return subjectMapper.selectList(null).stream()
                .collect(Collectors.toMap(Subject::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    public Map<Long, Chapter> chapterMap() {
        return chapterMapper.selectList(null).stream()
                .collect(Collectors.toMap(Chapter::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    public Map<Long, KnowledgePoint> knowledgePointMap() {
        return knowledgePointMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }
}
