package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class TeacherDtos {

    public record SubjectQuestionStatVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String subjectName,
            String color,
            int totalCount,
            int activeCount,
            int offlineCount) {
    }

    public record RecentExamVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String studentName,
            String username,
            String subjectName,
            String title,
            BigDecimal score,
            Integer correctCount,
            Integer totalCount,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submitTime) {
    }

    public record TeacherOverviewVO(
            int totalQuestions,
            int activeQuestions,
            int offlineQuestions,
            int subjectCount,
            int studentCount,
            int examCount,
            BigDecimal avgExamScore,
            List<SubjectQuestionStatVO> subjectStats,
            List<RecentExamVO> recentExams) {
    }

    public record StudentLearnVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String username,
            String nickname,
            Integer status,
            String targetMajor,
            LocalDate examDate,
            int totalAnswered,
            int totalCorrect,
            BigDecimal accuracy,
            int examCount,
            BigDecimal avgExamScore,
            int wrongPending,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime lastStudyTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime) {
    }

    public record StudentDetailVO(
            StudentLearnVO student,
            SmartDtos.ReportVO report) {
    }

    public record TeacherExamVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long userId,
            String studentName,
            String username,
            String subjectName,
            String title,
            Integer totalCount,
            Integer correctCount,
            BigDecimal totalScore,
            BigDecimal score,
            Integer usedSec,
            Integer durationMin,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime submitTime) {
    }
}
