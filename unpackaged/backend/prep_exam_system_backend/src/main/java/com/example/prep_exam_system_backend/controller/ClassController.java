package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.ClassDtos.AssignStudentsRequest;
import com.example.prep_exam_system_backend.dto.ClassDtos.ClassRequest;
import com.example.prep_exam_system_backend.dto.ClassDtos.ClassVO;
import com.example.prep_exam_system_backend.dto.ClassDtos.StudentBriefVO;
import com.example.prep_exam_system_backend.service.ClassService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 班级管理：教师管理自己的班级，管理员管理全部班级 */
@RestController
@RequiredArgsConstructor
public class ClassController {

    private final ClassService classService;

    // ---------------- 教师端 ----------------

    @SaCheckRole("teacher")
    @GetMapping("/api/teacher/classes")
    public Result<List<ClassVO>> teacherClasses() {
        return Result.ok(classService.listByTeacher(StpUtil.getLoginIdAsLong()));
    }

    @SaCheckRole("teacher")
    @PostMapping("/api/teacher/classes")
    public Result<ClassVO> createForTeacher(@Valid @RequestBody ClassRequest req) {
        return Result.ok(classService.create(StpUtil.getLoginIdAsLong(), req));
    }

    @SaCheckRole("teacher")
    @DeleteMapping("/api/teacher/classes/{id}")
    public Result<Void> deleteForTeacher(@PathVariable("id") Long id) {
        classService.delete(StpUtil.getLoginIdAsLong(), id);
        return Result.ok();
    }

    @SaCheckRole("teacher")
    @GetMapping("/api/teacher/classes/{id}/students")
    public Result<List<StudentBriefVO>> teacherClassStudents(@PathVariable("id") Long id) {
        return Result.ok(classService.students(id, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckRole("teacher")
    @GetMapping("/api/teacher/classes/{id}/candidates")
    public Result<List<StudentBriefVO>> assignableStudents(@PathVariable("id") Long id) {
        return Result.ok(classService.assignableStudents(id, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckRole("teacher")
    @PostMapping("/api/teacher/classes/{id}/students")
    public Result<Void> assignStudents(@PathVariable("id") Long id, @Valid @RequestBody AssignStudentsRequest req) {
        classService.assignStudents(StpUtil.getLoginIdAsLong(), id, req.studentIds());
        return Result.ok();
    }

    @SaCheckRole("teacher")
    @DeleteMapping("/api/teacher/classes/{id}/students/{studentId}")
    public Result<Void> removeStudent(@PathVariable("id") Long id, @PathVariable("studentId") Long studentId) {
        classService.removeStudent(StpUtil.getLoginIdAsLong(), id, studentId);
        return Result.ok();
    }

    // ---------------- 管理员端 ----------------

    @SaCheckRole("admin")
    @GetMapping("/api/admin/classes")
    public Result<List<ClassVO>> adminClasses() {
        return Result.ok(classService.listAll());
    }

    @SaCheckRole("admin")
    @PostMapping("/api/admin/classes")
    public Result<ClassVO> createForAdmin(@Valid @RequestBody ClassRequest req) {
        return Result.ok(classService.create(StpUtil.getLoginIdAsLong(), req));
    }

    @SaCheckRole("admin")
    @DeleteMapping("/api/admin/classes/{id}")
    public Result<Void> deleteForAdmin(@PathVariable("id") Long id) {
        classService.delete(StpUtil.getLoginIdAsLong(), id);
        return Result.ok();
    }

    @SaCheckRole("admin")
    @GetMapping("/api/admin/classes/{id}/students")
    public Result<List<StudentBriefVO>> adminClassStudents(@PathVariable("id") Long id) {
        return Result.ok(classService.students(id, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckRole("admin")
    @GetMapping("/api/admin/classes/{id}/candidates")
    public Result<List<StudentBriefVO>> adminAssignableStudents(@PathVariable("id") Long id) {
        return Result.ok(classService.assignableStudents(id, StpUtil.getLoginIdAsLong()));
    }

    @SaCheckRole("admin")
    @PostMapping("/api/admin/classes/{id}/students")
    public Result<Void> adminAssignStudents(@PathVariable("id") Long id, @Valid @RequestBody AssignStudentsRequest req) {
        classService.assignStudents(StpUtil.getLoginIdAsLong(), id, req.studentIds());
        return Result.ok();
    }

    @SaCheckRole("admin")
    @DeleteMapping("/api/admin/classes/{id}/students/{studentId}")
    public Result<Void> adminRemoveStudent(@PathVariable("id") Long id, @PathVariable("studentId") Long studentId) {
        classService.removeStudent(StpUtil.getLoginIdAsLong(), id, studentId);
        return Result.ok();
    }
}
