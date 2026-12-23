import { del, get, post, put } from './http'
import type {
  AdminOverview,
  AdminQuestion,
  AdminUser,
  AssignmentDetail,
  AssignmentResult,
  AssignmentSubmission,
  ClassVO,
  StudentAssignment,
  StudentBrief,
  TeacherAssignment,
  Notice,
  NoticePublishPayload,
  OperationLog,
  StudentDetail,
  StudentLearn,
  TeacherExam,
  TeacherOverview,
  UserCreatePayload,
  AnswerResult,
  ExamHistory,
  ExamPaper,
  ExamResult,
  ExamMajor,
  FavoriteVO,
  MajorCategory,
  Paper,
  ImportResult,
  Leaderboard,
  LoginResponse,
  Overview,
  PageResult,
  Plan,
  PlanTask,
  QuestionReview,
  QuestionUpsertPayload,
  QuestionVO,
  Recommendation,
  Report,
  SubjectVO,
  UserInfo,
  WrongQuestionVO,
} from './types'

export const authApi = {
  login: (data: { username: string; password: string }) => post<LoginResponse>('/auth/login', data),
  register: (data: {
    username: string
    password: string
    nickname?: string
    examDate?: string | null
    targetMajor?: string
    examYear?: number | null
  }) => post<LoginResponse>('/auth/register', data),
  logout: () => post<void>('/auth/logout'),
  me: () => get<UserInfo>('/auth/me'),
  updateProfile: (data: {
    nickname?: string
    examDate?: string | null
    targetMajor?: string
    dailyGoal?: number
    examYear?: number | null
  }) => put<UserInfo>('/auth/profile', data),
  changePassword: (data: { oldPassword: string; newPassword: string }) =>
    put<void>('/auth/password', data),
}

export const metaApi = {
  subjects: () => get<SubjectVO[]>('/meta/subjects'),
  majors: () => get<ExamMajor[]>('/meta/majors'),
  categories: () => get<MajorCategory[]>('/meta/categories'),
}

export const practiceApi = {
  questions: (params: {
    subjectId?: string
    chapterId?: string
    kpId?: string
    mode: string
    count?: number
  }) => get<QuestionVO[]>('/practice/questions', params),
  submit: (data: { questionId: string; userAnswer: string; durationSec: number; mode: string }) =>
    post<AnswerResult>('/practice/submit', data),
}

export const examApi = {
  start: (data: { subjectId: string; count: number; durationMin: number; title?: string }) =>
    post<ExamPaper>('/exams/start', data),
  submit: (id: string, answers: { questionId: string; userAnswer: string }[]) =>
    post<ExamResult>(`/exams/${id}/submit`, { answers }),
  history: (page = 1, size = 5) =>
    get<PageResult<ExamHistory>>('/exams/history', { page, size }),
  detail: (id: string) => get<ExamResult>(`/exams/${id}`),
  papers: (subjectId?: string) => get<Paper[]>('/exams/papers', subjectId ? { subjectId } : undefined),
  startPaper: (paperId: string) => post<ExamPaper>(`/exams/papers/${paperId}/start`),
}

export const wrongApi = {
  list: (params: { page?: number; size?: number; subjectId?: string; status?: number }) =>
    get<PageResult<WrongQuestionVO>>('/wrong-questions', params),
  due: (limit = 20) => get<WrongQuestionVO[]>('/wrong-questions/due', { limit }),
  mastered: (questionId: string) => post<void>(`/wrong-questions/${questionId}/mastered`),
  remove: (questionId: string) => del<void>(`/wrong-questions/${questionId}`),
}

export const favoriteApi = {
  list: (params: { page?: number; size?: number; subjectId?: string }) =>
    get<PageResult<FavoriteVO>>('/favorites', params),
  add: (questionId: string) => post<void>(`/favorites/${questionId}`),
  remove: (questionId: string) => del<void>(`/favorites/${questionId}`),
}

export const smartApi = {
  overview: () => get<Overview>('/smart/overview'),
  report: () => get<Report>('/smart/report'),
  recommendation: (params?: { subjectId?: string; count?: number }) =>
    get<Recommendation>('/smart/recommendation', params),
  todayPlan: () => get<Plan>('/smart/plan/today'),
  createPlan: (data: { title: string; description?: string; targetCount?: number }) =>
    post<PlanTask>('/smart/plan', data),
  completePlan: (id: string) => post<void>(`/smart/plan/${id}/complete`),
  leaderboard: () => get<Leaderboard>('/smart/leaderboard'),
}

