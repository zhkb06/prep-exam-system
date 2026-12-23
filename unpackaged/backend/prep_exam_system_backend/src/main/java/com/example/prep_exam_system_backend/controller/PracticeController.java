package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.PracticeDtos.AnswerResultVO;
import com.example.prep_exam_system_backend.dto.PracticeDtos.AnswerSubmitRequest;
import com.example.prep_exam_system_backend.dto.PracticeDtos.QuestionVO;
import com.example.prep_exam_system_backend.service.PracticeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/practice")
@RequiredArgsConstructor
public class PracticeController {

    private final PracticeService practiceService;

    @GetMapping("/questions")
    public Result<List<QuestionVO>> questions(@RequestParam(required = false) Long subjectId,
                                              @RequestParam(required = false) Long chapterId,
                                              @RequestParam(required = false) Long kpId,
                                              @RequestParam(defaultValue = "chapter") String mode,
                                              @RequestParam(defaultValue = "10") Integer count) {
        return Result.ok(practiceService.practiceQuestions(StpUtil.getLoginIdAsLong(), subjectId, chapterId, kpId, mode, count));
    }

    @PostMapping("/submit")
    public Result<AnswerResultVO> submit(@Valid @RequestBody AnswerSubmitRequest req) {
        return Result.ok(practiceService.submitAnswer(StpUtil.getLoginIdAsLong(), req));
    }
}
