package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.prep_exam_system_backend.common.AnswerGrader;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.ScoreUtil;
import com.example.prep_exam_system_backend.dto.AdminDtos.AdminQuestionVO;
import com.example.prep_exam_system_backend.dto.AdminDtos.ImportResult;
import com.example.prep_exam_system_backend.dto.AdminDtos.QuestionUpsertRequest;
import com.example.prep_exam_system_backend.dto.PracticeDtos.OptionVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.ReportVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.RecentExamVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.StudentDetailVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.StudentLearnVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.SubjectQuestionStatVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.TeacherExamVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.TeacherOverviewVO;
import com.example.prep_exam_system_backend.entity.Chapter;
import com.example.prep_exam_system_backend.entity.ExamRecord;
import com.example.prep_exam_system_backend.entity.KnowledgePoint;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.StudyRecord;
import com.example.prep_exam_system_backend.entity.Subject;
import com.example.prep_exam_system_backend.entity.TeachingClass;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.entity.WrongQuestion;
import com.example.prep_exam_system_backend.mapper.ChapterMapper;
import com.example.prep_exam_system_backend.mapper.ExamRecordMapper;
import com.example.prep_exam_system_backend.mapper.KnowledgePointMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.StudyRecordMapper;
import com.example.prep_exam_system_backend.mapper.SubjectMapper;
import com.example.prep_exam_system_backend.mapper.TeachingClassMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import com.example.prep_exam_system_backend.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 教师端服务：题库建设与维护、教学工作台、学生学情、模考记录查看。
 * 教师只负责教学内容，不涉及账号/角色管理（由管理员端负责）。
 */
@Service
@RequiredArgsConstructor
public class TeacherService {

    private final QuestionMapper questionMapper;
    private final SubjectMapper subjectMapper;
    private final ChapterMapper chapterMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final UserMapper userMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final ExamRecordMapper examRecordMapper;
    private final WrongQuestionMapper wrongQuestionMapper;
    private final MetaService metaService;
    private final QuestionSupport questionSupport;
    private final SmartService smartService;
    private final AuditLogService auditLogService;
    private final TeachingClassMapper teachingClassMapper;

    // ------------------------------------------------------------------ 教师工作台

    public TeacherOverviewVO overview(Long teacherId) {
        List<Question> allQuestions = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .select(Question::getId, Question::getSubjectId, Question::getStatus));
        int totalQuestions = allQuestions.size();
        int activeQuestions = (int) allQuestions.stream().filter(q -> q.getStatus() != null && q.getStatus() == 1).count();
        int offlineQuestions = totalQuestions - activeQuestions;

        List<Subject> subjects = subjectMapper.selectList(new LambdaQueryWrapper<Subject>()
                .orderByAsc(Subject::getSortNo).orderByAsc(Subject::getId));
        Map<Long, List<Question>> bySubject = allQuestions.stream()
                .collect(Collectors.groupingBy(Question::getSubjectId));
        List<SubjectQuestionStatVO> subjectStats = new ArrayList<>();
        for (Subject s : subjects) {
            List<Question> list = bySubject.getOrDefault(s.getId(), List.of());
            int active = (int) list.stream().filter(q -> q.getStatus() != null && q.getStatus() == 1).count();
            subjectStats.add(new SubjectQuestionStatVO(s.getId(), s.getName(),
                    s.getColor() == null ? "#6366f1" : s.getColor(), list.size(), active, list.size() - active));
        }

