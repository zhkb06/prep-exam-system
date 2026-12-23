package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class AuthDtos {

    public record RegisterRequest(
            @NotBlank(message = "用户名不能为空") @Size(min = 3, max = 20, message = "用户名长度需为 3~20 位") String username,
            @NotBlank(message = "密码不能为空") @Size(min = 6, max = 32, message = "密码长度需为 6~32 位") String password,
            @Size(max = 30, message = "昵称最多 30 个字符") String nickname,
            LocalDate examDate,
            @Size(max = 100, message = "报考专业最多 100 个字符") String targetMajor,
            /** 考试年份（推荐）：后端按年份自动换算考试日期，优先级高于 examDate */
            @Min(value = 2025, message = "考试年份需在 2025~2035 之间") @Max(value = 2035, message = "考试年份需在 2025~2035 之间") Integer examYear) {
    }

    public record LoginRequest(
            @NotBlank(message = "用户名不能为空") String username,
            @NotBlank(message = "密码不能为空") String password) {
    }

    public record UserVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String username,
            String nickname,
            String role,
            String avatar,
            LocalDate examDate,
            String targetMajor,
            Integer dailyGoal,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime,
            /** 报考大类（由 targetMajor 解析得到，如「理工类」） */
            String examCategory,
            /** 考试年份（由 examDate 推导） */
            Integer examYear) {
    }

    public record LoginResponse(String token, UserVO user) {
    }

    public record ProfileRequest(
            @Size(max = 30, message = "昵称最多 30 个字符") String nickname,
            LocalDate examDate,
            @Size(max = 100, message = "报考专业最多 100 个字符") String targetMajor,
            @Min(value = 1, message = "每日目标至少 1 题") @Max(value = 200, message = "每日目标最多 200 题") Integer dailyGoal,
            /** 考试年份（推荐）：后端自动换算考试日期 */
            @Min(value = 2025, message = "考试年份需在 2025~2035 之间") @Max(value = 2035, message = "考试年份需在 2025~2035 之间") Integer examYear) {
    }

    public record PasswordRequest(
            @NotBlank(message = "原密码不能为空") String oldPassword,
            @NotBlank(message = "新密码不能为空") @Size(min = 6, max = 32, message = "新密码长度需为 6~32 位") String newPassword) {
    }
}
