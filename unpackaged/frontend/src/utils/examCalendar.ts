/**
 * 河北专升本「考试年份 → 考试日期」换算（与后端 ExamCalendar 保持一致）。
 *
 * 规则：
 *  - 2023—2026 年使用省教育考试院公告的官方日期；
 *  - 未公布的年份按近年规律推算：4 月第 3 个周六（2024—2026 年官方日期均符合该规律）；
 *  - 仅用于注册 / 个人中心展示与提交年份，最终考试日期由后端按年份自动换算并落库。
 */

export interface ExamDateInfo {
  year: number
  date: string
  /** 是否为官方公告日期 */
  official: boolean
  note: string
}

const OFFICIAL: Record<number, string> = {
  2023: '2023-04-22',
  2024: '2024-04-20',
  2025: '2025-04-19',
  2026: '2026-04-18',
}

export const EXAM_YEAR_MIN = 2025
export const EXAM_YEAR_MAX = 2035

function pad2(n: number): string {
  return n < 10 ? `0${n}` : String(n)
}

/** 计算某年 4 月的第 n 个周六（n 从 1 开始） */
function nthSaturdayOfApril(year: number, n: number): string {
  const first = new Date(year, 3, 1)
  const offset = (6 - first.getDay() + 7) % 7 // 到第一个周六的天数
  const day = 1 + offset + (n - 1) * 7
  return `${year}-04-${pad2(day)}`
}

/** 考试年份 → 考试日期信息 */
export function examDateOfYear(year: number): ExamDateInfo {
  const officialDate = OFFICIAL[year]
  if (officialDate) {
    return {
      year,
      date: officialDate,
      official: true,
      note: `${year} 年考试日期为省教育考试院公告日期`,
    }
  }
  return {
    year,
    date: nthSaturdayOfApril(year, 3),
    official: false,
    note: `${year} 年考试日期尚未公布，系统按往年「4 月第 3 个周六」规律自动推算，最终以省教育考试院公告为准`,
  }
}

/** 默认可选考试年份：若当年考试月（4 月）已过，则从下一年开始，共 4 个年份可选 */
export function defaultExamYears(now = new Date()): number[] {
  const base = now.getMonth() >= 3 ? now.getFullYear() + 1 : now.getFullYear()
  return [base, base + 1, base + 2, base + 3].filter((y) => y >= EXAM_YEAR_MIN && y <= EXAM_YEAR_MAX)
}

/** 根据已保存的考试日期 / 年份得到年份选项（保证历史年份也能回显） */
export function examYearOf(examDate?: string | null, examYear?: number | null): number | null {
  if (examYear) return examYear
  if (examDate && /^\d{4}/.test(examDate)) return Number(examDate.slice(0, 4))
  return null
}
