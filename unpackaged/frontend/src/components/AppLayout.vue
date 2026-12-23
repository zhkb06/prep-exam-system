<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  BarChart3,
  Bell,
  BellRing,
  BookOpenCheck,
  CalendarCheck2,
  ChevronDown,
  ChevronRight,
  ClipboardList,
  FileText,
  Flame,
  GraduationCap,
  LayoutDashboard,
  LibraryBig,
  LogOut,
  Menu,
  NotebookPen,
  PencilLine,
  School,
  Settings,
  Star,
  Timer,
  Users,
  X,
} from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { useToast } from '@/composables/useToast'
import { roleHomeLabel } from '@/utils/role'
import { noticeApi } from '@/api'
import type { Notice } from '@/api/types'
import Modal from '@/components/Modal.vue'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const toast = useToast()

const mobileOpen = ref(false)
const menuOpen = ref(false)
const noticePanelOpen = ref(false)
const noticeList = ref<Notice[]>([])
const unreadCount = ref(0)
const noticeDetailOpen = ref(false)
const noticeDetail = ref<Notice | null>(null)

const noticeRoute = computed(() => role.value === 'teacher' ? '/teacher/notices' : role.value === 'admin' ? '/admin/notices' : '/notices')

async function refreshNotices() {
  try {
    const [count, list] = await Promise.all([noticeApi.unreadCount(), noticeApi.latest(5)])
    unreadCount.value = count
    noticeList.value = list
  } catch {
    // 通知中心读取失败不阻断页面
  }
}

async function openNotice(n: Notice) {
  noticePanelOpen.value = false
  noticeDetail.value = n
  noticeDetailOpen.value = true
  if (!n.read) {
    try { await noticeApi.markRead(n.id); n.read = true; await refreshNotices() } catch { /* 忽略 */ }
  }
}

let noticeTimer = 0
onMounted(() => {
  void refreshNotices()
  noticeTimer = window.setInterval(() => { void refreshNotices() }, 30000)
})
onBeforeUnmount(() => { if (noticeTimer) window.clearInterval(noticeTimer) })

const pageTitle = computed(() => (route.meta.title as string) || '专升本智能备考系统')

const daysLeft = computed(() => {
  const examDate = auth.user?.examDate
  if (!examDate) return null
  const target = new Date(`${examDate}T00:00:00`)
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const diff = Math.ceil((target.getTime() - today.getTime()) / 86400000)
  return diff
})

const role = computed(() => auth.user?.role || 'student')

const roleLabel = computed(() => role.value === 'teacher' ? '教师端' : role.value === 'admin' ? '管理端' : '学生端')

const roleText = computed(() => {
  if (role.value === 'teacher') return '教师 · 教学管理'
  if (role.value === 'admin') return '管理员 · 系统治理'
  const category = auth.user?.examCategory
  if (category) return `${category} · 考生`
  return auth.user?.targetMajor || '专升本考生'
})

/** 考试年份（由考试日期推导，用于倒计时文案） */
const examYear = computed(() => {
  const u = auth.user
  if (!u) return null
  if (u.examYear) return u.examYear
  return u.examDate ? Number(u.examDate.slice(0, 4)) : null
})

