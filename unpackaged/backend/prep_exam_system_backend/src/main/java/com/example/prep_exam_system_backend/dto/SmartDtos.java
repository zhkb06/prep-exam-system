package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class SmartDtos {

    public record OverviewVO(
            int totalAnswered,
            int totalCorrect,
            BigDecimal accuracy,
            int todayAnswered,
            int todayCorrect,
            int studyDays,
            int consecutiveDays,
            int wrongPending,
            int favoriteCount,
            int examCount,
            BigDecimal avgExamScore,
            long daysLeft,
            LocalDate examDate,
            Integer dailyGoal,
            int todayDone) {
    }

    public record SubjectStatVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String subjectName,
            String color,
            int totalQuestions,
            int answeredCount,
            int correctCount,
            BigDecimal accuracy,
            BigDecimal progress) {
    }

    public record KnowledgeStatVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long kpId,
            String kpName,
            String chapterName,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String subjectName,
            int totalCount,
            int correctCount,
            BigDecimal accuracy,
            BigDecimal masteryScore,
            int questionCount) {
    }

    public record TrendPointVO(
            String date,
            int total,
            int correct,
            BigDecimal accuracy) {
    }

    public record WeakPointVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long kpId,
            String kpName,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String subjectName,
            int totalCount,
            BigDecimal accuracy,
            BigDecimal masteryScore,
            String suggestion) {
    }

    public record ReportVO(
            OverviewVO overview,
            List<SubjectStatVO> subjectStats,
            List<KnowledgeStatVO> knowledgeStats,
            List<TrendPointVO> trend,
            List<WeakPointVO> weakPoints,
            List<String> suggestions) {
    }

    public record RecommendationVO(
            String title,
            String description,
            List<String> reasons,
            List<WeakPointVO> weakPoints,
            int dueReviewCount,
            List<PracticeDtos.QuestionVO> questions) {
    }

    public record PlanTaskVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String taskType,
            String title,
            String description,
            int targetCount,
            int doneCount,
            boolean completed,
            String actionMode,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long actionSubjectId) {
    }

    public record PlanVO(
            LocalDate date,
            long daysLeft,
            LocalDate examDate,
            int completedCount,
            int totalCount,
            List<PlanTaskVO> tasks,
            List<String> tips) {
    }

    /** 学生新建自定义学习计划 */
    public record CreatePlanRequest(
            @NotBlank(message = "计划标题不能为空")
            @Size(max = 50, message = "计划标题最多 50 个字符")
            String title,
            @Size(max = 200, message = "计划说明最多 200 个字符")
            String description,
            @Min(value = 0, message = "目标题数不能小于 0")
            @Max(value = 200, message = "目标题数不能超过 200")
            Integer targetCount) {
    }

    public record LeaderboardEntryVO(
            int rank,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long userId,
            String nickname,
            long score,
            boolean me) {
    }

    public record LeaderboardVO(
            String scope,
            List<LeaderboardEntryVO> list,
            Integer myRank,
            Long myScore) {
    }
}
