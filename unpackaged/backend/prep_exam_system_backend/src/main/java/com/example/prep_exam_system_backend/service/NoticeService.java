package com.example.prep_exam_system_backend.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.prep_exam_system_backend.common.BusinessException;
import com.example.prep_exam_system_backend.common.PageResult;
import com.example.prep_exam_system_backend.dto.NoticeDtos.NoticePublishRequest;
import com.example.prep_exam_system_backend.dto.NoticeDtos.NoticeVO;
import com.example.prep_exam_system_backend.entity.Announcement;
import com.example.prep_exam_system_backend.entity.AnnouncementRead;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.AnnouncementMapper;
import com.example.prep_exam_system_backend.mapper.AnnouncementReadMapper;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 站内通知/公告：按角色定向下发，支持置顶、已读标记与后台发布管理。
 */
@Service
@RequiredArgsConstructor
public class NoticeService {

    private final AnnouncementMapper announcementMapper;
    private final AnnouncementReadMapper announcementReadMapper;
    private final UserMapper userMapper;
    private final AuditLogService auditLogService;

    // ------------------------------------------------------------------ 学生/通用读取

    public PageResult<NoticeVO> listForCurrent(int page, int size, String type) {
        Long userId = StpUtil.getLoginIdAsLong();
        String role = currentRole();
        String typeFilter = type == null || type.isBlank() ? null : type.trim();
        LambdaQueryWrapper<Announcement> w = visibleWrapper(role)
                .eq(typeFilter != null, Announcement::getType, typeFilter)
                .orderByDesc(Announcement::getTopFlag).orderByDesc(Announcement::getCreateTime);
        Page<Announcement> p = announcementMapper.selectPage(new Page<>(page, size), w);
        return PageResult.of(p, toVOs(p.getRecords(), userId, false));
    }

    public List<NoticeVO> latestForCurrent(int limit) {
        Long userId = StpUtil.getLoginIdAsLong();
        int size = limit <= 0 ? 5 : Math.min(limit, 20);
        // 用 MyBatis-Plus 分页插件生成方言 SQL（Oracle 11g 走 ROWNUM，H2 走 LIMIT），避免手写 LIMIT 不兼容 Oracle
        Page<Announcement> p = announcementMapper.selectPage(new Page<>(1, size), visibleWrapper(currentRole())
                .orderByDesc(Announcement::getTopFlag).orderByDesc(Announcement::getCreateTime));
        return toVOs(p.getRecords(), userId, false);
    }

    public int unreadCountForCurrent() {
        Long userId = StpUtil.getLoginIdAsLong();
        List<Long> ids = announcementMapper.selectList(visibleWrapper(currentRole())
                        .select(Announcement::getId)).stream().map(Announcement::getId).toList();
        if (ids.isEmpty()) return 0;
        Set<Long> readIds = new HashSet<>(announcementReadMapper.selectList(new LambdaQueryWrapper<AnnouncementRead>()
                        .eq(AnnouncementRead::getUserId, userId).in(AnnouncementRead::getAnnouncementId, ids))
                .stream().map(AnnouncementRead::getAnnouncementId).toList());
        return (int) ids.stream().filter(id -> !readIds.contains(id)).count();
    }

    public void markRead(Long noticeId) {
        Long userId = StpUtil.getLoginIdAsLong();
        Announcement a = announcementMapper.selectById(noticeId);
        if (a == null || a.getStatus() == null || a.getStatus() != 1 || !visibleTo(a, currentRole())) {
            throw new BusinessException("公告不存在或无权查看");
        }
        markOne(userId, noticeId);
    }

    public void markAllRead() {
        Long userId = StpUtil.getLoginIdAsLong();
        List<Long> ids = announcementMapper.selectList(visibleWrapper(currentRole())
                        .select(Announcement::getId)).stream().map(Announcement::getId).toList();
        for (Long id : ids) {
            markOne(userId, id);
        }
    }

    private void markOne(Long userId, Long noticeId) {
        Long exists = announcementReadMapper.selectCount(new LambdaQueryWrapper<AnnouncementRead>()
                .eq(AnnouncementRead::getUserId, userId).eq(AnnouncementRead::getAnnouncementId, noticeId));
        if (exists != null && exists > 0) return;
        AnnouncementRead read = new AnnouncementRead();
        read.setUserId(userId);
        read.setAnnouncementId(noticeId);
        read.setReadTime(LocalDateTime.now());
        announcementReadMapper.insert(read);
    }

    // ------------------------------------------------------------------ 教师/管理员发布管理

