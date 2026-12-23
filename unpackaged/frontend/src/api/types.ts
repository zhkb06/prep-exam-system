export interface UserInfo {
  id: string
  username: string
  nickname: string
  role: string
  avatar: string | null
  examDate: string | null
  targetMajor: string | null
  dailyGoal: number
  createTime: string
  /** 报考大类（由 targetMajor 解析，如「理工类」） */
  examCategory?: string | null
  /** 考试年份（由 examDate 推导） */
  examYear?: number | null
}

export interface LoginResponse {
  token: string
  user: UserInfo
}

export interface OptionItem {
  key: string
  text: string
}

export interface KnowledgePointVO {
  id: string
  chapterId: string
  subjectId: string
  name: string
  description: string | null
  sortNo: number
}

export interface ChapterVO {
  id: string
  subjectId: string
  name: string
  description: string | null
  sortNo: number
  knowledgePoints: KnowledgePointVO[]
}

export interface SubjectVO {
  id: string
  name: string
  code: string
  description: string | null
  color: string
  questionCount: number
  chapters: ChapterVO[]
}

export interface QuestionVO {
  id: string
  subjectId: string
  subjectName: string
  chapterId: string
  kpId: string
  kpName: string
  questionType: number
  difficulty: number
  stem: string
  options: OptionItem[]
  tags: string[]
  source: string | null
  favorite: boolean
}

export interface AnswerResult {
  questionId: string
  correct: boolean
  correctAnswer: string
  analysis: string | null
  wrongBookAdded: boolean
  wrongCount: number
  message: string
}

export interface PageResult<T> {
  total: number
  pages: number
  current: number
  size: number
  records: T[]
}

export interface ExamPaper {
  examId: string
  title: string
  count: number
  durationMin: number
  totalScore: number
  startTime: string
  endTime: string
  questions: QuestionVO[]
}

export interface QuestionReview {
  questionId: string
  orderNo: number
  questionType: number
  difficulty: number
  stem: string
  options: OptionItem[]
  userAnswer: string
  correctAnswer: string
  correct: boolean
  score: number
  analysis: string | null
  kpName: string
}

export interface ExamResult {
  examId: string
  title: string
  subjectName: string | null
  totalScore: number
  score: number
  correctCount: number
  totalCount: number
  usedSec: number
  durationMin: number
  startTime: string
  submitTime: string
  details: QuestionReview[]
}

export interface ExamHistory {
  id: string
  title: string
  subjectName: string | null
  totalScore: number
  score: number
  correctCount: number
  totalCount: number
  durationMin: number
  usedSec: number
  status: number
  startTime: string
  submitTime: string | null
}

export interface WrongQuestionVO {
  questionId: string
  questionType: number
  difficulty: number
  stem: string
  options: OptionItem[]
  answer: string
  analysis: string | null
  subjectName: string
  kpName: string
  wrongCount: number
  mastery: number
  status: number
  favorite: boolean
  lastWrongTime: string
  nextReviewTime: string | null
}

export interface FavoriteVO {
  questionId: string
  questionType: number
  difficulty: number
  stem: string
  options: OptionItem[]
  answer: string
  analysis: string | null
  subjectName: string
  kpName: string
  source: string | null
  createTime: string
}

export interface Overview {
  totalAnswered: number
  totalCorrect: number
  accuracy: number
  todayAnswered: number
  todayCorrect: number
  studyDays: number
  consecutiveDays: number
  wrongPending: number
  favoriteCount: number
  examCount: number
  avgExamScore: number
  daysLeft: number
  examDate: string | null
  dailyGoal: number
  todayDone: number
}

export interface SubjectStat {
  subjectId: string
  subjectName: string
  color: string
  totalQuestions: number
  answeredCount: number
  correctCount: number
  accuracy: number
  progress: number
}

export interface KnowledgeStat {
  kpId: string
  kpName: string
  chapterName: string
  subjectId: string
  subjectName: string
  totalCount: number
  correctCount: number
  accuracy: number
  masteryScore: number
  questionCount: number
}

export interface TrendPoint {
  date: string
  total: number
  correct: number
  accuracy: number
}

export interface WeakPoint {
  kpId: string
  kpName: string
  subjectId: string
  subjectName: string
  totalCount: number
  accuracy: number
  masteryScore: number
  suggestion: string
}

export interface Report {
  overview: Overview
  subjectStats: SubjectStat[]
  knowledgeStats: KnowledgeStat[]
  trend: TrendPoint[]
  weakPoints: WeakPoint[]
  suggestions: string[]
}

export interface Recommendation {
  title: string
  description: string
  reasons: string[]
  weakPoints: WeakPoint[]
  dueReviewCount: number
  questions: QuestionVO[]
}

export interface PlanTask {
  id: string
  taskType: string
  title: string
  description: string | null
  targetCount: number
  doneCount: number
  completed: boolean
  actionMode: string
  actionSubjectId: string | null
}

export interface Plan {
  date: string
  daysLeft: number
  examDate: string | null
  completedCount: number
  totalCount: number
  tasks: PlanTask[]
  tips: string[]
}

export interface LeaderboardEntry {
  rank: number
  userId: string
  nickname: string
  score: number
  me: boolean
}

export interface Leaderboard {
  scope: string
  list: LeaderboardEntry[]
  myRank: number | null
  myScore: number
}

export interface AdminQuestion {
  id: string
  subjectId: string
  subjectName: string
  chapterId: string
  chapterName: string
  kpId: string
  kpName: string
  questionType: number
  difficulty: number
  stem: string
  options: OptionItem[]
  answer: string
  analysis: string | null
  tags: string[]
  source: string | null
  status: number
  createTime: string
  updateTime: string
}

