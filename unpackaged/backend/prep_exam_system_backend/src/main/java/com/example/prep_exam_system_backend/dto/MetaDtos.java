package com.example.prep_exam_system_backend.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.util.List;

public class MetaDtos {

    public record KnowledgePointVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long chapterId,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String name,
            String description,
            Integer sortNo) {
    }

    public record ChapterVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long subjectId,
            String name,
            String description,
            Integer sortNo,
            List<KnowledgePointVO> knowledgePoints) {
    }

    public record SubjectVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String name,
            String code,
            String description,
            String color,
            Integer questionCount,
            List<ChapterVO> chapters) {
    }

    public record MajorVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String category,
            String name,
            String majors,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long exam1SubjectId,
            String exam1Name,
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long exam2SubjectId,
            String exam2Name) {
    }

    /** 大类下的一个考试科目（id 与 /meta/subjects 中的科目 id 一致） */
    public record SubjectBriefVO(
            @JsonFormat(shape = JsonFormat.Shape.STRING) Long id,
            String name,
            /** 是否为公共文化课（政治 / 英语），所有大类均需学习 */
            boolean publicCourse) {
    }

    /** 报考大类：由 2026 河北专升本专业对照表归并得到，用于注册选择与内容过滤 */
    public record CategoryVO(
            String category,
            int majorCount,
            int rowCount,
            List<String> majors,
            List<SubjectBriefVO> subjects) {
    }
}