const navGroups = computed(() => {
  if (role.value === 'teacher') {
    return [
      {
        label: '教学',
        items: [
          { name: '教学工作台', path: '/teacher', icon: BookOpenCheck },
          { name: '班级管理', path: '/teacher/classes', icon: School },
          { name: '作业管理', path: '/teacher/assignments', icon: ClipboardList },
        ],
      },
      {
        label: '资源',
        items: [
          { name: '题库管理', path: '/teacher/questions', icon: LibraryBig },
          { name: '学生学情', path: '/teacher/students', icon: Users },
          { name: '备考资料', path: '/materials', icon: FileText },
          { name: '公告管理', path: '/teacher/notices', icon: Bell },
        ],
      },
    ]
  }
  if (role.value === 'admin') {
    return [
      {
        label: '系统',
        items: [
          { name: '系统概览', path: '/admin', icon: LayoutDashboard },
          { name: '用户与角色', path: '/admin/users', icon: Users },
          { name: '班级管理', path: '/admin/classes', icon: School },
          { name: '备考资料', path: '/materials', icon: FileText },
          { name: '公告管理', path: '/admin/notices', icon: Bell },
          { name: '操作日志', path: '/admin/operations', icon: NotebookPen },
        ],
      },
    ]
  }
  return [
    {
      label: '备考',
      items: [
        { name: '学习概览', path: '/', icon: LayoutDashboard },
        { name: '我的作业', path: '/assignments', icon: ClipboardList },
        { name: '智能刷题', path: '/practice', icon: PencilLine },
        { name: '模拟考试', path: '/exam', icon: Timer },
        { name: '错题本', path: '/wrong', icon: NotebookPen },
        { name: '知识点', path: '/knowledge', icon: BookOpenCheck },
      ],
    },
    {
      label: '成长',
      items: [
        { name: '学情分析', path: '/analysis', icon: BarChart3 },
        { name: '学习计划', path: '/plan', icon: CalendarCheck2 },
        { name: '收藏夹', path: '/favorites', icon: Star },
        { name: '备考资料', path: '/materials', icon: FileText },
        { name: '通知公告', path: '/notices', icon: Bell },
      ],
    },
  ]
})

const rootPaths = new Set(['/', '/teacher', '/admin'])
function isActive(path: string): boolean {
  if (rootPaths.has(path)) return route.path === path
  return route.path === path || route.path.startsWith(`${path}/`)
}

watch(
  () => route.fullPath,
  () => {
    mobileOpen.value = false
    menuOpen.value = false
    noticePanelOpen.value = false
    void refreshNotices()
  },
)

async function handleLogout() {
  await auth.logout()
  toast.success('已安全退出')
  router.push('/login')
}
</script>

