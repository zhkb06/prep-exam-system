package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("exam_record")
public class ExamRecord {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private Long subjectId;
    /** 套卷 ID（自定义组卷考试为空） */
    private Long paperId;
    private String title;
    private Integer totalCount;
    private Integer correctCount;
    private BigDecimal totalScore;
    private BigDecimal score;
    private Integer durationMin;
    private Integer usedSec;
    /** 0进行中 1已交卷 */
    private Integer status;
    private LocalDateTime startTime;
    private LocalDateTime submitTime;
    private LocalDateTime createTime;
}