    public PageResult<NoticeVO> manageList(int page, int size, String type) {
        ensurePublisher();
        String typeFilter = type == null || type.isBlank() ? null : type.trim();
        Page<Announcement> p = announcementMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<Announcement>()
                        .eq(typeFilter != null, Announcement::getType, typeFilter)
                        .orderByDesc(Announcement::getCreateTime));
        return PageResult.of(p, toVOs(p.getRecords(), null, true));
    }

    public NoticeVO publish(NoticePublishRequest req) {
        Long userId = ensurePublisher();
        User user = userMapper.selectById(userId);
        Announcement a = new Announcement();
        apply(a, req);
        a.setCreatorId(userId);
        a.setCreatorName(user == null ? "系统" :
                (user.getNickname() == null || user.getNickname().isBlank() ? user.getUsername() : user.getNickname()));
        LocalDateTime now = LocalDateTime.now();
        a.setCreateTime(now);
        a.setUpdateTime(now);
        announcementMapper.insert(a);
        auditLogService.record("notice", "publish", String.valueOf(a.getId()), req.title());
        return toVO(a, null, false, 0);
    }

    public NoticeVO update(Long id, NoticePublishRequest req) {
        ensurePublisher();
        Announcement a = announcementMapper.selectById(id);
        if (a == null) throw new BusinessException("公告不存在");
        if (!canEditNotice(a)) {
            throw new BusinessException(403, "教师只能管理教学公告及自己发布的公告，不能修改管理员或系统公告");
        }
        apply(a, req);
        a.setUpdateTime(LocalDateTime.now());
        announcementMapper.updateById(a);
        auditLogService.record("notice", "update", String.valueOf(id), req.title());
        return toVO(a, null, false, countRead(id));
    }

    public void offline(Long id) {
        ensurePublisher();
        Announcement a = announcementMapper.selectById(id);
        if (a == null) throw new BusinessException("公告不存在");
        if (!canEditNotice(a)) {
            throw new BusinessException(403, "教师只能管理教学公告及自己发布的公告，不能下线管理员或系统公告");
        }
        a.setStatus(0);
        a.setUpdateTime(LocalDateTime.now());
        announcementMapper.updateById(a);
        auditLogService.record("notice", "offline", String.valueOf(id), a.getTitle());
    }

    /**
     * 公告可编辑判定：
     * 1) 管理员可管理全部公告；
     * 2) 系统公告（type=system）仅管理员可维护；
     * 3) 预置教学公告（creator_id 为空、非 system，如考试安排/教学通知）教师可共同维护；
     * 4) 其余公告只有发布者本人与管理员可管理（防止教师下线管理员发布的公告）。
     */
    public boolean canEditNotice(Announcement a) {
        List<String> roles = StpUtil.getRoleList();
        if (roles != null && roles.contains("admin")) {
            return true;
        }
        if (a == null || "system".equals(a.getType())) {
            return false;
        }
        if (a.getCreatorId() == null) {
            return roles != null && roles.contains("teacher");
        }
        try {
            return java.util.Objects.equals(a.getCreatorId(), StpUtil.getLoginIdAsLong());
        } catch (Exception e) {
            return false;
        }
    }

    private void apply(Announcement a, NoticePublishRequest req) {
        a.setTitle(req.title().trim());
        a.setContent(req.content().trim());
        a.setType(req.type().trim());
        a.setTargetRole(req.targetRole().trim());
        a.setTopFlag(req.topFlag() == null ? 0 : req.topFlag());
        a.setStatus(req.status() == null ? 1 : req.status());
    }

    private Long ensurePublisher() {
        Long userId = StpUtil.getLoginIdAsLong();
        List<String> roles = StpUtil.getRoleList();
        if (roles == null || (!roles.contains("teacher") && !roles.contains("admin"))) {
            throw new BusinessException(403, "只有教师或管理员可以管理公告");
        }
        return userId;
    }

    private String currentRole() {
        List<String> roles = StpUtil.getRoleList();
        return roles == null || roles.isEmpty() ? "student" : roles.get(0);
    }

    private LambdaQueryWrapper<Announcement> visibleWrapper(String role) {
        return new LambdaQueryWrapper<Announcement>()
                .eq(Announcement::getStatus, 1)
                .and(w -> w.eq(Announcement::getTargetRole, "all").or().eq(Announcement::getTargetRole, role));
    }

    private boolean visibleTo(Announcement a, String role) {
        return "all".equals(a.getTargetRole()) || role.equals(a.getTargetRole());
    }

    private List<NoticeVO> toVOs(List<Announcement> list, Long userId, boolean withReadCount) {
        if (list.isEmpty()) return List.of();
        Set<Long> readIds = new HashSet<>();
        if (userId != null) {
            List<Long> ids = list.stream().map(Announcement::getId).toList();
            readIds.addAll(announcementReadMapper.selectList(new LambdaQueryWrapper<AnnouncementRead>()
                            .eq(AnnouncementRead::getUserId, userId).in(AnnouncementRead::getAnnouncementId, ids))
                    .stream().map(AnnouncementRead::getAnnouncementId).toList());
        }
        List<NoticeVO> result = new ArrayList<>();
        for (Announcement a : list) {
            result.add(toVO(a, userId, readIds.contains(a.getId()), withReadCount ? countRead(a.getId()) : 0));
        }
        return result;
    }

    private int countRead(Long noticeId) {
        Long count = announcementReadMapper.selectCount(new LambdaQueryWrapper<AnnouncementRead>()
                .eq(AnnouncementRead::getAnnouncementId, noticeId));
        return count == null ? 0 : count.intValue();
    }

    private NoticeVO toVO(Announcement a, Long userId, boolean read, int readCount) {
        return new NoticeVO(a.getId(), a.getTitle(), a.getContent(), a.getType(), a.getTargetRole(),
                a.getCreatorName(), a.getTopFlag(), read, readCount, canEditNotice(a), a.getCreateTime());
    }
}
