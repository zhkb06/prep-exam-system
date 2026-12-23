package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.prep_exam_system_backend.common.AnswerGrader;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AnswerItem;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentCreateRequest;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentDetailVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentResultVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentSubmitRequest;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.StudentAssignmentVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.SubmissionVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.TeacherAssignmentVO;
import com.example.prep_exam_system_backend.entity.Assignment;
import com.example.prep_exam_system_backend.entity.AssignmentSubmission;
import com.example.prep_exam_system_backend.entity.ExamPaper;
import com.example.prep_exam_system_backend.entity.ExamPaperQuestion;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.TeachingClass;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.AssignmentMapper;
import com.example.prep_exam_system_backend.mapper.AssignmentSubmissionMapper;
import com.example.prep_exam_system_backend.mapper.ExamPaperMapper;
import com.example.prep_exam_system_backend.mapper.ExamPaperQuestionMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.TeachingClassMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 作业：教师按班级布置（固定套卷或章节抽题），学生提交后自动判分并统计。
 */
@Service
@RequiredArgsConstructor
public class AssignmentService {

    private final AssignmentMapper assignmentMapper;
    private final AssignmentSubmissionMapper submissionMapper;
    private final TeachingClassMapper teachingClassMapper;
    private final UserMapper userMapper;
    private final QuestionMapper questionMapper;
    private final ExamPaperMapper examPaperMapper;
    private final ExamPaperQuestionMapper examPaperQuestionMapper;
    private final QuestionSupport questionSupport;
    private final ClassService classService;
    private final AuditLogService auditLogService;

    // ------------------------------------------------------------------ 教师端

    @Transactional
    public TeacherAssignmentVO create(Long teacherId, AssignmentCreateRequest req) {
        TeachingClass c = teachingClassMapper.selectById(req.classId());
        if (c == null) throw new BusinessException("班级不存在");
        if (!Objects.equals(c.getTeacherId(), teacherId)) {
            throw new BusinessException(403, "只能给本人的班级布置作业");
        }
        List<Question> picked = new ArrayList<>();
        BigDecimal totalScore;
        Long subjectId = req.subjectId();
        Long paperId = null;
        if (req.paperId() != null) {
            ExamPaper paper = examPaperMapper.selectById(req.paperId());
            if (paper == null || paper.getStatus() == null || paper.getStatus() != 1) {
                throw new BusinessException("套卷不存在或已下架");
            }
            List<ExamPaperQuestion> pqs = examPaperQuestionMapper.selectList(new LambdaQueryWrapper<ExamPaperQuestion>()
                    .eq(ExamPaperQuestion::getPaperId, paper.getId()).orderByAsc(ExamPaperQuestion::getOrderNo));
            List<Long> qids = pqs.stream().map(ExamPaperQuestion::getQuestionId).toList();
            if (!qids.isEmpty()) {
                Map<Long, Question> qm = questionMapper.selectBatchIds(qids).stream()
                        .collect(Collectors.toMap(Question::getId, q -> q));
                for (Long qid : qids) {
                    Question q = qm.get(qid);
                    if (q != null && q.getStatus() != null && q.getStatus() == 1) picked.add(q);
                }
            }
            totalScore = paper.getTotalScore() == null ? BigDecimal.valueOf(100) : paper.getTotalScore();
            paperId = paper.getId();
            if (subjectId == null) subjectId = paper.getSubjectId();
        } else {
            int count = req.count() == null ? 10 : req.count();
            List<Question> all = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                    .eq(Question::getStatus, 1)
                    .eq(subjectId != null, Question::getSubjectId, subjectId)
                    .eq(req.chapterId() != null, Question::getChapterId, req.chapterId())
                    .orderByAsc(Question::getId));
            if (all.isEmpty()) throw new BusinessException("所选范围暂无可用题目");
            // 均匀抽样，保证覆盖不同章节
            int stride = Math.max(1, all.size() / count);
            for (int i = 0; i < all.size() && picked.size() < count; i += stride) {
                picked.add(all.get(i));
            }
            for (int i = 0; i < all.size() && picked.size() < count; i++) {
                if (!picked.contains(all.get(i))) picked.add(all.get(i));
            }
            totalScore = BigDecimal.valueOf(100);
        }
        if (picked.isEmpty()) throw new BusinessException("没有可用题目");

