package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("knowledge_point")
public class KnowledgePoint {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long subjectId;
    private Long chapterId;
    private String name;
    private String description;
    private Integer sortNo;
    private LocalDateTime createTime;
}
