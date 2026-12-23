package com.example.prep_exam_system_backend.common;

import java.util.Arrays;
import java.util.Locale;

/** 客观题判分工具：单选/多选/判断/填空 */
public final class AnswerGrader {

    private AnswerGrader() {
    }

    /**
     * @param questionType 1单选 2多选 3判断 4填空
     * @param standardAnswer 标准答案（填空题多个可接受答案用 | 分隔）
     * @param userAnswer 用户作答
     */
    public static boolean isCorrect(int questionType, String standardAnswer, String userAnswer) {
        if (standardAnswer == null) {
            return false;
        }
        String user = userAnswer == null ? "" : userAnswer.trim();
        if (user.isEmpty()) {
            return false;
        }
        if (questionType == 4) {
            String normalizedUser = normalizeText(user);
            return Arrays.stream(standardAnswer.split("\\|"))
                    .map(AnswerGrader::normalizeText)
                    .anyMatch(answer -> !answer.isEmpty() && answer.equals(normalizedUser));
        }
        String normalizedStandard = normalizeChoice(standardAnswer);
        String normalizedUser = normalizeChoice(user);
        if (questionType == 2) {
            char[] a = normalizedStandard.toCharArray();
            char[] b = normalizedUser.toCharArray();
            Arrays.sort(a);
            Arrays.sort(b);
            return Arrays.equals(a, b);
        }
        return normalizedStandard.equals(normalizedUser);
    }

    /** 多选答案归一化：去分隔符、转大写、按字母排序 */
    public static String normalizeChoice(String value) {
        String s = value == null ? "" : value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "");
        if (s.length() > 1) {
            char[] chars = s.toCharArray();
            Arrays.sort(chars);
            s = new String(chars);
        }
        return s;
    }

    /** 填空题归一化：忽略大小写、空白与标点 */
    public static String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Punct}，。、；：！？“”‘’（）《》【】]", "");
    }
}
