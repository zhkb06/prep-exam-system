package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDateTime;

public class OperationLogDtos {

    public record OperationLogVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long userId,
            String username,
            String role,
            String module,
            String action,
            String target,
            String detail,
            String ip,
            @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime createTime) {
    }
}