<template>
  <div class="shell">
    <div v-if="mobileOpen" class="sidebar-mask" @click="mobileOpen = false"></div>
    <aside class="sidebar" :class="{ open: mobileOpen }">
      <div class="brand">
        <div class="brand-logo"><GraduationCap :size="20" /></div>
        <div class="brand-text">
          <div class="brand-name">专升本智备考</div>
          <div class="brand-sub">{{ roleHomeLabel(auth.user?.role) }} · 2026 河北</div>
        </div>
        <button class="mobile-close" type="button" aria-label="关闭菜单" @click="mobileOpen = false"><X :size="18" /></button>
      </div>

      <nav class="nav" aria-label="主导航">
        <div v-for="group in navGroups" :key="group.label" class="nav-group">
          <div class="nav-label">{{ group.label }}</div>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{ active: isActive(item.path) }"
          >
            <component :is="item.icon" :size="17" />
            <span>{{ item.name }}</span>
          </router-link>
        </div>
      </nav>

      <div class="sidebar-foot">
        <template v-if="role === 'student'">
          <div v-if="daysLeft !== null" class="countdown-chip" :class="{ urgent: daysLeft !== null && daysLeft <= 30 && daysLeft >= 0 }">
            <Flame :size="15" />
            <template v-if="daysLeft > 0">距 {{ examYear }} 年考试还有 <b>{{ daysLeft }}</b> 天</template>
            <template v-else-if="daysLeft === 0">今天就是 {{ examYear }} 年考试日</template>
            <template v-else>{{ examYear }} 年考试已结束</template>
          </div>
          <router-link v-else to="/profile" class="countdown-chip muted">
            <Flame :size="15" /> 设置考试年份 →
          </router-link>
        </template>
        <div v-else-if="role === 'teacher'" class="countdown-chip plain">
          <BookOpenCheck :size="15" /> 负责班级、作业与学情跟踪
        </div>
        <div v-else class="countdown-chip plain">
          <Settings :size="15" /> 负责账号、班级与系统治理
        </div>
      </div>
    </aside>

    <section class="main">
      <header class="topbar">
        <div class="topbar-left">
          <button class="menu-btn" type="button" aria-label="打开菜单" @click="mobileOpen = true"><Menu :size="19" /></button>
          <div class="crumb">
            <span class="crumb-role">{{ roleLabel }}</span>
            <ChevronRight :size="13" class="crumb-sep" />
            <span class="crumb-page">{{ pageTitle }}</span>
          </div>
        </div>
        <div class="topbar-right">
          <div class="notice-box">
            <button class="bell-btn" type="button" aria-label="通知中心" @click.stop="noticePanelOpen = !noticePanelOpen">
              <Bell :size="18" />
              <span v-if="unreadCount > 0" class="bell-badge">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
            </button>
            <div v-if="noticePanelOpen" class="notice-panel" @click.stop>
              <div class="np-head">
                <div class="np-title"><BellRing :size="15" /> 通知中心</div>
                <span v-if="unreadCount > 0" class="badge badge-red">{{ unreadCount }} 条未读</span>
              </div>
              <div v-if="noticeList.length" class="np-list">
                <div v-for="n in noticeList" :key="n.id" class="np-item" :class="{ unread: !n.read }" @click="openNotice(n)">
                  <div class="np-item-title">
                    <span v-if="!n.read" class="np-dot"></span>{{ n.title }}
                  </div>
                  <div class="np-item-desc">{{ n.content }}</div>
                  <div class="np-item-time">{{ formatDateTime(n.createTime) }} · {{ n.creatorName }}</div>
                </div>
              </div>
              <div v-else class="np-empty">暂无通知</div>
              <router-link :to="noticeRoute" class="np-more" @click="noticePanelOpen = false">查看全部公告 →</router-link>
            </div>
          </div>

          <div class="user-box" @click="menuOpen = !menuOpen">
            <div class="avatar">{{ (auth.user?.nickname || auth.user?.username || '备').slice(0, 1) }}</div>
            <div class="user-meta">
              <div class="user-name">{{ auth.user?.nickname || auth.user?.username }}</div>
              <div class="user-role">{{ roleText }}</div>
            </div>
            <ChevronDown :size="15" class="user-arrow" :class="{ open: menuOpen }" />
            <div v-if="menuOpen" class="user-menu" @click.stop>
              <router-link to="/profile" class="user-menu-item"><Settings :size="15" /> 个人设置</router-link>
              <button type="button" class="user-menu-item danger" @click="handleLogout"><LogOut :size="15" /> 退出登录</button>
            </div>
          </div>
        </div>
      </header>
      <main class="content">
        <router-view />
      </main>
    </section>

    <Modal v-model="noticeDetailOpen" title="公告详情" width="620px">
      <template v-if="noticeDetail">
        <h2 class="nd-title">{{ noticeDetail.title }}</h2>
        <div class="nd-meta"><span class="badge badge-primary">{{ noticeDetail.type }}</span><span class="muted">{{ noticeDetail.creatorName }} · {{ formatDateTime(noticeDetail.createTime) }}</span></div>
        <div class="nd-content">{{ noticeDetail.content }}</div>
      </template>
      <template #footer><button class="btn btn-primary" @click="noticeDetailOpen = false">我知道了</button></template>
    </Modal>
  </div>
</template>

<style scoped>
.shell { display: flex; min-height: 100vh; }

/* ---------- 侧栏：浅色、克制、留白 ---------- */
.sidebar {
  width: 232px;
  flex-shrink: 0;
  background: var(--surface);
  border-right: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  padding: 16px 12px 14px;
  position: sticky;
  top: 0;
  height: 100vh;
  overflow-y: auto;
  z-index: 50;
}
.brand { display: flex; align-items: center; gap: 10px; padding: 2px 6px 18px; border-bottom: 1px solid var(--border); margin-bottom: 14px; }
.brand-logo {
  width: 34px; height: 34px; border-radius: 9px;
  background: var(--brand-600);
  display: flex; align-items: center; justify-content: center;
  color: #fff; flex-shrink: 0;
}
.brand-text { min-width: 0; }
.brand-name { font-size: 15px; font-weight: 700; color: var(--text-1); letter-spacing: 0.01em; line-height: 1.3; }
.brand-sub { font-size: 11px; color: var(--text-3); letter-spacing: 0.02em; margin-top: 1px; }
.mobile-close { display: none; margin-left: auto; background: transparent; border: none; color: var(--text-2); cursor: pointer; }

