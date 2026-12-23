package com.example.prep_exam_system_backend.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.dto.OperationLogDtos.OperationLogVO;
import com.example.prep_exam_system_backend.entity.OperationLog;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.OperationLogMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.List;

/** 关键操作审计：记录登录、账号/角色变更、题库与公告维护、考试交卷等 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final OperationLogMapper operationLogMapper;
    private final UserMapper userMapper;

    public void record(String module, String action, String target, String detail) {
        try {
            OperationLog logEntity = new OperationLog();
            try {
                Long userId = StpUtil.getLoginIdAsLong();
                User u = userMapper.selectById(userId);
                logEntity.setUserId(userId);
                logEntity.setUsername(u == null ? String.valueOf(userId) : u.getUsername());
                logEntity.setRole(u == null ? "" : u.getRole());
            } catch (Exception ignored) {
                logEntity.setUsername("system");
                logEntity.setRole("system");
            }
            logEntity.setModule(module);
            logEntity.setAction(action);
            logEntity.setTarget(target == null ? "" : target);
            logEntity.setDetail(detail == null ? "" : detail);
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra) {
                logEntity.setIp(sra.getRequest().getRemoteAddr());
            }
            logEntity.setCreateTime(LocalDateTime.now());
            operationLogMapper.insert(logEntity);
        } catch (Exception e) {
            // 审计失败不影响主业务
            log.warn("记录操作日志失败: {}", e.getMessage());
        }
    }

    public PageResult<OperationLogVO> page(int page, int size, String module, String keyword) {
        String moduleFilter = module == null || module.isBlank() ? null : module.trim();
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        Page<OperationLog> p = operationLogMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<OperationLog>()
                        .eq(moduleFilter != null, OperationLog::getModule, moduleFilter)
                        .and(kw != null, w -> w.like(OperationLog::getUsername, kw)
                                .or().like(OperationLog::getAction, kw)
                                .or().like(OperationLog::getTarget, kw))
                        .orderByDesc(OperationLog::getCreateTime));
        List<OperationLogVO> list = p.getRecords().stream().map(l ->
                new OperationLogVO(l.getId(), l.getUserId(), l.getUsername(), l.getRole(), l.getModule(),
                        l.getAction(), l.getTarget(), l.getDetail(), l.getIp(), l.getCreateTime())).toList();
        return PageResult.of(p, list);
    }
}
