package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 套卷（固定试卷）：如「政治 · 全真模拟卷（一）」 */
@Data
@TableName("exam_paper")
public class ExamPaper {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String title;
    private Long subjectId;
    private String paperType;
    private Integer durationMin;
    private BigDecimal totalScore;
    private Integer questionCount;
    private String description;
    private Integer sortNo;
    private Integer status;
    private LocalDateTime createTime;
}
