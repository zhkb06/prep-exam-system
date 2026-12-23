package com.example.prep_exam_system_backend;

import com.example.prep_exam_system_backend.common.AnswerGrader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AnswerGraderTest {

    @Test
    void singleChoiceComparesExactly() {
        assertTrue(AnswerGrader.isCorrect(1, "B", "B"));
        assertTrue(AnswerGrader.isCorrect(1, "B", " b "));
        assertFalse(AnswerGrader.isCorrect(1, "B", "A"));
        assertFalse(AnswerGrader.isCorrect(1, "B", ""));
    }

    @Test
    void multiChoiceIsOrderInsensitive() {
        assertTrue(AnswerGrader.isCorrect(2, "ABD", "d,b,a"));
        assertTrue(AnswerGrader.isCorrect(2, "ABD", "ADB"));
        assertFalse(AnswerGrader.isCorrect(2, "ABD", "AB"));
        assertFalse(AnswerGrader.isCorrect(2, "ABD", "ABC"));
    }

    @Test
    void judgeQuestionAcceptsAOrB() {
        assertTrue(AnswerGrader.isCorrect(3, "A", "A"));
        assertFalse(AnswerGrader.isCorrect(3, "A", "B"));
        assertEquals("A", AnswerGrader.normalizeChoice("a"));
    }

    @Test
    void fillBlankAcceptsAnyListedAnswerAndIgnoresPunctuation() {
        assertTrue(AnswerGrader.isCorrect(4, "I have lived here for three years.|I have lived here for 3 years.",
                "I have lived here for three years"));
        assertTrue(AnswerGrader.isCorrect(4, "后天下之乐而乐", "后天下之乐而乐"));
        assertFalse(AnswerGrader.isCorrect(4, "后天下之乐而乐", "先天下之忧而忧"));
    }

    @Test
    void normalizeChoiceSortsLetters() {
        assertEquals("ABD", AnswerGrader.normalizeChoice("d, a, b"));
    }
}
