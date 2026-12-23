package com.example.prep_exam_system_backend.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.example.prep_exam_system_backend.common.Result;
import com.example.prep_exam_system_backend.dto.MetaDtos.CategoryVO;
import com.example.prep_exam_system_backend.dto.MetaDtos.MajorVO;
import com.example.prep_exam_system_backend.dto.MetaDtos.SubjectVO;
import com.example.prep_exam_system_backend.service.CategoryService;
import com.example.prep_exam_system_backend.service.MetaService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/meta")
@RequiredArgsConstructor
public class MetaController {

    private final MetaService metaService;
    private final CategoryService categoryService;

    /**
     * 科目树：登录学生只返回本报考大类的科目，其余情况返回全部科目。
     * 该接口在鉴权白名单中，这里通过 StpUtil.isLogin() 做「可选登录」识别。
     */
    @GetMapping("/subjects")
    public Result<List<SubjectVO>> subjects() {
        Long userId = null;
        try {
            if (StpUtil.isLogin()) {
                userId = StpUtil.getLoginIdAsLong();
            }
        } catch (Exception ignored) {
            // 令牌无效时按未登录处理，返回全量科目（注册页等公开场景）
        }
        return Result.ok(metaService.listSubjectsForUser(userId));
    }

    @GetMapping("/majors")
    public Result<List<MajorVO>> majors() {
        return Result.ok(metaService.listMajors());
    }

    /** 报考大类列表（10 个大类及其对应考试科目、可报专业），供注册 / 个人中心下拉选择 */
    @GetMapping("/categories")
    public Result<List<CategoryVO>> categories() {
        return Result.ok(categoryService.categories());
    }
}
