package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class ExamDtos {

    public record ExamStartRequest(
            @NotNull(message = "请选择考试科目") Long subjectId,
            @NotNull(message = "请设置题目数量") @Min(value = 5, message = "至少 5 道题") @Max(value = 50, message = "最多 50 道题") Integer count,
            @NotNull(message = "请设置考试时长") @Min(value = 5, message = "考试时长至少 5 分钟") @Max(value = 180, message = "考试时长最多 180 分钟") Integer durationMin,
            String title) {
    }

    public record ExamPaperVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long examId,
            String title,
            Integer count,
            Integer durationMin,
            Integer totalScore,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime endTime,
            List<PracticeDtos.QuestionVO> questions) {
    }

    public record AnswerItem(
            @NotNull(message = "题目 ID 不能为空") Long questionId,
            String userAnswer) {
    }

    public record ExamSubmitRequest(
            @NotNull(message = "答题内容不能为空") List<AnswerItem> answers) {
    }

    public record QuestionReviewVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long questionId,
            Integer orderNo,
            Integer questionType,
            Integer difficulty,
            String stem,
            List<PracticeDtos.OptionVO> options,
            String userAnswer,
            String correctAnswer,
            boolean correct,
            BigDecimal score,
            String analysis,
            String kpName) {
    }

    public record ExamResultVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long examId,
            String title,
            String subjectName,
            Integer totalScore,
            BigDecimal score,
            Integer correctCount,
            Integer totalCount,
            Integer usedSec,
            Integer durationMin,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submitTime,
            List<QuestionReviewVO> details) {
    }

    public record ExamHistoryVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String title,
            String subjectName,
            Integer totalScore,
            BigDecimal score,
            Integer correctCount,
            Integer totalCount,
            Integer durationMin,
            Integer usedSec,
            Integer status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submitTime) {
    }

    /** 套卷列表项 */
    public record PaperVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String title,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String subjectName,
            String paperType,
            Integer durationMin,
            Integer totalScore,
            Integer questionCount,
            String description) {
    }
}
