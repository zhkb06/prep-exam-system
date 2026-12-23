package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

public class NoticeDtos {

    public record NoticeVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String title,
            String content,
            String type,
            String targetRole,
            String creatorName,
            Integer topFlag,
            boolean read,
            int readCount,
            boolean canEdit,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime) {
    }

    public record NoticePublishRequest(
            @NotBlank(message = "标题不能为空") @Size(max = 200, message = "标题最多 200 字") String title,
            @NotBlank(message = "内容不能为空") @Size(max = 4000, message = "内容最多 4000 字") String content,
            @NotBlank(message = "请选择类型") @Pattern(regexp = "system|course|exam|notice", message = "类型不合法") String type,
            @NotBlank(message = "请选择接收角色") @Pattern(regexp = "all|student|teacher|admin", message = "接收角色不合法") String targetRole,
            @Min(0) @Max(1) Integer topFlag,
            @Min(0) @Max(1) Integer status) {
    }
}
