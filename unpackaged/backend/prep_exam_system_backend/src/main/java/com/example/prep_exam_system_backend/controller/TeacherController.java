package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.AdminDtos.AdminQuestionVO;
import com.example.prep_exam_system_backend.dto.AdminDtos.ImportResult;
import com.example.prep_exam_system_backend.dto.AdminDtos.QuestionUpsertRequest;
import com.example.prep_exam_system_backend.dto.TeacherDtos.StudentDetailVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.StudentLearnVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.TeacherExamVO;
import com.example.prep_exam_system_backend.dto.TeacherDtos.TeacherOverviewVO;
import com.example.prep_exam_system_backend.service.TeacherService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 教师端：教学工作台、题库管理、学生学情（只读）、平台模考记录（只读）。
 */
@RestController
@RequestMapping("/api/teacher")
@RequiredArgsConstructor
@SaCheckRole("teacher")
public class TeacherController {

    private final TeacherService teacherService;

    @GetMapping("/overview")
    public Result<TeacherOverviewVO> overview() {
        return Result.ok(teacherService.overview(StpUtil.getLoginIdAsLong()));
    }

    @GetMapping("/questions")
    public Result<PageResult<AdminQuestionVO>> questions(@RequestParam(defaultValue = "1") int page,
                                                         @RequestParam(defaultValue = "10") int size,
                                                         @RequestParam(required = false) Long subjectId,
                                                         @RequestParam(required = false) Integer questionType,
                                                         @RequestParam(required = false) Integer difficulty,
                                                         @RequestParam(required = false) Integer status,
                                                         @RequestParam(required = false) String keyword) {
        return Result.ok(teacherService.pageQuestions(page, size, subjectId, questionType, difficulty, status, keyword));
    }

    @PostMapping("/questions")
    public Result<AdminQuestionVO> createQuestion(@Valid @RequestBody QuestionUpsertRequest req) {
        return Result.ok(teacherService.createQuestion(StpUtil.getLoginIdAsLong(), req));
    }

    @PutMapping("/questions/{id}")
    public Result<AdminQuestionVO> updateQuestion(@PathVariable Long id, @Valid @RequestBody QuestionUpsertRequest req) {
        return Result.ok(teacherService.updateQuestion(id, req));
    }

    @DeleteMapping("/questions/{id}")
    public Result<Void> offlineQuestion(@PathVariable Long id) {
        teacherService.offlineQuestion(id);
        return Result.ok();
    }

    @PostMapping("/questions/import")
    public Result<ImportResult> importQuestions(@RequestBody List<QuestionUpsertRequest> requests) {
        return Result.ok(teacherService.importQuestions(StpUtil.getLoginIdAsLong(), requests));
    }

    @GetMapping("/students")
    public Result<PageResult<StudentLearnVO>> students(@RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "10") int size,
                                                      @RequestParam(required = false) String keyword) {
        return Result.ok(teacherService.pageStudents(StpUtil.getLoginIdAsLong(), page, size, keyword));
    }

    @GetMapping("/students/{id}/report")
    public Result<StudentDetailVO> studentDetail(@PathVariable Long id) {
        return Result.ok(teacherService.studentDetail(StpUtil.getLoginIdAsLong(), id));
    }

    @GetMapping("/exams")
    public Result<PageResult<TeacherExamVO>> exams(@RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "10") int size,
                                                  @RequestParam(required = false) Long subjectId,
                                                  @RequestParam(required = false) String keyword) {
        return Result.ok(teacherService.pageExams(page, size, subjectId, keyword));
    }
}
