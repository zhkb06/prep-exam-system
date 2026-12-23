package com.example.prep_exam_system_backend.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class ScoreUtil {
    private ScoreUtil() {
    }

    public static BigDecimal round1(double value) {
        return BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP);
    }
}
