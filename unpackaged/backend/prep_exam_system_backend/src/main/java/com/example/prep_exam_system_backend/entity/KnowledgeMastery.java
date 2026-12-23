package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("knowledge_mastery")
public class KnowledgeMastery {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private Long kpId;
    private Long subjectId;
    private Integer totalCount;
    private Integer correctCount;
    private BigDecimal masteryScore;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
