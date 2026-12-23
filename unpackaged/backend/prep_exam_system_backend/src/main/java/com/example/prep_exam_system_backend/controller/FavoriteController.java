package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.WrongDtos.FavoriteVO;
import com.example.prep_exam_system_backend.service.FavoriteService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/favorites")
@RequiredArgsConstructor
public class FavoriteController {

    private final FavoriteService favoriteService;

    @GetMapping
    public Result<PageResult<FavoriteVO>> list(@RequestParam(defaultValue = "1") int page,
                                               @RequestParam(defaultValue = "10") int size,
                                               @RequestParam(required = false) Long subjectId) {
        return Result.ok(favoriteService.list(StpUtil.getLoginIdAsLong(), page, size, subjectId));
    }

    @PostMapping("/{questionId}")
    public Result<Void> add(@PathVariable("questionId") Long questionId) {
        favoriteService.add(StpUtil.getLoginIdAsLong(), questionId);
        return Result.ok();
    }

    @DeleteMapping("/{questionId}")
    public Result<Void> remove(@PathVariable("questionId") Long questionId) {
        favoriteService.remove(StpUtil.getLoginIdAsLong(), questionId);
        return Result.ok();
    }
}
