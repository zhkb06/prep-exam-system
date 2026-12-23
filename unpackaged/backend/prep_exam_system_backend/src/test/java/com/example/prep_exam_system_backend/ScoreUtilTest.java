package com.example.prep_exam_system_backend;

import com.example.prep_exam_system_backend.common.ScoreUtil;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoreUtilTest {

    @Test
    void round1KeepsOneDecimal() {
        assertEquals(new BigDecimal("50.0"), ScoreUtil.round1(50));
        assertEquals(new BigDecimal("66.7"), ScoreUtil.round1(66.666));
        assertEquals(new BigDecimal("0.0"), ScoreUtil.round1(0));
    }
}
