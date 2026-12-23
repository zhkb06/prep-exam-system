import { createRouter, createWebHistory } from 'vue-router'
import { TOKEN_KEY } from '@/api/http'
import { roleHome } from '@/utils/role'

function storedRole(): string | null {
  try {
    const raw = localStorage.getItem('prep_user')
    return raw ? ((JSON.parse(raw) as { role?: string }).role || null) : null
  } catch {
    return null
  }
}

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/Login.vue'),
      meta: { public: true, title: '登录' },
    },
    {
      path: '/',
      component: () => import('@/components/AppLayout.vue'),
      children: [
        // ---------------- 学生端 ----------------
        {
          path: '',
          name: 'dashboard',
          component: () => import('@/views/Dashboard.vue'),
          meta: { title: '学习概览', role: 'student' },
        },
        {
          path: 'practice',
          name: 'practice',
          component: () => import('@/views/Practice.vue'),
          meta: { title: '智能刷题', role: 'student' },
        },
        {
          path: 'exam',
          name: 'exam',
          component: () => import('@/views/Exam.vue'),
          meta: { title: '模拟考试', role: 'student' },
        },
        {
          path: 'wrong',
          name: 'wrong',
          component: () => import('@/views/WrongBook.vue'),
          meta: { title: '错题本', role: 'student' },
        },
        {
          path: 'favorites',
          name: 'favorites',
          component: () => import('@/views/Favorites.vue'),
          meta: { title: '收藏夹', role: 'student' },
        },
        {
          path: 'analysis',
          name: 'analysis',
          component: () => import('@/views/Analysis.vue'),
          meta: { title: '学情分析', role: 'student' },
        },
        {
          path: 'plan',
          name: 'plan',
          component: () => import('@/views/Plan.vue'),
          meta: { title: '学习计划', role: 'student' },
        },
        {
          path: 'knowledge',
          name: 'knowledge',
          component: () => import('@/views/Knowledge.vue'),
          meta: { title: '知识点', role: 'student' },
        },
        {
          path: 'assignments',
          name: 'student-assignments',
          component: () => import('@/views/StudentAssignments.vue'),
          meta: { title: '我的作业', role: 'student' },
        },
        // ---------------- 教师端 ----------------
        {
          path: 'teacher',
          name: 'teacher-dashboard',
          component: () => import('@/views/teacher/TeacherDashboard.vue'),
          meta: { title: '教学工作台', role: 'teacher' },
        },
        {
          path: 'teacher/questions',
          name: 'teacher-questions',
          component: () => import('@/views/teacher/TeacherQuestions.vue'),
          meta: { title: '题库管理', role: 'teacher' },
        },
        {
          path: 'teacher/students',
          name: 'teacher-students',
          component: () => import('@/views/teacher/TeacherStudents.vue'),
          meta: { title: '学生学情', role: 'teacher' },
        },
        {
          path: 'teacher/classes',
          name: 'teacher-classes',
          component: () => import('@/views/teacher/TeacherClasses.vue'),
          meta: { title: '班级管理', role: 'teacher' },
        },
        {
          path: 'teacher/assignments',
          name: 'teacher-assignments',
          component: () => import('@/views/teacher/TeacherAssignments.vue'),
          meta: { title: '作业管理', role: 'teacher' },
        },
        // ---------------- 管理员端 ----------------
        {
          path: 'admin',
          name: 'admin-dashboard',
          component: () => import('@/views/admin/AdminDashboard.vue'),
          meta: { title: '系统概览', role: 'admin' },
        },
        {
          path: 'admin/users',
          name: 'admin-users',
          component: () => import('@/views/admin/AdminUsers.vue'),
          meta: { title: '用户与角色', role: 'admin' },
        },
        {
          path: 'admin/classes',
          name: 'admin-classes',
          component: () => import('@/views/admin/AdminClasses.vue'),
          meta: { title: '班级管理', role: 'admin' },
        },
        // ---------------- 通用 ----------------
        {
          path: 'notices',
          name: 'notices',
          component: () => import('@/views/Notices.vue'),
          meta: { title: '通知公告', role: 'student' },
        },
        {
          path: 'teacher/notices',
          name: 'teacher-notices',
          component: () => import('@/views/NoticeManager.vue'),
          meta: { title: '公告管理', role: 'teacher' },
        },
        {
          path: 'admin/notices',
          name: 'admin-notices',
          component: () => import('@/views/NoticeManager.vue'),
          meta: { title: '公告管理', role: 'admin' },
        },
        {
          path: 'admin/operations',
          name: 'admin-operations',
          component: () => import('@/views/admin/AdminOperations.vue'),
          meta: { title: '操作日志', role: 'admin' },
        },
        {
          path: 'materials',
          name: 'materials',
          component: () => import('@/views/Materials.vue'),
          meta: { title: '备考资料' },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/Profile.vue'),
          meta: { title: '个人设置' },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
})

router.beforeEach((to) => {
  const token = localStorage.getItem(TOKEN_KEY)
  const role = storedRole() || 'student'
  if (to.meta.public) {
    if (to.path === '/login' && token) {
      return { path: roleHome(role) }
    }
    return true
  }
  if (!token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  const required = to.meta.role as string | undefined
  if (required && required !== role) {
    // 各端各司其职：访问不属于自己角色的页面时回到本角色首页
    return { path: roleHome(role) }
  }
  return true
})

export default router
