package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.example.prep_exam_system_backend.common.AnswerGrader;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.ScoreUtil;
import com.example.prep_exam_system_backend.dto.PracticeDtos.AnswerResultVO;
import com.example.prep_exam_system_backend.dto.PracticeDtos.AnswerSubmitRequest;
import com.example.prep_exam_system_backend.dto.PracticeDtos.QuestionVO;
import com.example.prep_exam_system_backend.entity.KnowledgeMastery;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.StudyRecord;
import com.example.prep_exam_system_backend.entity.WrongQuestion;
import com.example.prep_exam_system_backend.mapper.KnowledgeMasteryMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.StudyRecordMapper;
import com.example.prep_exam_system_backend.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * 刷题练习与答题记录服务：组题、判分、错题本、知识点掌握度联动更新。
 */
@Service
@RequiredArgsConstructor
public class PracticeService {

    private static final Set<String> PRACTICE_MODES = Set.of("chapter", "random", "smart", "review");

    private final QuestionMapper questionMapper;
    private final StudyRecordMapper studyRecordMapper;
    private final WrongQuestionMapper wrongQuestionMapper;
    private final KnowledgeMasteryMapper knowledgeMasteryMapper;
    private final SmartService smartService;
    private final QuestionSupport questionSupport;
    private final CategoryService categoryService;

