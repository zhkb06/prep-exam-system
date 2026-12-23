package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamHistoryVO;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamPaperVO;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamResultVO;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamStartRequest;
import com.example.prep_exam_system_backend.dto.ExamDtos.ExamSubmitRequest;
import com.example.prep_exam_system_backend.dto.ExamDtos.PaperVO;
import com.example.prep_exam_system_backend.service.ExamService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/exams")
@RequiredArgsConstructor
public class ExamController {

    private final ExamService examService;

    @PostMapping("/start")
    public Result<ExamPaperVO> start(@Valid @RequestBody ExamStartRequest req) {
        return Result.ok(examService.start(StpUtil.getLoginIdAsLong(), req));
    }

    /** 套卷列表（可按科目筛选；学生只返回本报考大类科目的套卷） */
    @GetMapping("/papers")
    public Result<List<PaperVO>> papers(@RequestParam(required = false) Long subjectId) {
        return Result.ok(examService.listPapers(StpUtil.getLoginIdAsLong(), subjectId));
    }

    /** 按固定套卷开始考试 */
    @PostMapping("/papers/{id}/start")
    public Result<ExamPaperVO> startPaper(@PathVariable("id") Long paperId) {
        return Result.ok(examService.startPaper(StpUtil.getLoginIdAsLong(), paperId));
    }

    @PostMapping("/{id}/submit")
    public Result<ExamResultVO> submit(@PathVariable("id") Long examId, @Valid @RequestBody ExamSubmitRequest req) {
        return Result.ok(examService.submit(StpUtil.getLoginIdAsLong(), examId, req));
    }

    @GetMapping("/history")
    public Result<PageResult<ExamHistoryVO>> history(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "10") int size) {
        return Result.ok(examService.history(StpUtil.getLoginIdAsLong(), page, size));
    }

    @GetMapping("/{id}")
    public Result<ExamResultVO> detail(@PathVariable("id") Long examId) {
        return Result.ok(examService.detail(StpUtil.getLoginIdAsLong(), examId));
    }
}
