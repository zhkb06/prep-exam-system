<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Activity,
  BookOpenCheck,
  CheckCircle2,
  CircleAlert,
  RefreshCw,
  ShieldCheck,
  UserCog,
  Users,
} from 'lucide-vue-next'
import { adminApi } from '@/api'
import type { AdminOverview } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import { useToast } from '@/composables/useToast'

const router = useRouter()
const auth = useAuthStore()
const toast = useToast()

const loading = ref(true)
const data = ref<AdminOverview | null>(null)

const roleRows = [
  { name: '学生端', scope: '智能刷题、模拟考试、错题本、收藏夹、学情分析、学习计划', icon: BookOpenCheck, color: '#1b5e9e' },
  { name: '教师端', scope: '题库管理、教学工作台、学生学情、模考记录（只读）', icon: Users, color: '#2777b5' },
  { name: '管理员端', scope: '系统概览、用户创建、角色分配、启停与密码重置', icon: ShieldCheck, color: '#2777b5' },
]

async function load() {
  loading.value = true
  try { data.value = await adminApi.overview() } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">系统概览</h1>
        <p class="page-subtitle">管理员端职责：账号与角色治理、系统运行总览</p>
      </div>
      <button class="btn btn-outline" :disabled="loading" @click="load"><RefreshCw :size="15" /> 刷新数据</button>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载系统数据…</div>
    <template v-else-if="data">
      <section class="hero-card">
        <div>
          <div class="hello">{{ auth.user?.nickname || '管理员' }}，欢迎回到管理员端</div>
          <h2>管好账号与权限，保障三端各司其职</h2>
          <p>系统共有 {{ data.totalUsers }} 个账号（{{ data.studentCount }} 学生 / {{ data.teacherCount }} 教师 / {{ data.adminCount }} 管理员），{{ data.activeUsers }} 个正常、{{ data.disabledUsers }} 个已禁用。</p>
          <div class="hero-actions">
            <button class="btn btn-primary btn-lg" @click="router.push('/admin/users')"><UserCog :size="17" /> 进入用户与角色</button>
          </div>
        </div>
        <div class="hero-badge"><ShieldCheck :size="34" /><span>管理员端<br />ADMIN</span></div>
      </section>

      <section class="stats-grid">
        <div class="stat-card"><div class="stat-icon indigo"><Users :size="20" /></div><div><div class="stat-label">学生账号</div><div class="stat-value">{{ data.studentCount }}<small> 人</small></div><div class="stat-sub">使用的是学生端功能</div></div></div>
        <div class="stat-card"><div class="stat-icon violet"><UserCog :size="20" /></div><div><div class="stat-label">教师账号</div><div class="stat-value">{{ data.teacherCount }}<small> 人</small></div><div class="stat-sub">负责题库与教学管理</div></div></div>
        <div class="stat-card"><div class="stat-icon green"><BookOpenCheck :size="20" /></div><div><div class="stat-label">题库规模</div><div class="stat-value">{{ data.activeQuestionCount }}<small> / {{ data.questionCount }} 题</small></div><div class="stat-sub">上架 / 全部题目</div></div></div>
        <div class="stat-card"><div class="stat-icon amber"><Activity :size="20" /></div><div><div class="stat-label">系统活跃度</div><div class="stat-value">{{ data.studyRecordCount }}<small> 条</small></div><div class="stat-sub">累计答题记录 · 模考 {{ data.examCount }} 次</div></div></div>
      </section>

      <section class="admin-grid">
        <div class="card">
          <div class="card-head"><div class="card-title"><ShieldCheck :size="18" /> 三端职责边界</div><span class="badge badge-primary">角色隔离</span></div>
          <div v-for="r in roleRows" :key="r.name" class="role-row">
            <div class="role-icon" :style="{ background: r.color + '15', color: r.color }"><component :is="r.icon" :size="20" /></div>
            <div><div class="role-name">{{ r.name }}</div><div class="role-scope">{{ r.scope }}</div></div>
          </div>
          <div class="note"><CircleAlert :size="15" /> 菜单、路由与后端接口均按角色隔离；越权访问返回 403，学生无法进入教师/管理员端。</div>
        </div>

        <div class="card">
          <div class="card-head"><div class="card-title"><CheckCircle2 :size="18" /> 系统健康</div></div>
          <div class="health-row"><span>科目数量</span><b>{{ data.subjectCount }}</b></div>
          <div class="health-row"><span>题目总数 / 上架</span><b>{{ data.questionCount }} / {{ data.activeQuestionCount }}</b></div>
          <div class="health-row"><span>已交卷考试</span><b>{{ data.examCount }} 次</b></div>
          <div class="health-row"><span>模考平均分</span><b>{{ data.avgExamScore }} 分</b></div>
          <div class="health-row"><span>答题记录</span><b>{{ data.studyRecordCount }} 条</b></div>
          <div class="health-row"><span>账号状态</span><b>{{ data.activeUsers }} 正常 / {{ data.disabledUsers }} 禁用</b></div>
          <div class="note green"><CheckCircle2 :size="15" /> 题库、学情等教学内容由教师端维护，管理员不直接改动。</div>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.hero-card { display: flex; align-items: center; justify-content: space-between; gap: 24px; padding: 28px 30px; border-radius: 22px; background: radial-gradient(circle at 85% 15%, rgba(39,119,181,.15), transparent 45%), linear-gradient(120deg, #eef5fb, #f7f5ff 60%, #fff); border: 1px solid #d9e6f2; }
.hello { font-size: 14px; color: var(--brand-700); font-weight: 600; }
.hero-card h2 { font-size: 25px; font-weight: 750; margin-top: 6px; }
.hero-card p { font-size: 14px; color: var(--text-2); margin-top: 8px; }
.hero-actions { margin-top: 20px; }
.hero-badge { width: 110px; height: 110px; border-radius: 24px; background: linear-gradient(135deg, #1b5e9e, #2777b5); color: #fff; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px; font-size: 12px; text-align: center; line-height: 1.3; }
.stats-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 16px; }
.stat-card { display: flex; align-items: center; gap: 14px; background: #fff; border: 1px solid var(--border); border-radius: 18px; padding: 20px; box-shadow: var(--shadow-sm); }
.stat-icon { width: 46px; height: 46px; border-radius: 14px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.stat-icon.indigo { background: #eef5fb; color: #1b5e9e; }
.stat-icon.violet { background: #eef5fb; color: #2777b5; }
.stat-icon.green { background: #e9f7f1; color: #0f7b5a; }
.stat-icon.amber { background: #fef6e7; color: #b45309; }
.stat-label { font-size: 13px; color: var(--text-2); }
.stat-value { font-size: 25px; font-weight: 750; line-height: 1.25; }
.stat-value small { font-size: 13px; font-weight: 400; color: var(--text-3); }
.stat-sub { font-size: 12px; color: var(--text-3); }
.admin-grid { display: grid; grid-template-columns: 1.25fr 1fr; gap: 18px; }
.role-row { display: flex; align-items: center; gap: 12px; padding: 12px; border-radius: 12px; background: #f7fafd; border: 1px solid #edf3f9; margin-bottom: 10px; }
.role-icon { width: 42px; height: 42px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.role-name { font-weight: 650; font-size: 14px; }
.role-scope { font-size: 12.5px; color: var(--text-2); margin-top: 3px; line-height: 1.5; }
.note { display: flex; gap: 7px; align-items: flex-start; margin-top: 12px; padding: 10px 12px; border-radius: 10px; background: #fef6e7; color: #92400e; font-size: 12.5px; line-height: 1.6; }
.note.green { background: #e9f7f1; color: #065f46; }
.health-row { display: flex; justify-content: space-between; padding: 10px 0; border-bottom: 1px dashed #edf2f7; font-size: 13.5px; }
.health-row:last-of-type { border-bottom: none; }
.health-row span { color: var(--text-2); }
@media (max-width: 1100px) { .stats-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } .admin-grid { grid-template-columns: 1fr; } }
@media (max-width: 640px) { .stats-grid { grid-template-columns: 1fr; } }
</style>
