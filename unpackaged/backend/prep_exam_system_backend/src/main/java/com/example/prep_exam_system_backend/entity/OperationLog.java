package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.prep_exam_system_backend.common.ClobStringTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName(value = "operation_log", autoResultMap = true)
public class OperationLog {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private String username;
    private String role;
    private String module;
    private String action;
    private String target;
    @TableField(value = "detail", typeHandler = ClobStringTypeHandler.class)
    private String detail;
    private String ip;
    private LocalDateTime createTime;
}
