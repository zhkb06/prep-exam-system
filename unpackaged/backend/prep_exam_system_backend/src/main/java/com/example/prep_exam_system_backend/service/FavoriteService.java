package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.dto.WrongDtos.FavoriteVO;
import com.example.prep_exam_system_backend.entity.Favorite;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.mapper.FavoriteMapper;
import com.example.prep_exam_system_backend.mapper.QuestionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FavoriteService {

    private final FavoriteMapper favoriteMapper;
    private final QuestionMapper questionMapper;
    private final QuestionSupport questionSupport;
    private final SmartService smartService;

    public PageResult<FavoriteVO> list(Long userId, int page, int size, Long subjectId) {
        Page<Favorite> p = favoriteMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<Favorite>().eq(Favorite::getUserId, userId)
                        .orderByDesc(Favorite::getCreateTime));
        List<Favorite> rows = p.getRecords();
        if (rows.isEmpty()) {
            return PageResult.of(p, List.of());
        }
        List<Long> qids = rows.stream().map(Favorite::getQuestionId).toList();
        Map<Long, Question> qMap = questionMapper.selectBatchIds(qids).stream()
                .collect(Collectors.toMap(Question::getId, Function.identity()));
        List<FavoriteVO> list = new ArrayList<>();
        for (Favorite f : rows) {
            Question q = qMap.get(f.getQuestionId());
            if (q == null) {
                continue;
            }
            if (subjectId != null && !subjectId.equals(q.getSubjectId())) {
                continue;
            }
            list.add(new FavoriteVO(q.getId(), q.getQuestionType(), q.getDifficulty(), q.getStem(),
                    questionSupport.parseOptions(q), q.getAnswer(), q.getAnalysis(),
                    questionSupport.subjectName(q.getSubjectId()), questionSupport.kpName(q.getKpId()),
                    q.getSource(), f.getCreateTime()));
        }
        return PageResult.of(p, list);
    }

    public void add(Long userId, Long questionId) {
        Question q = questionMapper.selectById(questionId);
        if (q == null) {
            throw new BusinessException("题目不存在");
        }
        Long exists = favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId).eq(Favorite::getQuestionId, questionId));
        if (exists != null && exists > 0) {
            return;
        }
        Favorite f = new Favorite();
        f.setUserId(userId);
        f.setQuestionId(questionId);
        f.setCreateTime(LocalDateTime.now());
        favoriteMapper.insert(f);
        smartService.evictUserCache(userId);
    }

    public void remove(Long userId, Long questionId) {
        favoriteMapper.delete(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId).eq(Favorite::getQuestionId, questionId));
        smartService.evictUserCache(userId);
    }
}
