package com.example.prep_exam_system_backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.prep_exam_system_backend.common.ClobStringTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName(value = "question", autoResultMap = true)
public class Question {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long subjectId;
    private Long chapterId;
    private Long kpId;
    /** 1单选 2多选 3判断 4填空 */
    private Integer questionType;
    /** 难度 1~5 */
    private Integer difficulty;
    private String stem;
    @TableField(value = "options_json", typeHandler = ClobStringTypeHandler.class)
    private String optionsJson;
    private String answer;
    @TableField(value = "analysis", typeHandler = ClobStringTypeHandler.class)
    private String analysis;
    private String tags;
    private String source;
    /** 1上架 0下架 */
    private Integer status;
    private Long creatorId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
