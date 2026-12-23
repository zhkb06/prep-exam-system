package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 教学班级：归属一名教师，学生通过 sys_user.class_id 归属 */
@Data
@TableName("teaching_class")
public class TeachingClass {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String name;
    private String description;
    private Long teacherId;
    private Integer status;
    private LocalDateTime createTime;
}
