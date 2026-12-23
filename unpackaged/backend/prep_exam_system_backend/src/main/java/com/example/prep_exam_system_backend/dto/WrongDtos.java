package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;
import java.util.List;

public class WrongDtos {

    public record WrongQuestionVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long questionId,
            Integer questionType,
            Integer difficulty,
            String stem,
            List<PracticeDtos.OptionVO> options,
            String answer,
            String analysis,
            String subjectName,
            String kpName,
            Integer wrongCount,
            Integer mastery,
            Integer status,
            boolean favorite,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime lastWrongTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime nextReviewTime) {
    }

    public record FavoriteVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long questionId,
            Integer questionType,
            Integer difficulty,
            String stem,
            List<PracticeDtos.OptionVO> options,
            String answer,
            String analysis,
            String subjectName,
            String kpName,
            String source,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime) {
    }
}
