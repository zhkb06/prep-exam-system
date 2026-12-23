package com.example.prep_exam_system_backend.config;

import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/** 生产环境启动前校验关键配置，避免带着默认弱口令启动 */
@Component
public class ProductionConfigValidator {

    private final Environment env;

    public ProductionConfigValidator(Environment env) {
        this.env = env;
    }

    @PostConstruct
    public void validate() {
        boolean localProfile = Arrays.stream(env.getActiveProfiles())
                .anyMatch(p -> "dev".equals(p) || "vm".equals(p));
        if (localProfile) {
            return;
        }
        String password = env.getProperty("ORACLE_PASSWORD");
        if (password == null || password.isBlank()
                || "prep_exam".equals(password) || "change_me".equals(password)) {
            throw new IllegalStateException(
                    "生产环境必须通过环境变量 ORACLE_PASSWORD 设置业务数据库密码，禁止使用默认密码启动。");
        }
    }
}
