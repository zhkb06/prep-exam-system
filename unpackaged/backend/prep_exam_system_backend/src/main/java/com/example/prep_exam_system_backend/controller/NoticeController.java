package com.example.prep_exam_system_backend.controller;

import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.NoticeDtos.NoticeVO;
import com.example.prep_exam_system_backend.service.NoticeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 当前用户的通知中心（登录即可访问） */
@RestController
@RequestMapping("/api/notices")
@RequiredArgsConstructor
public class NoticeController {

    private final NoticeService noticeService;

    @GetMapping
    public Result<PageResult<NoticeVO>> list(@RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "10") int size,
                                             @RequestParam(required = false) String type) {
        return Result.ok(noticeService.listForCurrent(page, size, type));
    }

    @GetMapping("/latest")
    public Result<List<NoticeVO>> latest(@RequestParam(defaultValue = "5") int limit) {
        return Result.ok(noticeService.latestForCurrent(limit));
    }

    @GetMapping("/unread-count")
    public Result<Integer> unreadCount() {
        return Result.ok(noticeService.unreadCountForCurrent());
    }

    @PostMapping("/{id}/read")
    public Result<Void> read(@PathVariable Long id) {
        noticeService.markRead(id);
        return Result.ok();
    }

    @PostMapping("/read-all")
    public Result<Void> readAll() {
        noticeService.markAllRead();
        return Result.ok();
    }
}
