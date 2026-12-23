package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.SmartDtos.CreatePlanRequest;
import com.example.prep_exam_system_backend.dto.SmartDtos.LeaderboardVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.OverviewVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.PlanTaskVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.PlanVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.RecommendationVO;
import com.example.prep_exam_system_backend.dto.SmartDtos.ReportVO;
import com.example.prep_exam_system_backend.service.SmartService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/smart")
@RequiredArgsConstructor
public class SmartController {

    private final SmartService smartService;

    @GetMapping("/overview")
    public Result<OverviewVO> overview() {
        return Result.ok(smartService.overview(StpUtil.getLoginIdAsLong()));
    }

    @GetMapping("/report")
    public Result<ReportVO> report() {
        return Result.ok(smartService.report(StpUtil.getLoginIdAsLong()));
    }

    @GetMapping("/recommendation")
    public Result<RecommendationVO> recommendation(@RequestParam(required = false) Long subjectId,
                                                   @RequestParam(required = false) Integer count) {
        return Result.ok(smartService.recommendation(StpUtil.getLoginIdAsLong(), subjectId, count));
    }

    @GetMapping("/plan/today")
    public Result<PlanVO> todayPlan() {
        return Result.ok(smartService.todayPlan(StpUtil.getLoginIdAsLong()));
    }

    /** 学生新建一条自定义学习计划（当天） */
    @PostMapping("/plan")
    public Result<PlanTaskVO> createPlan(@Valid @RequestBody CreatePlanRequest req) {
        return Result.ok(smartService.createCustomPlan(StpUtil.getLoginIdAsLong(), req));
    }

    /** 自定义学习计划手动打卡完成 */
    @PostMapping("/plan/{id}/complete")
    public Result<Void> completePlan(@PathVariable Long id) {
        smartService.completeCustomPlan(StpUtil.getLoginIdAsLong(), id);
        return Result.ok();
    }

    @GetMapping("/leaderboard")
    public Result<LeaderboardVO> leaderboard() {
        return Result.ok(smartService.leaderboard(StpUtil.getLoginIdAsLong()));
    }
}