.nav { flex: 1; display: flex; flex-direction: column; gap: 14px; }
.nav-label { font-size: 11px; font-weight: 600; letter-spacing: 0.08em; color: var(--text-3); padding: 0 10px 5px; }
.nav-item {
  position: relative;
  display: flex; align-items: center; gap: 9px;
  height: 37px; padding: 0 10px;
  border-radius: var(--radius-md);
  color: var(--text-2);
  font-size: 13.5px; font-weight: 500;
  transition: background 0.14s, color 0.14s;
  margin-bottom: 2px;
}
.nav-item svg { flex-shrink: 0; color: var(--text-3); transition: color 0.14s; }
.nav-item:hover { background: var(--surface-3); color: var(--text-1); }
.nav-item:hover svg { color: var(--text-2); }
.nav-item.active { background: var(--brand-50); color: var(--brand-700); font-weight: 600; }
.nav-item.active svg { color: var(--brand-600); }
.nav-item.active::before {
  content: ''; position: absolute; left: -12px; top: 8px; bottom: 8px;
  width: 3px; border-radius: 0 3px 3px 0; background: var(--brand-600);
}

.sidebar-foot { padding-top: 12px; border-top: 1px solid var(--border); }
.countdown-chip {
  display: flex; align-items: center; gap: 6px;
  padding: 9px 10px; border-radius: var(--radius-md);
  background: var(--accent-50); color: var(--accent-600);
  font-size: 12.5px; line-height: 1.4;
}
.countdown-chip b { font-size: 15px; font-weight: 700; margin: 0 1px; font-variant-numeric: tabular-nums; }
.countdown-chip.urgent { background: var(--accent-100); }
.countdown-chip.muted { background: var(--surface-3); color: var(--text-2); }
.countdown-chip.plain { background: var(--surface-2); color: var(--text-2); border: 1px solid var(--border); }

/* ---------- 主区 ---------- */
.main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.topbar {
  height: 56px;
  padding: 0 24px;
  display: flex; align-items: center; justify-content: space-between;
  background: rgba(255, 255, 255, 0.9);
  backdrop-filter: blur(8px);
  border-bottom: 1px solid var(--border);
  position: sticky; top: 0; z-index: 30;
}
.topbar-left { display: flex; align-items: center; gap: 10px; }
.menu-btn { display: none; border: 1px solid var(--border); background: var(--surface); border-radius: var(--radius-md); width: 34px; height: 34px; align-items: center; justify-content: center; cursor: pointer; color: var(--text-1); }
.crumb { display: flex; align-items: center; gap: 6px; font-size: 13px; }
.crumb-role { color: var(--text-3); }
.crumb-sep { color: var(--ink-300); }
.crumb-page { color: var(--text-1); font-weight: 600; }

