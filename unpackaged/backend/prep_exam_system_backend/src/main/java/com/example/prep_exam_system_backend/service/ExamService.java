package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.prep_exam_system_backend.common.AnswerGrader;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.ScoreUtil;
import com.example.prep_exam_system_backend.dto.ExamDtos.AnswerItem;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamHistoryVO;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamPaperVO;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamResultVO;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamStartRequest;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamSubmitRequest;
import com.example.prep_exam_system_backend.dto.ExamDtos.PaperVO;
import com.example.prep_exam_system_backend.dto.ExamDtos.QuestionReviewVO;
import com.example.prep_exam_system_backend.entity.ExamAnswer;
import com.example.prep_exam_system_backend.entity.ExamPaper;
import com.example.prep_exam_system_backend.entity.ExamPaperQuestion;
import com.example.prep_exam_system_backend.entity.ExamRecord;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.Subject;
import com.example.prep_exam_system_backend.mapper.ExamAnswerMapper;
import com.example.prep_exam_system_backend.mapper.ExamPaperMapper;
import com.example.prep_exam_system_backend.mapper.ExamPaperQuestionMapper;
import com.example.prep_exam_system_backend.mapper.ExamRecordMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.SubjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 模拟考试服务：组卷、限时作答、交卷判分、成绩与明细查询。
 */
@Service
@RequiredArgsConstructor
public class ExamService {

    private final ExamRecordMapper examRecordMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final ExamPaperMapper examPaperMapper;
    private final ExamPaperQuestionMapper examPaperQuestionMapper;
    private final QuestionMapper questionMapper;
    private final SubjectMapper subjectMapper;
    private final QuestionSupport questionSupport;
    private final PracticeService practiceService;
    private final SmartService smartService;
    private final AuditLogService auditLogService;
    private final CategoryService categoryService;

    @Transactional
    public ExamPaperVO start(Long userId, ExamStartRequest req) {
        Subject subject = subjectMapper.selectById(req.subjectId());
        if (subject == null) {
            throw new BusinessException("考试科目不存在");
        }
        // 大类限制：只能参加本报考大类科目的模拟考试
        categoryService.checkSubjectAllowed(userId, req.subjectId());
        int count = req.count();
        List<Question> candidates = new ArrayList<>(questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .eq(Question::getStatus, 1).eq(Question::getSubjectId, req.subjectId())));
        if (candidates.size() < count) {
            throw new BusinessException("「" + subject.getName() + "」题库当前仅有 " + candidates.size() + " 道题，请减少题目数量");
        }
        Collections.shuffle(candidates);
        List<Question> picked = candidates.subList(0, count);

        LocalDateTime now = LocalDateTime.now();
        ExamRecord exam = new ExamRecord();
        exam.setUserId(userId);
        exam.setSubjectId(req.subjectId());
        exam.setTitle(req.title() == null || req.title().isBlank() ? subject.getName() + " · 模拟考试" : req.title().trim());
        exam.setTotalCount(count);
        exam.setCorrectCount(0);
        exam.setTotalScore(BigDecimal.valueOf(100.0));
        exam.setScore(BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
        exam.setDurationMin(req.durationMin());
        exam.setUsedSec(0);
        exam.setStatus(0);
        exam.setStartTime(now);
        exam.setCreateTime(now);
        examRecordMapper.insert(exam);

        int order = 1;
        for (Question q : picked) {
            ExamAnswer ea = new ExamAnswer();
            ea.setExamId(exam.getId());
            ea.setUserId(userId);
            ea.setQuestionId(q.getId());
            ea.setOrderNo(order++);
            ea.setCreateTime(now);
            examAnswerMapper.insert(ea);
        }
        LocalDateTime endTime = now.plusMinutes(req.durationMin());
        return new ExamPaperVO(exam.getId(), exam.getTitle(), count, req.durationMin(), 100, now, endTime,
                questionSupport.toVOs(picked, userId));
    }

