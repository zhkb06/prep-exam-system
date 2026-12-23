package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public class PracticeDtos {

    public record OptionVO(String key, String text) {
    }

    /** 答题/考试时下发的题目（不含答案与解析） */
    public record QuestionVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String subjectName,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long chapterId,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long kpId,
            String kpName,
            Integer questionType,
            Integer difficulty,
            String stem,
            List<OptionVO> options,
            List<String> tags,
            String source,
            boolean favorite) {
    }

    public record AnswerSubmitRequest(
            @NotNull(message = "题目 ID 不能为空") Long questionId,
            String userAnswer,
            Integer durationSec,
            String mode) {
    }

    public record AnswerResultVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long questionId,
            boolean correct,
            String correctAnswer,
            String analysis,
            boolean wrongBookAdded,
            Integer wrongCount,
            String message) {
    }
}