        List<Long> myClassIds = classIdsOfTeacher(teacherId);
        Long studentCount = myClassIds.isEmpty() ? 0L
                : userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getRole, "student").in(User::getClassId, myClassIds));
        List<ExamRecord> finishedExams = examRecordMapper.selectList(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getStatus, 1).orderByDesc(ExamRecord::getStartTime));
        int examCount = finishedExams.size();
        BigDecimal avgExamScore = averageScore(finishedExams);

        List<ExamRecord> recent = finishedExams.stream().limit(5).toList();
        List<RecentExamVO> recentExams = new ArrayList<>();
        if (!recent.isEmpty()) {
            List<Long> userIds = recent.stream().map(ExamRecord::getUserId).distinct().toList();
            Map<Long, User> users = userMapper.selectBatchIds(userIds).stream()
                    .collect(Collectors.toMap(User::getId, Function.identity()));
            Map<Long, Subject> subjectMap = metaService.subjectMap();
            for (ExamRecord e : recent) {
                User u = users.get(e.getUserId());
                Subject s = e.getSubjectId() == null ? null : subjectMap.get(e.getSubjectId());
                String display = u == null ? "未知学生" : (u.getNickname() == null || u.getNickname().isBlank() ? u.getUsername() : u.getNickname());
                recentExams.add(new RecentExamVO(e.getId(), display, u == null ? "" : u.getUsername(),
                        s == null ? "综合" : s.getName(), e.getTitle(), e.getScore(), e.getCorrectCount(),
                        e.getTotalCount(), e.getSubmitTime()));
            }
        }
        return new TeacherOverviewVO(totalQuestions, activeQuestions, offlineQuestions, subjects.size(),
                studentCount == null ? 0 : studentCount.intValue(), examCount, avgExamScore, subjectStats, recentExams);
    }

    private BigDecimal averageScore(List<ExamRecord> exams) {
        if (exams.isEmpty()) {
            return BigDecimal.ZERO.setScale(1);
        }
        double avg = exams.stream().mapToDouble(e -> e.getScore() == null ? 0 : e.getScore().doubleValue()).average().orElse(0);
        return ScoreUtil.round1(avg);
    }

    // ------------------------------------------------------------------ 题库管理（教师职责）

    public PageResult<AdminQuestionVO> pageQuestions(int page, int size, Long subjectId, Integer questionType,
                                                     Integer difficulty, Integer status, String keyword) {
        Page<Question> p = questionMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<Question>()
                        .eq(subjectId != null, Question::getSubjectId, subjectId)
                        .eq(questionType != null, Question::getQuestionType, questionType)
                        .eq(difficulty != null, Question::getDifficulty, difficulty)
                        .eq(status != null, Question::getStatus, status)
                        .and(keyword != null && !keyword.isBlank(), w -> w
                                .like(Question::getStem, keyword.trim()).or().like(Question::getTags, keyword.trim()))
                        .orderByDesc(Question::getCreateTime).orderByDesc(Question::getId));
        Map<Long, Subject> subjects = metaService.subjectMap();
        Map<Long, Chapter> chapters = metaService.chapterMap();
        Map<Long, KnowledgePoint> kps = metaService.knowledgePointMap();
        List<AdminQuestionVO> list = p.getRecords().stream().map(q -> {
            Subject s = subjects.get(q.getSubjectId());
            Chapter c = chapters.get(q.getChapterId());
            KnowledgePoint k = kps.get(q.getKpId());
            return new AdminQuestionVO(q.getId(), q.getSubjectId(), s == null ? "" : s.getName(),
                    q.getChapterId(), c == null ? "" : c.getName(), q.getKpId(), k == null ? "" : k.getName(),
                    q.getQuestionType(), q.getDifficulty(), q.getStem(), questionSupport.parseOptions(q),
                    q.getAnswer(), q.getAnalysis(), questionSupport.parseTags(q.getTags()), q.getSource(),
                    q.getStatus(), q.getCreateTime(), q.getUpdateTime());
        }).toList();
        return PageResult.of(p, list);
    }

    public AdminQuestionVO createQuestion(Long teacherId, QuestionUpsertRequest req) {
        Question q = new Question();
        applyQuestion(q, req);
        q.setCreatorId(teacherId);
        LocalDateTime now = LocalDateTime.now();
        q.setCreateTime(now);
        q.setUpdateTime(now);
        questionMapper.insert(q);
        metaService.evictSubjects();
        auditLogService.record("question", "create", String.valueOf(q.getId()), req.stem());
        return toVO(q);
    }

    public AdminQuestionVO updateQuestion(Long id, QuestionUpsertRequest req) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            throw new BusinessException("题目不存在");
        }
        applyQuestion(q, req);
        q.setUpdateTime(LocalDateTime.now());
        questionMapper.updateById(q);
        metaService.evictSubjects();
        auditLogService.record("question", "update", String.valueOf(id), req.stem());
        return toVO(q);
    }

    /** 下架题目（逻辑删除，保留历史答题记录可回溯） */
    public void offlineQuestion(Long id) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            throw new BusinessException("题目不存在");
        }
        q.setStatus(0);
        q.setUpdateTime(LocalDateTime.now());
        questionMapper.updateById(q);
        metaService.evictSubjects();
        auditLogService.record("question", "offline", String.valueOf(id), q.getStem());
    }

    public ImportResult importQuestions(Long teacherId, List<QuestionUpsertRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new BusinessException("导入数据不能为空");
        }
        int imported = 0;
        List<String> errors = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < requests.size(); i++) {
            QuestionUpsertRequest req = requests.get(i);
            try {
                Question q = new Question();
                applyQuestion(q, req);
                q.setCreatorId(teacherId);
                q.setCreateTime(now);
                q.setUpdateTime(now);
                questionMapper.insert(q);
                imported++;
            } catch (Exception e) {
                if (errors.size() < 30) {
                    String msg = e.getMessage() == null ? "数据格式有误" : e.getMessage();
                    errors.add("第 " + (i + 1) + " 条：" + msg);
                }
            }
        }
        if (imported > 0) {
            metaService.evictSubjects();
        }
        ImportResult result = new ImportResult(imported, requests.size() - imported, errors);
        auditLogService.record("question", "import", "batch", "成功 " + imported + " 条，跳过 " + result.skipped() + " 条");
        return result;
    }

    private void applyQuestion(Question q, QuestionUpsertRequest req) {
        Subject subject = subjectMapper.selectById(req.subjectId());
        if (subject == null) {
            throw new BusinessException("所选科目不存在");
        }
        Chapter chapter = chapterMapper.selectById(req.chapterId());
        if (chapter == null || !chapter.getSubjectId().equals(req.subjectId())) {
            throw new BusinessException("所选章节不存在或不属于该科目");
        }
        KnowledgePoint kp = knowledgePointMapper.selectById(req.kpId());
        if (kp == null || !kp.getSubjectId().equals(req.subjectId()) || !kp.getChapterId().equals(req.chapterId())) {
            throw new BusinessException("所选知识点不存在或不属于该章节");
        }
        int type = req.questionType();
        String answer;
        String optionsJson = null;
        if (type == 1 || type == 2) {
            if (req.options() == null || req.options().size() < 2) {
                throw new BusinessException("选择题至少需要 2 个选项");
            }
            List<OptionVO> options = new ArrayList<>();
            char key = 'A';
            StringBuilder keys = new StringBuilder();
            for (OptionVO opt : req.options()) {
                if (opt == null || opt.text() == null || opt.text().isBlank()) {
                    throw new BusinessException("选项内容不能为空");
                }
                String k = opt.key() == null || opt.key().isBlank() ? String.valueOf(key) : opt.key().trim().toUpperCase(Locale.ROOT);
                options.add(new OptionVO(k, opt.text().trim()));
                keys.append(k);
                key++;
            }
            optionsJson = questionSupport.writeOptions(options);
            String normalized = AnswerGrader.normalizeChoice(req.answer());
            if (type == 1 && normalized.length() != 1) {
                throw new BusinessException("单选题答案只能是一个选项字母");
            }
            if (type == 2 && normalized.length() < 2) {
                throw new BusinessException("多选题答案至少包含两个选项字母");
            }
            for (char c : normalized.toCharArray()) {
                if (keys.indexOf(String.valueOf(c)) < 0) {
                    throw new BusinessException("答案 " + c + " 不在选项范围内");
                }
            }
            answer = normalized;
        } else if (type == 3) {
            String v = req.answer().trim().toUpperCase(Locale.ROOT);
            if (v.equals("A") || v.equals("正确") || v.equals("对") || v.equals("T") || v.equals("TRUE")) {
                answer = "A";
            } else if (v.equals("B") || v.equals("错误") || v.equals("错") || v.equals("F") || v.equals("FALSE")) {
                answer = "B";
            } else {
                throw new BusinessException("判断题答案请填写 A（正确）或 B（错误）");
            }
        } else {
            answer = req.answer().trim();
        }
        q.setSubjectId(req.subjectId());
        q.setChapterId(req.chapterId());
        q.setKpId(req.kpId());
        q.setQuestionType(type);
        q.setDifficulty(req.difficulty());
        q.setStem(req.stem().trim());
        q.setOptionsJson(optionsJson);
        q.setAnswer(answer);
        q.setAnalysis(req.analysis());
        q.setTags(questionSupport.joinTags(req.tags()));
        q.setSource(req.source());
        q.setStatus(req.status() == null ? 1 : req.status());
    }

    private AdminQuestionVO toVO(Question q) {
        return new AdminQuestionVO(q.getId(), q.getSubjectId(), questionSupport.subjectName(q.getSubjectId()),
                q.getChapterId(), questionSupport.chapterName(q.getChapterId()), q.getKpId(),
                questionSupport.kpName(q.getKpId()), q.getQuestionType(), q.getDifficulty(), q.getStem(),
                questionSupport.parseOptions(q), q.getAnswer(), q.getAnalysis(), questionSupport.parseTags(q.getTags()),
                q.getSource(), q.getStatus(), q.getCreateTime(), q.getUpdateTime());
    }

    // ------------------------------------------------------------------ 学生学情（只读）

    /** 教师名下班级的 ID 列表 */
    private List<Long> classIdsOfTeacher(Long teacherId) {
        return teachingClassMapper.selectList(new LambdaQueryWrapper<TeachingClass>()
                        .eq(TeachingClass::getTeacherId, teacherId))
                .stream().map(TeachingClass::getId).toList();
    }

    public PageResult<StudentLearnVO> pageStudents(Long teacherId, int page, int size, String keyword) {
        List<Long> classIds = classIdsOfTeacher(teacherId);
        if (classIds.isEmpty()) {
            return PageResult.of(new Page<>(page, size), List.of());
        }
        Page<User> p = userMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<User>()
                        .eq(User::getRole, "student")
                        .in(User::getClassId, classIds)
                        .and(keyword != null && !keyword.isBlank(), w -> w
                                .like(User::getUsername, keyword.trim()).or().like(User::getNickname, keyword.trim()))
                        .orderByDesc(User::getCreateTime));
        return PageResult.of(p, buildStudentVOs(p.getRecords()));
    }

    public StudentDetailVO studentDetail(Long teacherId, Long studentId) {
        User user = userMapper.selectById(studentId);
        if (user == null || !"student".equals(user.getRole())) {
            throw new BusinessException("学生不存在");
        }
        if (user.getClassId() == null || !classIdsOfTeacher(teacherId).contains(user.getClassId())) {
            throw new BusinessException(403, "该学生不在你的班级");
        }
        List<StudentLearnVO> vos = buildStudentVOs(List.of(user));
        ReportVO report = smartService.report(studentId);
        return new StudentDetailVO(vos.isEmpty() ? null : vos.get(0), report);
    }

    private List<StudentLearnVO> buildStudentVOs(List<User> users) {
        if (users.isEmpty()) {
            return List.of();
        }
        List<Long> ids = users.stream().map(User::getId).toList();
        List<StudyRecord> records = studyRecordMapper.selectList(new LambdaQueryWrapper<StudyRecord>()
                .in(StudyRecord::getUserId, ids));
        Map<Long, List<StudyRecord>> recordsByUser = records.stream().collect(Collectors.groupingBy(StudyRecord::getUserId));
        List<WrongQuestion> wrongs = wrongQuestionMapper.selectList(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getStatus, 0).in(WrongQuestion::getUserId, ids));
        Map<Long, Long> wrongByUser = wrongs.stream().collect(Collectors.groupingBy(WrongQuestion::getUserId, Collectors.counting()));
        List<ExamRecord> exams = examRecordMapper.selectList(new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getStatus, 1).in(ExamRecord::getUserId, ids));
        Map<Long, List<ExamRecord>> examsByUser = exams.stream().collect(Collectors.groupingBy(ExamRecord::getUserId));

        List<StudentLearnVO> list = new ArrayList<>();
        for (User u : users) {
            List<StudyRecord> rs = recordsByUser.getOrDefault(u.getId(), List.of());
            int totalAnswered = rs.size();
            int totalCorrect = (int) rs.stream().filter(r -> r.getIsCorrect() != null && r.getIsCorrect() == 1).count();
            List<ExamRecord> es = examsByUser.getOrDefault(u.getId(), List.of());
            BigDecimal avgExam = averageScore(es);
            LocalDateTime lastStudy = rs.stream().map(StudyRecord::getCreateTime).filter(t -> t != null)
                    .max(Comparator.naturalOrder()).orElse(null);
            list.add(new StudentLearnVO(u.getId(), u.getUsername(), u.getNickname(), u.getStatus(), u.getTargetMajor(),
                    u.getExamDate(), totalAnswered, totalCorrect, SmartService.pct(totalCorrect, totalAnswered),
                    es.size(), avgExam, wrongByUser.getOrDefault(u.getId(), 0L).intValue(), lastStudy, u.getCreateTime()));
        }
        return list;
    }

    // ------------------------------------------------------------------ 全平台模考记录（只读）

    public PageResult<TeacherExamVO> pageExams(int page, int size, Long subjectId, String keyword) {
        LambdaQueryWrapper<ExamRecord> wrapper = new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getStatus, 1)
                .eq(subjectId != null, ExamRecord::getSubjectId, subjectId)
                .orderByDesc(ExamRecord::getStartTime);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            List<User> matched = userMapper.selectList(new LambdaQueryWrapper<User>()
                    .eq(User::getRole, "student")
                    .and(w -> w.like(User::getUsername, kw).or().like(User::getNickname, kw)));
            if (matched.isEmpty()) {
                return new PageResult<>(0, 0, page, size, List.of());
            }
            wrapper.in(ExamRecord::getUserId, matched.stream().map(User::getId).toList());
        }
        Page<ExamRecord> p = examRecordMapper.selectPage(new Page<>(page, size), wrapper);
        List<Long> userIds = p.getRecords().stream().map(ExamRecord::getUserId).distinct().toList();
        Map<Long, User> users = userIds.isEmpty() ? Map.of() : userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, Subject> subjects = metaService.subjectMap();
        List<TeacherExamVO> list = p.getRecords().stream().map(e -> {
            User u = users.get(e.getUserId());
            Subject s = e.getSubjectId() == null ? null : subjects.get(e.getSubjectId());
            String studentName = u == null ? "未知学生" : (u.getNickname() == null || u.getNickname().isBlank() ? u.getUsername() : u.getNickname());
            return new TeacherExamVO(e.getId(), e.getUserId(), studentName, u == null ? "" : u.getUsername(),
                    s == null ? "综合" : s.getName(), e.getTitle(), e.getTotalCount(), e.getCorrectCount(),
                    e.getTotalScore(), e.getScore(), e.getUsedSec(), e.getDurationMin(), e.getStartTime(), e.getSubmitTime());
        }).toList();
        return PageResult.of(p, list);
    }
}
