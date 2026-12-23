package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public class ClassDtos {

    public record ClassVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String name,
            String description,
            String teacherName,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long teacherId,
            int studentCount,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime) {
    }

    public record ClassRequest(
            @NotBlank(message = "班级名称不能为空") @Size(max = 50, message = "班级名称不能超过 50 字") String name,
            @Size(max = 200, message = "班级说明不能超过 200 字") String description) {
    }

    public record StudentBriefVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String username,
            String nickname,
            String targetMajor,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long classId,
            String className,
            Integer status) {
    }

    public record AssignStudentsRequest(
            @NotEmpty(message = "请选择要加入班级的学生") List<Long> studentIds) {
    }
}
