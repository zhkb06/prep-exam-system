package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 2026 河北专升本 专业门类对照：大类 → 专业门类 → 联考专业 → 两门专业考核科目 */
@Data
@TableName("exam_major")
public class ExamMajor {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String category;
    private String name;
    private String majors;
    private Long exam1SubjectId;
    private String exam1Name;
    private Long exam2SubjectId;
    private String exam2Name;
    private Integer sortNo;
    private LocalDateTime createTime;
}
