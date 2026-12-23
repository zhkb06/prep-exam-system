package com.example.prep_exam_system_backend.common;

import lombok.Getter;

/** 业务异常，统一由全局异常处理器转为 Result */
@Getter
public class BusinessException extends RuntimeException {
    private final int code;

    public BusinessException(String message) {
        this(400, message);
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }
}