    /** 套卷列表：可按科目筛选（只返回上架套卷）；学生只返回本报考大类科目的套卷 */
    public List<PaperVO> listPapers(Long userId, Long subjectId) {
        categoryService.checkSubjectAllowed(userId, subjectId);
        java.util.Set<Long> allowed = categoryService.allowedSubjectIds(userId);
        List<ExamPaper> papers = examPaperMapper.selectList(new LambdaQueryWrapper<ExamPaper>()
                .eq(ExamPaper::getStatus, 1)
                .eq(subjectId != null, ExamPaper::getSubjectId, subjectId)
                .in(subjectId == null && !allowed.isEmpty(), ExamPaper::getSubjectId, allowed)
                .orderByAsc(ExamPaper::getSubjectId).orderByAsc(ExamPaper::getSortNo).orderByAsc(ExamPaper::getId));
        Map<Long, Subject> subjectMap = new HashMap<>();
        for (Subject sub : subjectMapper.selectList(null)) {
            subjectMap.put(sub.getId(), sub);
        }
        List<PaperVO> list = new ArrayList<>();
        for (ExamPaper p : papers) {
            Subject sub = subjectMap.get(p.getSubjectId());
            list.add(new PaperVO(p.getId(), p.getTitle(), p.getSubjectId(), sub == null ? "" : sub.getName(),
                    p.getPaperType(), p.getDurationMin(), p.getTotalScore() == null ? 100 : p.getTotalScore().intValue(),
                    p.getQuestionCount(), p.getDescription()));
        }
        return list;
    }

    /** 按固定套卷开始考试：题目顺序与每题分值取自套卷明细 */
    @Transactional
    public ExamPaperVO startPaper(Long userId, Long paperId) {
        ExamPaper p = paperId == null ? null : examPaperMapper.selectById(paperId);
        if (p == null || p.getStatus() == null || p.getStatus() != 1) {
            throw new BusinessException("套卷不存在或已下架");
        }
        categoryService.checkSubjectAllowed(userId, p.getSubjectId());
        List<ExamPaperQuestion> pqs = examPaperQuestionMapper.selectList(new LambdaQueryWrapper<ExamPaperQuestion>()
                .eq(ExamPaperQuestion::getPaperId, paperId).orderByAsc(ExamPaperQuestion::getOrderNo));
        if (pqs.isEmpty()) {
            throw new BusinessException("该套卷暂无题目");
        }
        List<Long> qids = pqs.stream().map(ExamPaperQuestion::getQuestionId).toList();
        Map<Long, Question> qmap = new HashMap<>();
        for (Question q : questionMapper.selectBatchIds(qids)) {
            qmap.put(q.getId(), q);
        }
        LocalDateTime now = LocalDateTime.now();
        ExamRecord exam = new ExamRecord();
        exam.setUserId(userId);
        exam.setSubjectId(p.getSubjectId());
        exam.setPaperId(p.getId());
        exam.setTitle(p.getTitle());
        exam.setTotalCount(pqs.size());
        exam.setCorrectCount(0);
        exam.setTotalScore(p.getTotalScore() == null ? BigDecimal.valueOf(100.0) : p.getTotalScore());
        exam.setScore(BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP));
        exam.setDurationMin(p.getDurationMin() == null ? 60 : p.getDurationMin());
        exam.setUsedSec(0);
        exam.setStatus(0);
        exam.setStartTime(now);
        exam.setCreateTime(now);
        examRecordMapper.insert(exam);

