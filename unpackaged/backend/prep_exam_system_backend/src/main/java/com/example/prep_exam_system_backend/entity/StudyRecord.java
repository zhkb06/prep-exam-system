package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("study_record")
public class StudyRecord {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private Long questionId;
    private Long subjectId;
    private Long chapterId;
    private Long kpId;
    private String userAnswer;
    private Integer isCorrect;
    private Integer durationSec;
    /** chapter / random / smart / review / exam */
    private String answerMode;
    private LocalDateTime createTime;
}
