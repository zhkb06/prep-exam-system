package com.example.prep_exam_system_backend.security;

import cn.dev33.satoken.stp.StpInterface;
import com.example.prep_exam_system_backend.entity.User;
import com.example.prep_exam_system_backend.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Sa-Token 角色数据源：从 sys_user.role 读取 */
@Component
@RequiredArgsConstructor
public class StpInterfaceImpl implements StpInterface {

    private final UserMapper userMapper;

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return List.of();
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        try {
            User user = userMapper.selectById(Long.valueOf(String.valueOf(loginId)));
            if (user == null) {
                return List.of();
            }
            return List.of(user.getRole());
        } catch (Exception e) {
            return List.of();
        }
    }
}
