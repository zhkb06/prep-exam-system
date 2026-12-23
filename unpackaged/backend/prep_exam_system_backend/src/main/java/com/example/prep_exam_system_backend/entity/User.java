package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("sys_user")
public class User {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String username;
    private String password;
    private String nickname;
    private String role;
    private String avatar;
    private LocalDate examDate;
    private String targetMajor;
    /** 所属教学班级（学生） */
    private Long classId;
    private Integer dailyGoal;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
