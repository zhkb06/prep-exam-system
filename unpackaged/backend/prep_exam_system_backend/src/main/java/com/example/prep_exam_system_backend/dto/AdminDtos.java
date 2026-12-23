package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class AdminDtos {

    public record QuestionUpsertRequest(
            @NotNull(message = "请选择科目") Long subjectId,
            @NotNull(message = "请选择章节") Long chapterId,
            @NotNull(message = "请选择知识点") Long kpId,
            @NotNull(message = "请选择题型") @Min(value = 1, message = "题型不合法") @Max(value = 4, message = "题型不合法") Integer questionType,
            @NotNull(message = "请选择难度") @Min(value = 1, message = "难度为 1~5") @Max(value = 5, message = "难度为 1~5") Integer difficulty,
            @NotBlank(message = "题干不能为空") @Size(max = 2000, message = "题干最多 2000 字") String stem,
            @Valid List<PracticeDtos.OptionVO> options,
            @NotBlank(message = "答案不能为空") @Size(max = 500, message = "答案最多 500 字") String answer,
            @Size(max = 4000, message = "解析最多 4000 字") String analysis,
            List<String> tags,
            @Size(max = 200, message = "来源最多 200 字") String source,
            @Min(0) @Max(1) Integer status) {
    }

    public record AdminQuestionVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String subjectName,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long chapterId,
            String chapterName,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long kpId,
            String kpName,
            Integer questionType,
            Integer difficulty,
            String stem,
            List<PracticeDtos.OptionVO> options,
            String answer,
            String analysis,
            List<String> tags,
            String source,
            Integer status,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime updateTime) {
    }

    public record UserStatusRequest(
            @NotNull(message = "状态不能为空") @Min(0) @Max(1) Integer status) {
    }

    public record AdminUserVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String username,
            String nickname,
            String role,
            Integer status,
            LocalDate examDate,
            String targetMajor,
            Integer dailyGoal,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime) {
    }

    public record ImportResult(int imported, int skipped, List<String> errors) {
    }

    public record UserCreateRequest(
            @NotBlank(message = "用户名不能为空") @Size(min = 3, max = 20, message = "用户名长度需为 3~20 位") String username,
            @NotBlank(message = "初始密码不能为空") @Size(min = 6, max = 32, message = "密码长度需为 6~32 位") String password,
            @Size(max = 30, message = "昵称最多 30 个字符") String nickname,
            @NotBlank(message = "请选择角色") @Pattern(regexp = "student|teacher|admin", message = "角色只能为学生、教师或管理员") String role,
            LocalDate examDate,
            @Size(max = 100, message = "报考专业最多 100 个字符") String targetMajor,
            @Min(value = 1, message = "每日目标至少 1 题") @Max(value = 200, message = "每日目标最多 200 题") Integer dailyGoal,
            /** 考试年份（推荐）：后端自动换算考试日期 */
            @Min(value = 2025, message = "考试年份需在 2025~2035 之间") @Max(value = 2035, message = "考试年份需在 2025~2035 之间") Integer examYear) {
    }

    public record UserRoleRequest(
            @NotBlank(message = "请选择角色") @Pattern(regexp = "student|teacher|admin", message = "角色只能为学生、教师或管理员") String role) {
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "新密码不能为空") @Size(min = 6, max = 32, message = "新密码长度需为 6~32 位") String newPassword) {
    }

    public record AdminOverviewVO(
            int totalUsers,
            int studentCount,
            int teacherCount,
            int adminCount,
            int activeUsers,
            int disabledUsers,
            int subjectCount,
            int questionCount,
            int activeQuestionCount,
            int examCount,
            long studyRecordCount,
            BigDecimal avgExamScore) {
    }
}
