package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("exam_answer")
public class ExamAnswer {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long examId;
    private Long userId;
    private Long questionId;
    private Integer orderNo;
    private String userAnswer;
    private Integer isCorrect;
    private BigDecimal score;
    private LocalDateTime createTime;
}