        Assignment a = new Assignment();
        a.setClassId(req.classId());
        a.setTeacherId(teacherId);
        a.setTitle(req.title().trim());
        a.setDescription(req.description() == null ? null : req.description().trim());
        a.setSubjectId(subjectId);
        a.setPaperId(paperId);
        a.setQuestionIds(picked.stream().map(q -> String.valueOf(q.getId())).collect(Collectors.joining(",")));
        a.setTotalCount(picked.size());
        a.setTotalScore(totalScore);
        a.setDueTime(req.dueTime());
        a.setStatus(1);
        LocalDateTime now = LocalDateTime.now();
        a.setCreateTime(now);
        a.setUpdateTime(now);
        assignmentMapper.insert(a);
        auditLogService.record("assignment", "publish", String.valueOf(a.getId()), a.getTitle());
        return toTeacherVO(a, List.of());
    }

    public List<TeacherAssignmentVO> listForTeacher(Long teacherId, Long classId) {
        List<Assignment> list = assignmentMapper.selectList(new LambdaQueryWrapper<Assignment>()
                .eq(Assignment::getTeacherId, teacherId)
                .eq(classId != null, Assignment::getClassId, classId)
                .orderByDesc(Assignment::getCreateTime));
        return toTeacherVOs(list);
    }

    private List<TeacherAssignmentVO> toTeacherVOs(List<Assignment> list) {
        if (list.isEmpty()) return List.of();
        List<Long> classIds = list.stream().map(Assignment::getClassId).distinct().toList();
        Map<Long, TeachingClass> classes = new HashMap<>();
        for (TeachingClass c : teachingClassMapper.selectBatchIds(classIds)) classes.put(c.getId(), c);
        List<Long> aids = list.stream().map(Assignment::getId).toList();
        List<AssignmentSubmission> subs = submissionMapper.selectList(new LambdaQueryWrapper<AssignmentSubmission>()
                .in(AssignmentSubmission::getAssignmentId, aids));
        Map<Long, List<AssignmentSubmission>> subsByAid = subs.stream().collect(Collectors.groupingBy(AssignmentSubmission::getAssignmentId));
        Map<Long, Integer> studentCount = new HashMap<>();
        for (User u : userMapper.selectList(new LambdaQueryWrapper<User>().eq(User::getRole, "student").in(User::getClassId, classIds))) {
            if (u.getClassId() != null) studentCount.merge(u.getClassId(), 1, Integer::sum);
        }
        List<TeacherAssignmentVO> vos = new ArrayList<>();
        for (Assignment a : list) {
            TeachingClass c = classes.get(a.getClassId());
            List<AssignmentSubmission> ss = subsByAid.getOrDefault(a.getId(), List.of());
            BigDecimal avg = ss.isEmpty() ? BigDecimal.ZERO.setScale(1)
                    : ss.stream().map(s -> s.getScore() == null ? BigDecimal.ZERO : s.getScore())
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(ss.size()), 1, RoundingMode.HALF_UP);
            int status = a.getStatus() != null && a.getStatus() == 1 ? 1 : 0;
            vos.add(new TeacherAssignmentVO(a.getId(), a.getTitle(), a.getDescription(), a.getClassId(),
                    c == null ? "" : c.getName(), questionSupport.subjectName(a.getSubjectId()),
                    a.getTotalCount() == null ? 0 : a.getTotalCount(),
                    a.getTotalScore() == null ? 0 : a.getTotalScore().intValue(),
                    studentCount.getOrDefault(a.getClassId(), 0), ss.size(), avg,
                    a.getDueTime(), status, a.getCreateTime()));
        }
        return vos;
    }

    private TeacherAssignmentVO toTeacherVO(Assignment a, List<AssignmentSubmission> subs) {
        return toTeacherVOs(List.of(a)).get(0);
    }

    public void delete(Long teacherId, Long id) {
        Assignment a = assignmentMapper.selectById(id);
        if (a == null) throw new BusinessException("作业不存在");
        if (!Objects.equals(a.getTeacherId(), teacherId)) {
            throw new BusinessException(403, "只能删除自己布置的作业");
        }
        submissionMapper.delete(new LambdaQueryWrapper<AssignmentSubmission>().eq(AssignmentSubmission::getAssignmentId, id));
        assignmentMapper.deleteById(id);
        auditLogService.record("assignment", "delete", String.valueOf(id), a.getTitle());
    }

    public List<SubmissionVO> submissions(Long teacherId, Long assignmentId) {
        Assignment a = assignmentMapper.selectById(assignmentId);
        if (a == null) throw new BusinessException("作业不存在");
        if (!Objects.equals(a.getTeacherId(), teacherId)) {
            throw new BusinessException(403, "只能查看自己布置的作业");
        }
        List<AssignmentSubmission> subs = submissionMapper.selectList(new LambdaQueryWrapper<AssignmentSubmission>()
                .eq(AssignmentSubmission::getAssignmentId, assignmentId)
                .orderByDesc(AssignmentSubmission::getSubmitTime));
        if (subs.isEmpty()) return List.of();
        Map<Long, User> users = new HashMap<>();
        for (User u : userMapper.selectBatchIds(subs.stream().map(AssignmentSubmission::getStudentId).distinct().toList())) {
            users.put(u.getId(), u);
        }
        List<SubmissionVO> list = new ArrayList<>();
        for (AssignmentSubmission s : subs) {
            User u = users.get(s.getStudentId());
            String name = u == null ? "未知学生" : (u.getNickname() == null || u.getNickname().isBlank() ? u.getUsername() : u.getNickname());
            list.add(new SubmissionVO(s.getStudentId(), name, u == null ? "" : u.getUsername(),
                    s.getScore(), s.getCorrectCount(), s.getTotalCount(), s.getSubmitTime(), s.getStatus()));
        }
        return list;
    }

    // ------------------------------------------------------------------ 学生端

    public List<StudentAssignmentVO> listForStudent(Long studentId) {
        User u = userMapper.selectById(studentId);
        if (u == null || u.getClassId() == null) return List.of();
        List<Assignment> list = assignmentMapper.selectList(new LambdaQueryWrapper<Assignment>()
                .eq(Assignment::getClassId, u.getClassId())
                .orderByDesc(Assignment::getCreateTime));
        if (list.isEmpty()) return List.of();
        List<Long> aids = list.stream().map(Assignment::getId).toList();
        Map<Long, AssignmentSubmission> subMap = new HashMap<>();
        for (AssignmentSubmission s : submissionMapper.selectList(new LambdaQueryWrapper<AssignmentSubmission>()
                .eq(AssignmentSubmission::getStudentId, studentId).in(AssignmentSubmission::getAssignmentId, aids))) {
            subMap.put(s.getAssignmentId(), s);
        }
        TeachingClass c = teachingClassMapper.selectById(u.getClassId());
        Map<Long, User> teachers = new HashMap<>();
        for (Long tid : list.stream().map(Assignment::getTeacherId).distinct().toList()) {
            User t = userMapper.selectById(tid);
            if (t != null) teachers.put(tid, t);
        }
        LocalDateTime now = LocalDateTime.now();
        List<StudentAssignmentVO> vos = new ArrayList<>();
        for (Assignment a : list) {
            AssignmentSubmission s = subMap.get(a.getId());
            User t = teachers.get(a.getTeacherId());
            String teacherName = t == null ? "班主任" : (t.getNickname() == null || t.getNickname().isBlank() ? t.getUsername() : t.getNickname());
            boolean overdue = a.getDueTime() != null && a.getDueTime().isBefore(now);
            vos.add(new StudentAssignmentVO(a.getId(), a.getTitle(), a.getDescription(), teacherName,
                    questionSupport.subjectName(a.getSubjectId()),
                    a.getTotalCount() == null ? 0 : a.getTotalCount(),
                    a.getTotalScore() == null ? 0 : a.getTotalScore().intValue(),
                    a.getDueTime(), s != null, s == null ? null : s.getScore(),
                    s == null ? null : s.getCorrectCount(), s == null ? null : s.getSubmitTime(), overdue));
        }
        return vos;
    }

    public AssignmentDetailVO detailForStudent(Long studentId, Long assignmentId) {
        User u = userMapper.selectById(studentId);
        Assignment a = assignmentMapper.selectById(assignmentId);
        if (a == null) throw new BusinessException("作业不存在");
        if (u == null || u.getClassId() == null || !Objects.equals(u.getClassId(), a.getClassId())) {
            throw new BusinessException(403, "该作业不属于你的班级");
        }
        List<Question> questions = orderedQuestions(a);
        AssignmentSubmission s = submissionMapper.selectOne(new LambdaQueryWrapper<AssignmentSubmission>()
                .eq(AssignmentSubmission::getAssignmentId, assignmentId).eq(AssignmentSubmission::getStudentId, studentId));
        User t = userMapper.selectById(a.getTeacherId());
        String teacherName = t == null ? "班主任" : (t.getNickname() == null || t.getNickname().isBlank() ? t.getUsername() : t.getNickname());
        boolean overdue = a.getDueTime() != null && a.getDueTime().isBefore(LocalDateTime.now());
        return new AssignmentDetailVO(a.getId(), a.getTitle(), a.getDescription(), teacherName,
                questionSupport.subjectName(a.getSubjectId()),
                a.getTotalCount() == null ? 0 : a.getTotalCount(),
                a.getTotalScore() == null ? 0 : a.getTotalScore().intValue(),
                a.getDueTime(), s != null, s == null ? null : s.getScore(),
                s == null ? null : s.getCorrectCount(), s == null ? null : s.getSubmitTime(), overdue,
                questionSupport.toVOs(questions, studentId));
    }

    @Transactional
    public AssignmentResultVO submit(Long studentId, Long assignmentId, AssignmentSubmitRequest req) {
        User u = userMapper.selectById(studentId);
        Assignment a = assignmentMapper.selectById(assignmentId);
        if (a == null) throw new BusinessException("作业不存在");
        if (u == null || u.getClassId() == null || !Objects.equals(u.getClassId(), a.getClassId())) {
            throw new BusinessException(403, "该作业不属于你的班级");
        }
        if (a.getDueTime() != null && a.getDueTime().isBefore(LocalDateTime.now())) {
            throw new BusinessException("作业已截止，无法提交");
        }
        AssignmentSubmission exists = submissionMapper.selectOne(new LambdaQueryWrapper<AssignmentSubmission>()
                .eq(AssignmentSubmission::getAssignmentId, assignmentId).eq(AssignmentSubmission::getStudentId, studentId));
        if (exists != null) throw new BusinessException("该作业已提交，请查看成绩");

        List<Question> questions = orderedQuestions(a);
        Map<Long, Question> qMap = new HashMap<>();
        for (Question q : questions) qMap.put(q.getId(), q);
        Map<Long, String> answerMap = new HashMap<>();
        for (AnswerItem it : req.answers()) answerMap.put(it.questionId(), it.userAnswer());

        int correctCount = 0;
        StringBuilder detail = new StringBuilder();
        for (Question q : questions) {
            String ans = answerMap.get(q.getId());
            boolean correct = AnswerGrader.isCorrect(q.getQuestionType(), q.getAnswer(), ans);
            if (correct) correctCount++;
            if (detail.length() > 0) detail.append("|");
            detail.append(q.getId()).append(':').append(correct ? 1 : 0).append(':').append(ans == null ? "" : ans.replace("|", "/"));
        }
        BigDecimal totalScore = a.getTotalScore() == null ? BigDecimal.valueOf(100) : a.getTotalScore();
        int total = questions.size();
        BigDecimal per = total == 0 ? BigDecimal.ZERO : totalScore.divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP);
        BigDecimal score = per.multiply(BigDecimal.valueOf(correctCount)).setScale(1, RoundingMode.HALF_UP);

        AssignmentSubmission s = new AssignmentSubmission();
        s.setAssignmentId(assignmentId);
        s.setStudentId(studentId);
        s.setScore(score);
        s.setCorrectCount(correctCount);
        s.setTotalCount(total);
        s.setAnswersJson(detail.toString());
        s.setStatus(1);
        s.setSubmitTime(LocalDateTime.now());
        s.setCreateTime(LocalDateTime.now());
        submissionMapper.insert(s);
        auditLogService.record("assignment", "submit", String.valueOf(assignmentId), a.getTitle());
        return new AssignmentResultVO(score, totalScore.intValue(), correctCount, total, "提交成功");
    }

    private List<Question> orderedQuestions(Assignment a) {
        if (a.getQuestionIds() == null || a.getQuestionIds().isBlank()) return List.of();
        List<Long> ids = Arrays.stream(a.getQuestionIds().split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).map(Long::valueOf).toList();
        Map<Long, Question> qm = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Question q : questionMapper.selectBatchIds(ids)) qm.put(q.getId(), q);
        }
        List<Question> list = new ArrayList<>();
        for (Long id : ids) {
            Question q = qm.get(id);
            if (q != null) list.add(q);
        }
        return list;
    }
}
