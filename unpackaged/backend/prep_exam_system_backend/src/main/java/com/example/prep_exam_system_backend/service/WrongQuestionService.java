package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.dto.WrongDtos.WrongQuestionVO;
import com.example.prep_exam_system_backend.entity.Favorite;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.WrongQuestion;
import com.example.prep_exam_system_backend.mapper.FavoriteMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import com.example.prep_exam_system_backend.mapper.WrongQuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class WrongQuestionService {

    private final WrongQuestionMapper wrongQuestionMapper;
    private final QuestionMapper questionMapper;
    private final FavoriteMapper favoriteMapper;
    private final QuestionSupport questionSupport;
    private final SmartService smartService;

    public PageResult<WrongQuestionVO> list(Long userId, int page, int size, Long subjectId, Integer status) {
        Page<WrongQuestion> p = wrongQuestionMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<WrongQuestion>()
                        .eq(WrongQuestion::getUserId, userId)
                        .eq(subjectId != null, WrongQuestion::getSubjectId, subjectId)
                        .eq(status != null, WrongQuestion::getStatus, status)
                        .orderByDesc(WrongQuestion::getLastWrongTime));
        List<WrongQuestion> rows = p.getRecords();
        if (rows.isEmpty()) {
            return PageResult.of(p, List.of());
        }
        return PageResult.of(p, toVOs(userId, rows));
    }

    /** 今日待复习：到期（next_review_time <= now 或为空）且未掌握的错题 */
    public List<WrongQuestionVO> due(Long userId, int limit) {
        int size = Math.max(1, Math.min(limit, 50));
        Page<WrongQuestion> p = new Page<>(1, size);
        List<WrongQuestion> rows = wrongQuestionMapper.selectPage(p,
                new LambdaQueryWrapper<WrongQuestion>()
                        .eq(WrongQuestion::getUserId, userId)
                        .eq(WrongQuestion::getStatus, 0)
                        .and(w -> w.isNull(WrongQuestion::getNextReviewTime)
                                .or().le(WrongQuestion::getNextReviewTime, LocalDateTime.now()))
                        .orderByAsc(WrongQuestion::getNextReviewTime)).getRecords();
        if (rows.isEmpty()) return List.of();
        return toVOs(userId, rows);
    }

    private List<WrongQuestionVO> toVOs(Long userId, List<WrongQuestion> rows) {
        List<Long> qids = rows.stream().map(WrongQuestion::getQuestionId).toList();
        Map<Long, Question> qMap = questionMapper.selectBatchIds(qids).stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        Set<Long> favorites = new HashSet<>(favoriteMapper.selectList(new LambdaQueryWrapper<Favorite>()
                        .eq(Favorite::getUserId, userId).in(Favorite::getQuestionId, qids))
                .stream().map(Favorite::getQuestionId).toList());

        List<WrongQuestionVO> list = new ArrayList<>();
        for (WrongQuestion w : rows) {
            Question q = qMap.get(w.getQuestionId());
            if (q == null) {
                continue;
            }
            list.add(new WrongQuestionVO(q.getId(), q.getQuestionType(), q.getDifficulty(), q.getStem(),
                    questionSupport.parseOptions(q), q.getAnswer(), q.getAnalysis(),
                    questionSupport.subjectName(q.getSubjectId()), questionSupport.kpName(q.getKpId()),
                    w.getWrongCount(), w.getMastery(), w.getStatus(), favorites.contains(q.getId()),
                    w.getLastWrongTime(), w.getNextReviewTime()));
        }
        return list;
    }

    public void markMastered(Long userId, Long questionId) {
        WrongQuestion w = requireOwn(userId, questionId);
        w.setStatus(1);
        w.setMastery(3);
        w.setNextReviewTime(LocalDateTime.now().plusDays(30));
        w.setUpdateTime(LocalDateTime.now());
        wrongQuestionMapper.updateById(w);
        smartService.evictUserCache(userId);
    }

    public void remove(Long userId, Long questionId) {
        requireOwn(userId, questionId);
        wrongQuestionMapper.delete(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getQuestionId, questionId));
        smartService.evictUserCache(userId);
    }

    private WrongQuestion requireOwn(Long userId, Long questionId) {
        WrongQuestion w = wrongQuestionMapper.selectOne(new LambdaQueryWrapper<WrongQuestion>()
                .eq(WrongQuestion::getUserId, userId).eq(WrongQuestion::getQuestionId, questionId));
        if (w == null) {
            throw new BusinessException("错题记录不存在");
        }
        return w;
    }
}