.topbar-right { display: flex; align-items: center; gap: 8px; }
.notice-box { position: relative; }
.bell-btn { position: relative; width: 34px; height: 34px; border-radius: var(--radius-md); border: 1px solid var(--border); background: var(--surface); color: var(--text-2); display: inline-flex; align-items: center; justify-content: center; cursor: pointer; transition: all 0.14s; }
.bell-btn:hover { color: var(--brand-600); border-color: var(--brand-300); background: var(--brand-50); }
.bell-badge { position: absolute; top: -5px; right: -5px; min-width: 16px; height: 16px; border-radius: 999px; background: var(--danger-500); color: #fff; font-size: 10px; font-weight: 700; display: flex; align-items: center; justify-content: center; padding: 0 4px; border: 2px solid #fff; }

.user-box { position: relative; display: flex; align-items: center; gap: 8px; padding: 4px 8px 4px 4px; border-radius: var(--radius-md); cursor: pointer; transition: background 0.14s; }
.user-box:hover { background: var(--surface-3); }
.avatar { width: 30px; height: 30px; border-radius: 50%; background: var(--brand-600); color: #fff; display: flex; align-items: center; justify-content: center; font-weight: 600; font-size: 13px; flex-shrink: 0; }
.user-meta { line-height: 1.25; }
.user-name { font-size: 13px; font-weight: 600; color: var(--text-1); }
.user-role { font-size: 11px; color: var(--text-3); max-width: 120px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.user-arrow { color: var(--text-3); transition: transform 0.15s; }
.user-arrow.open { transform: rotate(180deg); }
.user-menu { position: absolute; right: 0; top: calc(100% + 6px); width: 160px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); box-shadow: var(--shadow-md); padding: 5px; z-index: 60; }
.user-menu-item { display: flex; align-items: center; gap: 8px; width: 100%; border: none; background: transparent; text-align: left; padding: 8px 9px; border-radius: var(--radius-sm); font-size: 13px; color: var(--text-1); cursor: pointer; }
.user-menu-item:hover { background: var(--surface-3); }
.user-menu-item.danger { color: var(--danger-600); }
.user-menu-item.danger:hover { background: var(--danger-50); }

.notice-panel { position: absolute; right: 0; top: calc(100% + 8px); width: 330px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-xl); box-shadow: var(--shadow-lg); z-index: 70; overflow: hidden; }
.np-head { display: flex; align-items: center; justify-content: space-between; padding: 12px 14px; border-bottom: 1px solid var(--border); }
.np-title { display: flex; align-items: center; gap: 6px; font-weight: 600; font-size: 13.5px; color: var(--text-1); }
.np-list { max-height: 320px; overflow-y: auto; }
.np-item { padding: 11px 14px; border-bottom: 1px solid var(--ink-100); cursor: pointer; transition: background 0.12s; }
.np-item:hover { background: var(--surface-2); }
.np-item.unread { background: var(--brand-50); }
.np-item-title { font-size: 13px; font-weight: 600; display: flex; align-items: center; gap: 6px; color: var(--text-1); }
.np-dot { width: 6px; height: 6px; border-radius: 50%; background: var(--danger-500); flex-shrink: 0; }
.np-item-desc { font-size: 12px; color: var(--text-2); margin-top: 3px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.np-item-time { font-size: 11px; color: var(--text-3); margin-top: 3px; }
.np-empty { padding: 26px 14px; text-align: center; color: var(--text-3); font-size: 13px; }
.np-more { display: block; text-align: center; padding: 10px; font-size: 12.5px; color: var(--brand-600); border-top: 1px solid var(--border); }
.np-more:hover { background: var(--brand-50); }

.content { padding: 20px 24px 36px; max-width: 1320px; width: 100%; margin: 0 auto; }
.sidebar-mask { display: none; }

.nd-title { font-size: 18px; font-weight: 700; color: var(--text-1); }
.nd-meta { display: flex; align-items: center; gap: 8px; margin: 8px 0 12px; font-size: 12.5px; }
.nd-content { white-space: pre-wrap; line-height: 1.85; background: var(--surface-2); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 14px; font-size: 14px; color: var(--text-1); }

@media (max-width: 960px) {
  .sidebar { position: fixed; left: 0; top: 0; transform: translateX(-100%); transition: transform 0.22s ease; box-shadow: var(--shadow-lg); }
  .sidebar.open { transform: translateX(0); }
  .sidebar-mask { display: block; position: fixed; inset: 0; background: rgba(16, 28, 43, 0.42); z-index: 40; }
  .mobile-close { display: inline-flex; }
  .menu-btn { display: inline-flex; }
  .topbar { padding: 0 14px; }
  .content { padding: 14px 14px 28px; }
  .user-meta { display: none; }
}
</style>
