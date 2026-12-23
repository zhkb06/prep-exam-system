package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.example.prep_exam_system_backend.dto.PracticeDtos.QuestionVO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class AssignmentDtos {

    public record AssignmentCreateRequest(
            @NotNull(message = "请选择班级") Long classId,
            @NotBlank(message = "作业标题不能为空") @Size(max = 80, message = "标题不能超过 80 字") String title,
            @Size(max = 500, message = "作业说明不能超过 500 字") String description,
            Long subjectId,
            Long chapterId,
            Long paperId,
            @Min(value = 1, message = "题目数量至少 1 道") @Max(value = 50, message = "题目数量不能超过 50 道") Integer count,
            @NotNull(message = "请设置截止时间") @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime dueTime) {
    }

    public record TeacherAssignmentVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String title,
            String description,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long classId,
            String className,
            String subjectName,
            int totalCount,
            int totalScore,
            int studentCount,
            int submittedCount,
            BigDecimal avgScore,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime dueTime,
            Integer status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime) {
    }

    public record SubmissionVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long studentId,
            String studentName,
            String username,
            BigDecimal score,
            Integer correctCount,
            Integer totalCount,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submitTime,
            Integer status) {
    }

    public record StudentAssignmentVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String title,
            String description,
            String teacherName,
            String subjectName,
            int totalCount,
            int totalScore,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime dueTime,
            boolean submitted,
            BigDecimal score,
            Integer correctCount,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submitTime,
            boolean overdue) {
    }

    public record AnswerItem(
            @NotNull(message = "题目 ID 不能为空") Long questionId,
            String userAnswer) {
    }

    public record AssignmentSubmitRequest(
            @NotEmpty(message = "提交内容不能为空") @Valid List<AnswerItem> answers) {
    }

    public record AssignmentDetailVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String title,
            String description,
            String teacherName,
            String subjectName,
            int totalCount,
            int totalScore,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime dueTime,
            boolean submitted,
            BigDecimal score,
            Integer correctCount,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submitTime,
            boolean overdue,
            List<QuestionVO> questions) {
    }

    public record AssignmentResultVO(
            BigDecimal score,
            int totalScore,
            int correctCount,
            int totalCount,
            String message) {
    }
}
