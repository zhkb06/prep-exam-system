package com.example.prep_exam_system_backend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.prep_exam_system_backend.dto.PracticeDtos.OptionVO;
import com.example.prep_exam_system_backend.dto.PracticeDtos.QuestionVO;
import com.example.prep_exam_system_backend.entity.Chapter;
import com.example.prep_exam_system_backend.entity.Favorite;
import com.example.prep_exam_system_backend.entity.KnowledgePoint;
import com.example.prep_exam_system_backend.entity.Question;
import com.example.prep_exam_system_backend.entity.Subject;
import com.example.prep_exam_system_backend.mapper.FavoriteMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 题目 DTO 组装、选项 JSON 解析工具 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QuestionSupport {

    private final JsonMapper jsonMapper;
    private final FavoriteMapper favoriteMapper;
    private final MetaService metaService;

    public List<OptionVO> parseOptions(Question q) {
        if (q.getQuestionType() != null && q.getQuestionType() == 3) {
            return List.of(new OptionVO("A", "正确"), new OptionVO("B", "错误"));
        }
        if (q.getQuestionType() != null && q.getQuestionType() == 4) {
            return List.of();
        }
        if (q.getOptionsJson() == null || q.getOptionsJson().isBlank()) {
            return List.of();
        }
        try {
            return jsonMapper.readValue(q.getOptionsJson(), new TypeReference<List<OptionVO>>() {
            });
        } catch (Exception e) {
            log.warn("题目 {} 选项解析失败: {}", q.getId(), e.getMessage());
            return List.of();
        }
    }

    public String writeOptions(List<OptionVO> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        return jsonMapper.writeValueAsString(options);
    }

    public List<String> parseTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return Arrays.stream(tags.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public String joinTags(List<String> tags) {
        if (tags == null) {
            return null;
        }
        return tags.stream().filter(t -> t != null && !t.isBlank()).map(String::trim).distinct()
                .reduce((a, b) -> a + "," + b).orElse(null);
    }

    public List<QuestionVO> toVOs(List<Question> questions, Long userId) {
        if (questions.isEmpty()) {
            return List.of();
        }
        Map<Long, Subject> subjects = metaService.subjectMap();
        Map<Long, KnowledgePoint> kps = metaService.knowledgePointMap();
        List<Long> qids = questions.stream().map(Question::getId).toList();
        Set<Long> favoriteIds = new HashSet<>();
        if (userId != null) {
            List<Favorite> favorites = favoriteMapper.selectList(new LambdaQueryWrapper<Favorite>()
                    .eq(Favorite::getUserId, userId).in(Favorite::getQuestionId, qids));
            favorites.forEach(f -> favoriteIds.add(f.getQuestionId()));
        }
        List<QuestionVO> list = new ArrayList<>();
        for (Question q : questions) {
            Subject s = subjects.get(q.getSubjectId());
            KnowledgePoint kp = kps.get(q.getKpId());
            list.add(new QuestionVO(q.getId(), q.getSubjectId(), s == null ? "" : s.getName(),
                    q.getChapterId(), q.getKpId(), kp == null ? "" : kp.getName(),
                    q.getQuestionType(), q.getDifficulty(), q.getStem(), parseOptions(q),
                    parseTags(q.getTags()), q.getSource(), favoriteIds.contains(q.getId())));
        }
        return list;
    }

    public String subjectName(Long subjectId) {
        if (subjectId == null) {
            return null;
        }
        Subject s = metaService.subjectMap().get(subjectId);
        return s == null ? null : s.getName();
    }

    public String kpName(Long kpId) {
        if (kpId == null) {
            return null;
        }
        KnowledgePoint kp = metaService.knowledgePointMap().get(kpId);
        return kp == null ? null : kp.getName();
    }

    public String chapterName(Long chapterId) {
        if (chapterId == null) {
            return null;
        }
        Chapter c = metaService.chapterMap().get(chapterId);
        return c == null ? null : c.getName();
    }

    public String subjectColor(Long subjectId) {
        Subject s = subjectId == null ? null : metaService.subjectMap().get(subjectId);
        return s == null ? "#6366f1" : (s.getColor() == null ? "#6366f1" : s.getColor());
    }
}
