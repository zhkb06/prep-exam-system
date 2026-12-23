package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.OperationLogDtos.OperationLogVO;
import com.example.prep_exam_system_backend.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/operation-logs")
@RequiredArgsConstructor
@SaCheckRole("admin")
public class OperationLogController {

    private final AuditLogService auditLogService;

    @GetMapping
    public Result<PageResult<OperationLogVO>> list(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size,
                                                    @RequestParam(required = false) String module,
                                                    @RequestParam(required = false) String keyword) {
        return Result.ok(auditLogService.page(page, size, module, keyword));
    }
}
