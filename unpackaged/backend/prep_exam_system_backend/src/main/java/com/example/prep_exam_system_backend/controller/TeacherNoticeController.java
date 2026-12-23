package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.NoticeDtos.NoticePublishRequest;
import com.example.prep_exam_system_backend.dto.NoticeDtos.NoticeVO;
import com.example.prep_exam_system_backend.service.NoticeService;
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

@RestController
@RequestMapping("/api/teacher/notices")
@RequiredArgsConstructor
@SaCheckRole("teacher")
public class TeacherNoticeController {

    private final NoticeService noticeService;

    @GetMapping
    public Result<PageResult<NoticeVO>> list(@RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size,
                                             @RequestParam(required = false) String type) {
        return Result.ok(noticeService.manageList(page, size, type));
    }

    @PostMapping
    public Result<NoticeVO> publish(@Valid @RequestBody NoticePublishRequest req) {
        return Result.ok(noticeService.publish(req));
    }

    @PutMapping("/{id}")
    public Result<NoticeVO> update(@PathVariable Long id, @Valid @RequestBody NoticePublishRequest req) {
        return Result.ok(noticeService.update(id, req));
    }

    @DeleteMapping("/{id}")
    public Result<Void> offline(@PathVariable Long id) {
        noticeService.offline(id);
        return Result.ok();
    }
}
