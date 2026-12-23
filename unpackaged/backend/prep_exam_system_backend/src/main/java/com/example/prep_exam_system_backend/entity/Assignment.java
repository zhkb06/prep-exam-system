package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.prep_exam_system_backend.common.ClobStringTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 作业：教师面向班级布置的一组题目（固定套卷或章节抽题） */
@Data
@TableName(value = "assignment", autoResultMap = true)
public class Assignment {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long classId;
    private Long teacherId;
    private String title;
    private String description;
    private Long subjectId;
    private Long paperId;
    /** 逗号分隔的题目 ID，按顺序出题 */
    @TableField(value = "question_ids", typeHandler = ClobStringTypeHandler.class)
    private String questionIds;
    private Integer totalCount;
    private BigDecimal totalScore;
    private LocalDateTime dueTime;
    /** 1 进行中 0 已结束 */
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