        List<Question> ordered = new ArrayList<>();
        int order = 1;
        for (ExamPaperQuestion pq : pqs) {
            Question q = qmap.get(pq.getQuestionId());
            if (q == null) {
                continue;
            }
            ExamAnswer ea = new ExamAnswer();
            ea.setExamId(exam.getId());
            ea.setUserId(userId);
            ea.setQuestionId(q.getId());
            ea.setOrderNo(order++);
            ea.setCreateTime(now);
            examAnswerMapper.insert(ea);
            ordered.add(q);
        }
        LocalDateTime endTime = now.plusMinutes(exam.getDurationMin());
        return new ExamPaperVO(exam.getId(), exam.getTitle(), ordered.size(), exam.getDurationMin(),
                exam.getTotalScore().intValue(), now, endTime, questionSupport.toVOs(ordered, userId));
    }

    @Transactional
    public ExamResultVO submit(Long userId, Long examId, ExamSubmitRequest req) {
        ExamRecord exam = examRecordMapper.selectById(examId);
        if (exam == null || !exam.getUserId().equals(userId)) {
            throw new BusinessException("考试记录不存在");
        }
        if (exam.getStatus() != null && exam.getStatus() == 1) {
            throw new BusinessException("该试卷已交卷，请勿重复提交");
        }
        List<ExamAnswer> rows = examAnswerMapper.selectList(new LambdaQueryWrapper<ExamAnswer>()
                .eq(ExamAnswer::getExamId, examId).orderByAsc(ExamAnswer::getOrderNo));
        Map<Long, String> answerMap = new HashMap<>();
        if (req.answers() != null) {
            for (AnswerItem item : req.answers()) {
                answerMap.put(item.questionId(), item.userAnswer() == null ? "" : item.userAnswer().trim());
            }
        }
        LocalDateTime now = LocalDateTime.now();
        long elapsed = exam.getStartTime() == null ? 0 : Duration.between(exam.getStartTime(), now).getSeconds();
        int maxSec = (exam.getDurationMin() == null ? 60 : exam.getDurationMin()) * 60;
        int usedSec = (int) Math.max(0, Math.min(elapsed, maxSec));
        int total = rows.size();
        BigDecimal fullScore = exam.getTotalScore() == null ? BigDecimal.valueOf(100.0) : exam.getTotalScore();
        // 套卷按明细中的每题分值计分；自定义组卷按满分均分
        Map<Long, BigDecimal> paperScores = new HashMap<>();
        if (exam.getPaperId() != null) {
            for (ExamPaperQuestion pq : examPaperQuestionMapper.selectList(new LambdaQueryWrapper<ExamPaperQuestion>()
                    .eq(ExamPaperQuestion::getPaperId, exam.getPaperId()))) {
                if (pq.getQuestionId() != null && pq.getScore() != null) {
                    paperScores.put(pq.getQuestionId(), pq.getScore());
                }
            }
        }
        BigDecimal perScore = total == 0 ? BigDecimal.ZERO
                : fullScore.divide(BigDecimal.valueOf(total), 6, RoundingMode.HALF_UP);
        BigDecimal totalEarned = BigDecimal.ZERO;
        int correctCount = 0;
        int perDuration = total == 0 ? 0 : usedSec / total;

        List<QuestionReviewVO> details = new ArrayList<>();
        for (ExamAnswer row : rows) {
            Question q = questionMapper.selectById(row.getQuestionId());
            if (q == null) {
                continue;
            }
            String userAnswer = answerMap.get(q.getId());
            if (userAnswer == null) {
                userAnswer = "";
            }
            boolean correct = AnswerGrader.isCorrect(q.getQuestionType(), q.getAnswer(), userAnswer);
            BigDecimal qScore = paperScores.getOrDefault(q.getId(), perScore).setScale(1, RoundingMode.HALF_UP);
            BigDecimal earned = correct ? qScore : BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP);
            row.setUserAnswer(userAnswer);
            row.setIsCorrect(correct ? 1 : 0);
            row.setScore(earned);
            examAnswerMapper.updateById(row);

            if (correct) {
                correctCount++;
            }
            totalEarned = totalEarned.add(earned);
            smartService.addPoints(userId, correct);
            // 复用练习逻辑：写入答题记录、错题本与知识点掌握度（不重复加排行榜积分）
            practiceService.gradeAndRecord(userId, q, userAnswer, perDuration, "exam", false);
            details.add(new QuestionReviewVO(q.getId(), row.getOrderNo(), q.getQuestionType(), q.getDifficulty(), q.getStem(),
                    questionSupport.parseOptions(q), userAnswer, q.getAnswer(), correct, ScoreUtil.round1(earned.doubleValue()),
                    q.getAnalysis(), questionSupport.kpName(q.getKpId())));
        }
        BigDecimal finalScore = ScoreUtil.round1(totalEarned.doubleValue());
        exam.setCorrectCount(correctCount);
        exam.setScore(finalScore);
        exam.setUsedSec(usedSec);
        exam.setStatus(1);
        exam.setSubmitTime(now);
        examRecordMapper.updateById(exam);
        smartService.evictUserCache(userId);
        auditLogService.record("exam", "submit", String.valueOf(examId), "得分 " + finalScore + "，答对 " + correctCount + "/" + total);
        return new ExamResultVO(exam.getId(), exam.getTitle(), questionSupport.subjectName(exam.getSubjectId()), fullScore.intValue(),
                finalScore, correctCount, total, usedSec, exam.getDurationMin(), exam.getStartTime(), now, details);
    }

    public PageResult<ExamHistoryVO> history(Long userId, int page, int size) {
        Page<ExamRecord> p = examRecordMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<ExamRecord>().eq(ExamRecord::getUserId, userId)
                        .orderByDesc(ExamRecord::getStartTime));
        List<ExamHistoryVO> list = p.getRecords().stream()
                .map(e -> new ExamHistoryVO(e.getId(), e.getTitle(), questionSupport.subjectName(e.getSubjectId()),
                        e.getTotalScore() == null ? 100 : e.getTotalScore().intValue(), e.getScore(), e.getCorrectCount(), e.getTotalCount(), e.getDurationMin(),
                        e.getUsedSec(), e.getStatus(), e.getStartTime(), e.getSubmitTime()))
                .toList();
        return PageResult.of(p, list);
    }

    public ExamResultVO detail(Long userId, Long examId) {
        ExamRecord exam = examRecordMapper.selectById(examId);
        if (exam == null || !exam.getUserId().equals(userId)) {
            throw new BusinessException("考试记录不存在");
        }
        if (exam.getStatus() == null || exam.getStatus() != 1) {
            throw new BusinessException("考试尚未交卷，暂无成绩明细");
        }
        List<ExamAnswer> rows = examAnswerMapper.selectList(new LambdaQueryWrapper<ExamAnswer>()
                .eq(ExamAnswer::getExamId, examId).orderByAsc(ExamAnswer::getOrderNo));
        List<QuestionReviewVO> details = new ArrayList<>();
        for (ExamAnswer row : rows) {
            Question q = questionMapper.selectById(row.getQuestionId());
            if (q == null) {
                continue;
            }
            String userAnswer = row.getUserAnswer() == null ? "" : row.getUserAnswer();
            boolean correct = AnswerGrader.isCorrect(q.getQuestionType(), q.getAnswer(), userAnswer);
            details.add(new QuestionReviewVO(q.getId(), row.getOrderNo(), q.getQuestionType(), q.getDifficulty(), q.getStem(),
                    questionSupport.parseOptions(q), userAnswer, q.getAnswer(), correct,
                    row.getScore() == null ? BigDecimal.ZERO : row.getScore(), q.getAnalysis(),
                    questionSupport.kpName(q.getKpId())));
        }
        return new ExamResultVO(exam.getId(), exam.getTitle(), questionSupport.subjectName(exam.getSubjectId()),
                exam.getTotalScore() == null ? 100 : exam.getTotalScore().intValue(), exam.getScore(),
                exam.getCorrectCount(), exam.getTotalCount(), exam.getUsedSec(), exam.getDurationMin(),
                exam.getStartTime(), exam.getSubmitTime(), details);
    }
}
