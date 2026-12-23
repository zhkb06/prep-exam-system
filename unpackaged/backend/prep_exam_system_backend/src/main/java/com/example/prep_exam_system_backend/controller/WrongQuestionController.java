package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.WrongDtos.WrongQuestionVO;
import com.example.prep_exam_system_backend.service.WrongQuestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/wrong-questions")
@RequiredArgsConstructor
public class WrongQuestionController {

    private final WrongQuestionService wrongQuestionService;

    @GetMapping
    public Result<PageResult<WrongQuestionVO>> list(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size,
                                                    @RequestParam(required = false) Long subjectId,
                                                    @RequestParam(required = false) Integer status) {
        return Result.ok(wrongQuestionService.list(StpUtil.getLoginIdAsLong(), page, size, subjectId, status));
    }

    @GetMapping("/due")
    public Result<List<WrongQuestionVO>> due(@RequestParam(defaultValue = "20") int limit) {
        return Result.ok(wrongQuestionService.due(StpUtil.getLoginIdAsLong(), limit));
    }

    @PostMapping("/{questionId}/mastered")
    public Result<Void> mastered(@PathVariable("questionId") Long questionId) {
        wrongQuestionService.markMastered(StpUtil.getLoginIdAsLong(), questionId);
        return Result.ok();
    }

    @DeleteMapping("/{questionId}")
    public Result<Void> remove(@PathVariable("questionId") Long questionId) {
        wrongQuestionService.remove(StpUtil.getLoginIdAsLong(), questionId);
        return Result.ok();
    }
}
