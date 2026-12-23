/** 3D 知识掌握沙盘节点：既可表示一个知识点（mastery 模式），也可表示一个科目（catalog 模式） */
export interface SkyNode {
  id: string
  name: string
  subjectId?: string
  subjectName?: string
  color?: string
  /** 掌握度 0~100（catalog 模式下表示上架占比） */
  masteryScore?: number
  /** 已练习次数（catalog 模式下为题目总数） */
  totalCount?: number
  correctCount?: number
  accuracy?: number
  questionCount?: number
  activeCount?: number
  offlineCount?: number
}

export type SkyMode = 'mastery' | 'catalog'