export const teacherApi = {
  overview: () => get<TeacherOverview>('/teacher/overview'),
  questions: (params: {
    page?: number
    size?: number
    subjectId?: string
    questionType?: number
    difficulty?: number
    status?: number
    keyword?: string
  }) => get<PageResult<AdminQuestion>>('/teacher/questions', params),
  createQuestion: (data: QuestionUpsertPayload) => post<AdminQuestion>('/teacher/questions', data),
  updateQuestion: (id: string, data: QuestionUpsertPayload) =>
    put<AdminQuestion>(`/teacher/questions/${id}`, data),
  offlineQuestion: (id: string) => del<void>(`/teacher/questions/${id}`),
  importQuestions: (data: QuestionUpsertPayload[]) =>
    post<ImportResult>('/teacher/questions/import', data),
  students: (params: { page?: number; size?: number; keyword?: string }) =>
    get<PageResult<StudentLearn>>('/teacher/students', params),
  studentReport: (id: string) => get<StudentDetail>(`/teacher/students/${id}/report`),
  exams: (params: { page?: number; size?: number; subjectId?: string; keyword?: string }) =>
    get<PageResult<TeacherExam>>('/teacher/exams', params),
}

export const adminApi = {
  overview: () => get<AdminOverview>('/admin/overview'),
  users: (params: { page?: number; size?: number; keyword?: string; role?: string; status?: number }) =>
    get<PageResult<AdminUser>>('/admin/users', params),
  createUser: (data: UserCreatePayload) => post<AdminUser>('/admin/users', data),
  updateUserRole: (id: string, role: string) => put<AdminUser>(`/admin/users/${id}/role`, { role }),
  updateUserStatus: (id: string, status: number) => put<void>(`/admin/users/${id}/status`, { status }),
  resetPassword: (id: string, newPassword: string) =>
    put<void>(`/admin/users/${id}/password`, { newPassword }),
  deleteUser: (id: string) => del<void>(`/admin/users/${id}`),
  operationLogs: (params: { page?: number; size?: number; module?: string; keyword?: string }) =>
    get<PageResult<OperationLog>>('/admin/operation-logs', params),
}

export type { QuestionReview }

export const noticeApi = {
  list: (params: { page?: number; size?: number; type?: string }) =>
    get<PageResult<Notice>>('/notices', params),
  latest: (limit = 5) => get<Notice[]>('/notices/latest', { limit }),
  unreadCount: () => get<number>('/notices/unread-count'),
  markRead: (id: string) => post<void>(`/notices/${id}/read`),
  readAll: () => post<void>('/notices/read-all'),
  manageList: (params: { page?: number; size?: number; type?: string }, role: 'teacher' | 'admin') =>
    get<PageResult<Notice>>(role === 'teacher' ? '/teacher/notices' : '/admin/notices', params),
  publish: (data: NoticePublishPayload, role: 'teacher' | 'admin') =>
    post<Notice>(role === 'teacher' ? '/teacher/notices' : '/admin/notices', data),
  update: (id: string, data: NoticePublishPayload, role: 'teacher' | 'admin') =>
    put<Notice>(role === 'teacher' ? `/teacher/notices/${id}` : `/admin/notices/${id}`, data),
  offline: (id: string, role: 'teacher' | 'admin') =>
    del<void>(role === 'teacher' ? `/teacher/notices/${id}` : `/admin/notices/${id}`),
}

export const classApi = {
  list: (role: 'teacher' | 'admin') => get<ClassVO[]>(role === 'teacher' ? '/teacher/classes' : '/admin/classes'),
  create: (role: 'teacher' | 'admin', data: { name: string; description?: string }) =>
    post<ClassVO>(role === 'teacher' ? '/teacher/classes' : '/admin/classes', data),
  remove: (role: 'teacher' | 'admin', id: string) => del<void>(`/${role}/classes/${id}`),
  students: (role: 'teacher' | 'admin', id: string) => get<StudentBrief[]>(`/${role}/classes/${id}/students`),
  candidates: (role: 'teacher' | 'admin', id: string) => get<StudentBrief[]>(`/${role}/classes/${id}/candidates`),
  assign: (role: 'teacher' | 'admin', id: string, studentIds: string[]) =>
    post<void>(`/${role}/classes/${id}/students`, { studentIds }),
  removeStudent: (role: 'teacher' | 'admin', id: string, studentId: string) =>
    del<void>(`/${role}/classes/${id}/students/${studentId}`),
}

export const assignmentApi = {
  teacherList: (classId?: string) =>
    get<TeacherAssignment[]>('/teacher/assignments', classId ? { classId } : undefined),
  create: (data: {
    classId: string
    title: string
    description?: string
    subjectId?: string
    chapterId?: string
    paperId?: string
    count?: number
    dueTime: string
  }) => post<TeacherAssignment>('/teacher/assignments', data),
  remove: (id: string) => del<void>(`/teacher/assignments/${id}`),
  submissions: (id: string) => get<AssignmentSubmission[]>(`/teacher/assignments/${id}/submissions`),
  studentList: () => get<StudentAssignment[]>('/student/assignments'),
  studentDetail: (id: string) => get<AssignmentDetail>(`/student/assignments/${id}`),
  submit: (id: string, answers: { questionId: string; userAnswer: string }[]) =>
    post<AssignmentResult>(`/student/assignments/${id}/submit`, { answers }),
}
