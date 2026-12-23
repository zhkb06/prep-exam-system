package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentCreateRequest;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentDetailVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentResultVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.AssignmentSubmitRequest;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.StudentAssignmentVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.SubmissionVO;
import com.example.prep_exam_system_backend.dto.AssignmentDtos.TeacherAssignmentVO;
import com.example.prep_exam_system_backend.service.AssignmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 作业：教师布置/查看提交，学生查看/提交 */
@RestController
@RequiredArgsConstructor
public class AssignmentController {

    private final AssignmentService assignmentService;

    // ---------------- 教师端 ----------------

    @SaCheckRole("teacher")
    @GetMapping("/api/teacher/assignments")
    public Result<List<TeacherAssignmentVO>> teacherAssignments(@RequestParam(required = false) Long classId) {
        return Result.ok(assignmentService.listForTeacher(StpUtil.getLoginIdAsLong(), classId));
    }

    @SaCheckRole("teacher")
    @PostMapping("/api/teacher/assignments")
    public Result<TeacherAssignmentVO> create(@Valid @RequestBody AssignmentCreateRequest req) {
        return Result.ok(assignmentService.create(StpUtil.getLoginIdAsLong(), req));
    }

    @SaCheckRole("teacher")
    @DeleteMapping("/api/teacher/assignments/{id}")
    public Result<Void> delete(@PathVariable("id") Long id) {
        assignmentService.delete(StpUtil.getLoginIdAsLong(), id);
        return Result.ok();
    }

    @SaCheckRole("teacher")
    @GetMapping("/api/teacher/assignments/{id}/submissions")
    public Result<List<SubmissionVO>> submissions(@PathVariable("id") Long id) {
        return Result.ok(assignmentService.submissions(StpUtil.getLoginIdAsLong(), id));
    }

    // ---------------- 学生端 ----------------

    @SaCheckRole("student")
    @GetMapping("/api/student/assignments")
    public Result<List<StudentAssignmentVO>> studentAssignments() {
        return Result.ok(assignmentService.listForStudent(StpUtil.getLoginIdAsLong()));
    }

    @SaCheckRole("student")
    @GetMapping("/api/student/assignments/{id}")
    public Result<AssignmentDetailVO> studentAssignmentDetail(@PathVariable("id") Long id) {
        return Result.ok(assignmentService.detailForStudent(StpUtil.getLoginIdAsLong(), id));
    }

    @SaCheckRole("student")
    @PostMapping("/api/student/assignments/{id}/submit")
    public Result<AssignmentResultVO> submit(@PathVariable("id") Long id, @Valid @RequestBody AssignmentSubmitRequest req) {
        return Result.ok(assignmentService.submit(StpUtil.getLoginIdAsLong(), id, req));
    }
}
