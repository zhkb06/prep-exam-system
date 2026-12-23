package com.example.prep_exam_system_backend.common;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;

/**
 * 河北专升本考试年份 → 考试日期换算。
 *
 * 说明：学生只需填写「考试年份」，考试日期由系统按年份自动判断：
 *  - 2023—2026 年使用省教育考试院公告的官方日期（2023-04-22、2024-04-20、2025-04-19、2026-04-18）；
 *  - 未公布年份的按近年规律（4 月中下旬周六，自 2024 年起均为 4 月第 3 个周六）推算，最终以当年省考试院公告为准。
 */
public final class ExamCalendar {

    public static final int MIN_YEAR = 2025;
    public static final int MAX_YEAR = 2035;

    /** 已由官方公告确认的考试日期 */
    private static final Map<Integer, LocalDate> OFFICIAL = Map.of(
            2023, LocalDate.of(2023, 4, 22),
            2024, LocalDate.of(2024, 4, 20),
            2025, LocalDate.of(2025, 4, 19),
            2026, LocalDate.of(2026, 4, 18));

    private ExamCalendar() {
    }

    public static boolean isOfficial(int year) {
        return OFFICIAL.containsKey(year);
    }

    /** 指定年份的考试日期：官方已公布的年份返回官方日期，其余年份按「4 月第 3 个周六」推算 */
    public static LocalDate examDate(int year) {
        LocalDate official = OFFICIAL.get(year);
        if (official != null) {
            return official;
        }
        LocalDate firstDay = LocalDate.of(year, 4, 1);
        LocalDate firstSaturday = firstDay.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY));
        return firstSaturday.plusWeeks(2);
    }

    /** 考试日期的来源说明，用于前端展示 */
    public static String sourceNote(int year) {
        return isOfficial(year)
                ? year + " 年考试日期为省教育考试院公告日期"
                : year + " 年考试日期尚未公布，系统按往年「4 月第 3 个周六」规律推算，最终以省教育考试院公告为准";
    }
}