export interface QuestionUpsertPayload {
  subjectId: string | null
  chapterId: string | null
  kpId: string | null
  questionType: number
  difficulty: number
  stem: string
  options: OptionItem[]
  answer: string
  analysis: string
  tags: string[]
  source: string
  status: number
}

export interface AdminUser {
  id: string
  username: string
  nickname: string
  role: string
  status: number
  examDate: string | null
  targetMajor: string | null
  dailyGoal: number
  createTime: string
}

export interface ImportResult {
  imported: number
  skipped: number
  errors: string[]
}

export interface AdminOverview {
  totalUsers: number
  studentCount: number
  teacherCount: number
  adminCount: number
  activeUsers: number
  disabledUsers: number
  subjectCount: number
  questionCount: number
  activeQuestionCount: number
  examCount: number
  studyRecordCount: number
  avgExamScore: number
}

export interface UserCreatePayload {
  username: string
  password: string
  nickname?: string
  role: string
  examDate?: string | null
  targetMajor?: string
  dailyGoal?: number
  /** 考试年份（学生）：后端自动换算考试日期 */
  examYear?: number | null
}

export interface SubjectQuestionStat {
  subjectId: string
  subjectName: string
  color: string
  totalCount: number
  activeCount: number
  offlineCount: number
}

export interface RecentExam {
  id: string
  studentName: string
  username: string
  subjectName: string
  title: string
  score: number
  correctCount: number
  totalCount: number
  submitTime: string | null
}

export interface TeacherOverview {
  totalQuestions: number
  activeQuestions: number
  offlineQuestions: number
  subjectCount: number
  studentCount: number
  examCount: number
  avgExamScore: number
  subjectStats: SubjectQuestionStat[]
  recentExams: RecentExam[]
}

export interface StudentLearn {
  id: string
  username: string
  nickname: string
  status: number
  targetMajor: string | null
  examDate: string | null
  totalAnswered: number
  totalCorrect: number
  accuracy: number
  examCount: number
  avgExamScore: number
  wrongPending: number
  lastStudyTime: string | null
  createTime: string
}

export interface StudentDetail {
  student: StudentLearn
  report: Report
}

export interface TeacherExam {
  id: string
  userId: string
  studentName: string
  username: string
  subjectName: string
  title: string
  totalCount: number
  correctCount: number
  totalScore: number
  score: number
  usedSec: number
  durationMin: number
  startTime: string
  submitTime: string | null
}

export interface Notice {
  id: string
  title: string
  content: string
  type: string
  targetRole: string
  creatorName: string
  topFlag: number
  read: boolean
  readCount: number
  canEdit: boolean
  createTime: string
}

export interface NoticePublishPayload {
  title: string
  content: string
  type: string
  targetRole: string
  topFlag: number
  status: number
}

export interface OperationLog {
  id: string
  userId: string | null
  username: string
  role: string
  module: string
  action: string
  target: string
  detail: string
  ip: string | null
  createTime: string
}

export interface OperationLog {
  id: string
  userId: string | null
  username: string
  role: string
  module: string
  action: string
  target: string
  detail: string
  ip: string | null
  createTime: string
}

export interface Paper {
  id: string
  title: string
  subjectId: string
  subjectName: string
  paperType: string
  durationMin: number
  totalScore: number
  questionCount: number
  description: string | null
}

export interface ExamMajor {
  id: string
  category: string
  name: string
  majors: string
  exam1SubjectId: string | null
  exam1Name: string
  exam2SubjectId: string | null
  exam2Name: string
}

/* ---------- 报考大类（注册下拉选择 / 内容过滤依据） ---------- */
export interface CategorySubject {
  id: string
  name: string
  /** 是否公共文化课（政治 / 英语） */
  publicCourse: boolean
}

export interface MajorCategory {
  category: string
  /** 可报具体专业数量 */
  majorCount: number
  /** 对照表中的专业门类行数 */
  rowCount: number
  /** 该大类下全部可报具体专业 */
  majors: string[]
  /** 该大类对应的考试科目（公共课在前） */
  subjects: CategorySubject[]
}

/* ---------- 班级 / 作业（业务闭环） ---------- */
export interface ClassVO {
  id: string
  name: string
  description: string | null
  teacherName: string
  teacherId: string
  studentCount: number
  createTime: string
}

export interface StudentBrief {
  id: string
  username: string
  nickname: string | null
  targetMajor: string | null
  classId: string | null
  className: string | null
  status: number
}

export interface TeacherAssignment {
  id: string
  title: string
  description: string | null
  classId: string
  className: string
  subjectName: string
  totalCount: number
  totalScore: number
  studentCount: number
  submittedCount: number
  avgScore: number
  dueTime: string
  status: number
  createTime: string
}

export interface AssignmentSubmission {
  studentId: string
  studentName: string
  username: string
  score: number
  correctCount: number
  totalCount: number
  submitTime: string | null
  status: number
}

export interface StudentAssignment {
  id: string
  title: string
  description: string | null
  teacherName: string
  subjectName: string
  totalCount: number
  totalScore: number
  dueTime: string
  submitted: boolean
  score: number | null
  correctCount: number | null
  submitTime: string | null
  overdue: boolean
}

export interface AssignmentDetail {
  id: string
  title: string
  description: string | null
  teacherName: string
  subjectName: string
  totalCount: number
  totalScore: number
  dueTime: string
  submitted: boolean
  score: number | null
  correctCount: number | null
  submitTime: string | null
  overdue: boolean
  questions: QuestionVO[]
}

export interface AssignmentResult {
  score: number
  totalScore: number
  correctCount: number
  totalCount: number
  message: string
}