    /** 按练习模式获取题目（不含答案与解析） */
    public List<QuestionVO> practiceQuestions(Long userId, Long subjectId, Long chapterId, Long kpId, String mode, Integer count) {
        String m = mode == null || mode.isBlank() ? "chapter" : mode.trim().toLowerCase();
        if (!PRACTICE_MODES.contains(m)) {
            throw new BusinessException("不支持的练习模式：" + mode);
        }
        // 大类限制：学生只能练习本报考大类对应的科目
        categoryService.checkSubjectAllowed(userId, subjectId);
        Set<Long> allowed = categoryService.allowedSubjectIds(userId);
        int limit = count == null || count < 1 ? 10 : Math.min(count, 50);
        List<Question> questions;
        if ("smart".equals(m)) {
            questions = smartService.pickSmartQuestions(userId, subjectId, limit);
        } else if ("review".equals(m)) {
            questions = reviewQuestions(userId, subjectId, limit);
        } else {
            List<Question> candidates = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                    .eq(Question::getStatus, 1)
                    .eq(subjectId != null, Question::getSubjectId, subjectId)
                    .in(subjectId == null && !allowed.isEmpty(), Question::getSubjectId, allowed)
                    .eq("chapter".equals(m) && chapterId != null, Question::getChapterId, chapterId)
                    .eq("chapter".equals(m) && kpId != null, Question::getKpId, kpId));
            Collections.shuffle(candidates);
            questions = candidates.subList(0, Math.min(limit, candidates.size()));
        }
        return questionSupport.toVOs(questions, userId);
    }

    private List<Question> reviewQuestions(Long userId, Long subjectId, int limit) {
        Set<Long> allowed = categoryService.allowedSubjectIds(userId);
        List<WrongQuestion> wrongs = wrongQuestionMapper.selectList(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getStatus, 0)
                .eq(subjectId != null, WrongQuestion::getSubjectId, subjectId)
                .in(subjectId == null && !allowed.isEmpty(), WrongQuestion::getSubjectId, allowed));
        wrongs.sort(Comparator.comparing(w -> w.getNextReviewTime() == null ? LocalDateTime.MIN : w.getNextReviewTime()));
        List<Question> result = new ArrayList<>();
        for (WrongQuestion w : wrongs) {
            if (result.size() >= limit) {
                break;
            }
            Question q = questionMapper.selectById(w.getQuestionId());
            if (q != null && q.getStatus() != null && q.getStatus() == 1) {
                result.add(q);
            }
        }
        return result;
    }

    @Transactional
    public AnswerResultVO submitAnswer(Long userId, AnswerSubmitRequest req) {
        Question q = questionMapper.selectById(req.questionId());
        if (q == null || q.getStatus() == null || q.getStatus() != 1) {
            throw new BusinessException("题目不存在或已下架");
        }
        // 大类限制：不能提交本大类以外的题目
        categoryService.checkSubjectAllowed(userId, q.getSubjectId());
        String mode = req.mode() == null || !PRACTICE_MODES.contains(req.mode()) ? "chapter" : req.mode();
        int duration = req.durationSec() == null ? 0 : Math.max(0, Math.min(req.durationSec(), 3600));
        return gradeAndRecord(userId, q, req.userAnswer(), duration, mode, true);
    }

    /**
     * 判分并记录（练习与考试共用）
     */
    @Transactional
    public AnswerResultVO gradeAndRecord(Long userId, Question q, String rawAnswer, int durationSec, String mode, boolean addLeaderboard) {
        String userAnswer = rawAnswer == null ? "" : rawAnswer.trim();
        if (userAnswer.length() > 500) {
            userAnswer = userAnswer.substring(0, 500);
        }
        boolean correct = AnswerGrader.isCorrect(q.getQuestionType(), q.getAnswer(), userAnswer);
        LocalDateTime now = LocalDateTime.now();

        StudyRecord record = new StudyRecord();
        record.setUserId(userId);
        record.setQuestionId(q.getId());
        record.setSubjectId(q.getSubjectId());
        record.setChapterId(q.getChapterId());
        record.setKpId(q.getKpId());
        record.setUserAnswer(userAnswer);
        record.setIsCorrect(correct ? 1 : 0);
        record.setDurationSec(Math.max(0, Math.min(durationSec, 3600)));
        record.setAnswerMode(mode);
        record.setCreateTime(now);
        studyRecordMapper.insert(record);

        int wrongCount = updateWrongBook(userId, q, correct, now);
        updateMastery(userId, q, correct, now);
        if (addLeaderboard) {
            smartService.addPoints(userId, correct);
        }
        smartService.evictUserCache(userId);

        String message = correct ? "回答正确，继续保持！" : "回答错误，已加入错题本，可在错题本「今日待复习」中重练";
        return new AnswerResultVO(q.getId(), correct, q.getAnswer(), q.getAnalysis(), !correct, wrongCount, message);
    }

    /** 错题本与间隔复习更新：答错重置节奏，连续复习答对 3 次自动标记已掌握 */
    private int updateWrongBook(Long userId, Question q, boolean correct, LocalDateTime now) {
        WrongQuestion w = wrongQuestionMapper.selectOne(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getQuestionId, q.getId()));
        if (!correct) {
            if (w == null) {
                w = new WrongQuestion();
                w.setUserId(userId);
                w.setQuestionId(q.getId());
                w.setSubjectId(q.getSubjectId());
                w.setKpId(q.getKpId());
                w.setWrongCount(1);
                w.setReviewStage(0);
                w.setMastery(0);
                w.setStatus(0);
                w.setLastWrongTime(now);
                w.setNextReviewTime(now);
                w.setCreateTime(now);
                w.setUpdateTime(now);
                wrongQuestionMapper.insert(w);
            } else {
                w.setWrongCount((w.getWrongCount() == null ? 0 : w.getWrongCount()) + 1);
                w.setReviewStage(0);
                w.setMastery(0);
                w.setStatus(0);
                w.setLastWrongTime(now);
                w.setNextReviewTime(now);
                w.setUpdateTime(now);
                wrongQuestionMapper.updateById(w);
            }
            return w.getWrongCount();
        }
        if (w != null && w.getStatus() != null && w.getStatus() == 0) {
            int mastery = Math.min(3, (w.getMastery() == null ? 0 : w.getMastery()) + 1);
            int stage = (w.getReviewStage() == null ? 0 : w.getReviewStage()) + 1;
            w.setMastery(mastery);
            w.setReviewStage(stage);
            w.setStatus(mastery >= 3 ? 1 : 0);
            int[] days = {1, 2, 4, 7, 15, 30};
            w.setNextReviewTime(now.plusDays(days[Math.min(stage, days.length - 1)]));
            w.setUpdateTime(now);
            wrongQuestionMapper.updateById(w);
        }
        return w == null || w.getWrongCount() == null ? 0 : w.getWrongCount();
    }

    /** 知识点掌握度 = 正确率 * 70 + 题目覆盖率 * 30 */
    private void updateMastery(Long userId, Question q, boolean correct, LocalDateTime now) {
        if (q.getKpId() == null) {
            return;
        }
        KnowledgeMastery m = knowledgeMasteryMapper.selectOne(new LambdaQueryWrapper<KnowledgeMastery>()
                .eq(KnowledgeMastery::getUserId, userId).eq(KnowledgeMastery::getKpId, q.getKpId()));
        if (m == null) {
            m = new KnowledgeMastery();
            m.setUserId(userId);
            m.setKpId(q.getKpId());
            m.setSubjectId(q.getSubjectId());
            m.setTotalCount(1);
            m.setCorrectCount(correct ? 1 : 0);
            m.setCreateTime(now);
            m.setUpdateTime(now);
            m.setMasteryScore(computeMastery(userId, q.getKpId(), 1, correct ? 1 : 0));
            knowledgeMasteryMapper.insert(m);
        } else {
            int total = (m.getTotalCount() == null ? 0 : m.getTotalCount()) + 1;
            int correctCount = (m.getCorrectCount() == null ? 0 : m.getCorrectCount()) + (correct ? 1 : 0);
            m.setTotalCount(total);
            m.setCorrectCount(correctCount);
            m.setMasteryScore(computeMastery(userId, q.getKpId(), total, correctCount));
            m.setUpdateTime(now);
            knowledgeMasteryMapper.updateById(m);
        }
    }

    private BigDecimal computeMastery(Long userId, Long kpId, int total, int correct) {
        double accuracy = total > 0 ? correct / (double) total : 0;
        List<Object> distinct = studyRecordMapper.selectObjs(new QueryWrapper<StudyRecord>()
                .select("DISTINCT question_id").eq("user_id", userId).eq("kp_id", kpId));
        Long kpTotal = questionMapper.selectCount(new LambdaQueryWrapper<Question>()
                .eq(Question::getKpId, kpId).eq(Question::getStatus, 1));
        double coverage = kpTotal == null || kpTotal == 0 ? 0 : Math.min(1.0, distinct.size() / (double) kpTotal);
        return ScoreUtil.round1(accuracy * 70 + coverage * 30);
    }
}
