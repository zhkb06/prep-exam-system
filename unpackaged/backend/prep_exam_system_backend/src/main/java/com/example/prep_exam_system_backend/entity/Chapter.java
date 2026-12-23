package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("chapter")
public class Chapter {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long subjectId;
    private String name;
    private String description;
    private Integer sortNo;
    private LocalDateTime createTime;
}
