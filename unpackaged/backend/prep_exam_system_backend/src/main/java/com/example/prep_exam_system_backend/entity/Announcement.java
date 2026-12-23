package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.prep_exam_system_backend.common.ClobStringTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName(value = "announcement", autoResultMap = true)
public class Announcement {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String title;
    @TableField(value = "content", typeHandler = ClobStringTypeHandler.class)
    private String content;
    private String type;
    private String targetRole;
    private Long creatorId;
    private String creatorName;
    private Integer topFlag;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
