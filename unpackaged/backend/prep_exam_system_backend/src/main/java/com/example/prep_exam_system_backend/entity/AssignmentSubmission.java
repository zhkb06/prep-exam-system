package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.prep_exam_system_backend.common.ClobStringTypeHandler;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 作业提交：一名学生对一份作业的一次提交与判分结果 */
@Data
@TableName(value = "assignment_submission", autoResultMap = true)
public class AssignmentSubmission {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long assignmentId;
    private Long studentId;
    private BigDecimal score;
    private Integer correctCount;
    private Integer totalCount;
    /** 作答明细 JSON（题目ID/作答/对错） */
    @TableField(value = "answers_json", typeHandler = ClobStringTypeHandler.class)
    private String answersJson;
    /** 1 已提交 */
    private Integer status;
    private LocalDateTime submitTime;
    private LocalDateTime createTime;
}
