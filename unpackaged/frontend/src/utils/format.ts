export function typeLabel(type: number): string {
  return ({ 1: '单选题', 2: '多选题', 3: '判断题', 4: '填空题' } as Record<number, string>)[type] || '题目'
}

export function typeBadgeClass(type: number): string {
  return (
    ({ 1: 'badge-primary', 2: 'badge-violet', 3: 'badge-cyan', 4: 'badge-amber' } as Record<
      number,
      string
    >)[type] || 'badge'
  )
}

export function difficultyLabel(d: number): string {
  return (['', '入门', '简单', '中等', '较难', '困难'][d] || '中等')
}

export function difficultyClass(d: number): string {
  if (d <= 2) return 'badge-green'
  if (d === 3) return 'badge-amber'
  return 'badge-red'
}

export function formatDateTime(value: string | null | undefined): string {
  if (!value) return '—'
  return value.length > 16 ? value.slice(0, 16) : value
}

export function formatDuration(sec: number): string {
  const s = Math.max(0, Math.floor(sec || 0))
  const m = Math.floor(s / 60)
  const r = s % 60
  if (m >= 60) {
    return `${Math.floor(m / 60)} 小时 ${m % 60} 分`
  }
  return `${m} 分 ${String(r).padStart(2, '0')} 秒`
}

export function formatClock(sec: number): string {
  const s = Math.max(0, Math.floor(sec))
  const m = Math.floor(s / 60)
  const r = s % 60
  return `${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`
}

export function answerDisplay(type: number, answer: string | null | undefined): string {
  if (!answer) return '未作答'
  if (type === 3) {
    return answer === 'A' ? '正确' : answer === 'B' ? '错误' : answer
  }
  return answer
}

export function gradeText(score: number): { label: string; color: string } {
  if (score >= 90) return { label: '优秀', color: '#059669' }
  if (score >= 80) return { label: '良好', color: '#2563eb' }
  if (score >= 70) return { label: '中等', color: '#7c3aed' }
  if (score >= 60) return { label: '及格', color: '#d97706' }
  return { label: '继续加油', color: '#dc2626' }
}

/** 多选：切换某个字母，返回按字母排序的答案串 */
export function toggleMulti(current: string, key: string): string {
  const set = new Set(current.split('').filter((c) => c !== ''))
  if (set.has(key)) set.delete(key)
  else set.add(key)
  return Array.from(set).sort().join('')
}
