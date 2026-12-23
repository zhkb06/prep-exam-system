<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { EChartsOption } from 'echarts'
import {
  ArrowRight,
  BookOpenCheck,
  CircleCheck,
  FileText,
  LibraryBig,
  RefreshCw,
  Sparkles,
  Target,
  Trophy,
  Users,
} from 'lucide-vue-next'
import ChartBox from '@/components/ChartBox.vue'
import KnowledgeSkyline from '@/components/KnowledgeSkyline.vue'
import type { SkyNode } from '@/components/skyline'
import { teacherApi } from '@/api'
import type { TeacherOverview } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'

const router = useRouter()
const auth = useAuthStore()
const toast = useToast()

const loading = ref(true)
const data = ref<TeacherOverview | null>(null)

const subjectChartHeight = computed(() => `${Math.max(280, (data.value?.subjectStats?.length || 0) * 22 + 56)}px`)

const subjectOption = computed<EChartsOption>(() => {
  const stats = [...(data.value?.subjectStats || [])].sort((a, b) => b.totalCount - a.totalCount)
  const short = (n: string) =>
    ({ '高等数学（一）': '高数(一)', '高等数学（二）': '高数(二)', '信息技术概论': '信息技术', '外语专业综合（英语）': '外语综合', '中国近现代史纲要': '近现代史', '园林花卉学': '园林花卉', '动物生物化学': '动物生化', '教育心理学': '教育心理', '新媒体概论': '新媒体', '人体解剖学': '人体解剖', '解剖生理学': '解剖生理', '艺术概论': '艺术概论' } as Record<string, string>)[n] || n
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { top: 0, right: 0, itemWidth: 10, itemHeight: 10, textStyle: { color: '#7a8ca0', fontSize: 12 } },
    grid: { left: 8, right: 20, top: 30, bottom: 4, containLabel: true },
    xAxis: {
      type: 'value',
      minInterval: 1,
      splitLine: { lineStyle: { color: '#e7edf3' } },
      axisLabel: { color: '#7a8ca0', fontSize: 11 },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: stats.map((s) => short(s.subjectName)),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#44596e', fontSize: 11 },
    },
    series: [
      {
        name: '已上架', type: 'bar', stack: 'total', barWidth: 12,
        data: stats.map((s, i) => ({ value: s.activeCount, itemStyle: { color: s.color || ['#2777b5', '#2777b5', '#d9820f', '#ec4899', '#149a72'][i % 5], borderRadius: [0, 3, 3, 0] } })),
      },
      {
        name: '已下架', type: 'bar', stack: 'total', barWidth: 12,
        data: stats.map((s) => ({ value: s.offlineCount, itemStyle: { color: '#f0a6a0', borderRadius: [0, 3, 3, 0] } })),
      },
    ],
  }
})

const skylineNodes = computed<SkyNode[]>(() => (data.value?.subjectStats || []).map(s => ({
  id: s.subjectId,
  name: s.subjectName,
  subjectName: s.subjectName,
  color: s.color,
  masteryScore: s.totalCount ? Math.round((s.activeCount / s.totalCount) * 1000) / 10 : 0,
  totalCount: s.totalCount,
  activeCount: s.activeCount,
  offlineCount: s.offlineCount,
})))

function onSkylineSelect(node: SkyNode) {
  router.push({ path: '/teacher/questions', query: { subjectId: node.id } })
}


async function load() {
  loading.value = true
  try { data.value = await teacherApi.overview() } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">教学工作台</h1>
        <p class="page-subtitle">教师端职责：题库建设、学生学情跟踪、模考成绩观察</p>
      </div>
      <button class="btn btn-outline" :disabled="loading" @click="load"><RefreshCw :size="15" /> 刷新数据</button>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载教学数据…</div>
    <template v-else-if="data">
      <section class="hero-card">
        <div>
          <div class="hello">{{ auth.user?.nickname || '老师' }}，欢迎回到教师端 👋</div>
          <h2>把题库维护好，把学生进步看得见</h2>
          <p>当前共 {{ data.activeQuestions }} 道上架题目、{{ data.studentCount }} 名学生，已完成 {{ data.examCount }} 次模拟考试。</p>
          <div class="hero-actions">
            <button class="btn btn-primary btn-lg" @click="router.push('/teacher/questions')"><LibraryBig :size="17" /> 去题库管理</button>
            <button class="btn btn-outline btn-lg" @click="router.push('/teacher/students')"><Users :size="17" /> 查看学生学情</button>
          </div>
        </div>
        <div class="hero-badge"><BookOpenCheck :size="34" /><span>教师端<br />TEACHER</span></div>
      </section>

      <section class="stats-grid">
        <div class="stat-card"><div class="stat-icon indigo"><LibraryBig :size="20" /></div><div><div class="stat-label">题目总数</div><div class="stat-value">{{ data.totalQuestions }}<small> 题</small></div><div class="stat-sub">已上架 {{ data.activeQuestions }} 题</div></div></div>
        <div class="stat-card"><div class="stat-icon amber"><FileText :size="20" /></div><div><div class="stat-label">已下架题目</div><div class="stat-value">{{ data.offlineQuestions }}<small> 题</small></div><div class="stat-sub">不在练习与组卷中展示</div></div></div>
        <div class="stat-card"><div class="stat-icon green"><Users :size="20" /></div><div><div class="stat-label">学生人数</div><div class="stat-value">{{ data.studentCount }}<small> 人</small></div><div class="stat-sub">学情数据实时统计</div></div></div>
        <div class="stat-card"><div class="stat-icon violet"><Trophy :size="20" /></div><div><div class="stat-label">模考均分</div><div class="stat-value">{{ data.avgExamScore }}<small> 分</small></div><div class="stat-sub">共 {{ data.examCount }} 次已交卷</div></div></div>
      </section>

      <section class="teacher-grid">
        <div class="card">
          <div class="card-head"><div class="card-title"><Target :size="18" /> 各科目题目分布</div><span class="badge badge-primary">共 {{ data.subjectCount }} 个科目</span></div>
          <ChartBox v-if="data.subjectStats.length" :option="subjectOption" :height="subjectChartHeight" />
          <div v-else class="empty"><FileText :size="30" /><span>暂无科目与题目数据</span></div>
        </div>
        <div class="card duty-card">
          <div class="card-head"><div class="card-title"><CircleCheck :size="18" /> 职责边界</div></div>
          <div class="duty-item"><b>题库维护</b><span>按科目/章节/知识点新增、编辑、上下架与批量导入题目，即时影响学生练习与智能组卷。</span></div>
          <div class="duty-item"><b>学情跟踪</b><span>查看每位学生的答题量、正确率、模考成绩与薄弱知识点，只读，不修改学生数据。</span></div>
          <div class="duty-item"><b>成绩观察</b><span>查看全平台模拟考试记录，用于调整教学与组卷重点。</span></div>
          <div class="duty-item muted"><b>不涉及</b><span>账号创建、角色分配、账号启停属于管理员端职责；教师端不做这些操作。</span></div>
        </div>
      </section>

      <div class="card galaxy-card">
        <div class="card-head">
          <div class="card-title"><Sparkles :size="18" /> 3D 题库楼群</div>
          <span class="muted" style="font-size: 12.5px">每个柱体是一个科目，柱高代表题目数量、颜色代表科目；悬浮查看上架/下架，点击柱体直达该科目题目列表</span>
        </div>
        <KnowledgeSkyline :nodes="skylineNodes" mode="catalog" height="360px" @select="onSkylineSelect" />
      </div>

      <div class="card">
        <div class="card-head">
          <div class="card-title"><Sparkles :size="18" /> 最近模拟考试</div>
          <button class="btn btn-sm btn-outline" @click="router.push({ path: '/teacher/students', query: { tab: 'exams' } })">查看全部 <ArrowRight :size="14" /></button>
        </div>
        <div v-if="data.recentExams.length" class="table-wrap">
          <table class="table">
            <thead><tr><th>学生</th><th>试卷</th><th>科目</th><th>得分</th><th>答对</th><th>交卷时间</th></tr></thead>
            <tbody>
              <tr v-for="e in data.recentExams" :key="e.id">
                <td><b>{{ e.studentName }}</b><div class="muted sub-name">@{{ e.username }}</div></td>
                <td>{{ e.title }}</td><td>{{ e.subjectName }}</td>
                <td><b style="color: var(--brand-700)">{{ e.score }}</b></td>
                <td>{{ e.correctCount }} / {{ e.totalCount }}</td>
                <td class="muted">{{ formatDateTime(e.submitTime) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="empty"><Trophy :size="30" /><span>暂无模考记录，学生完成模拟考试后这里会自动更新</span></div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.hero-card { display: flex; align-items: center; justify-content: space-between; gap: 24px; padding: 28px 30px; border-radius: 22px; background: radial-gradient(circle at 85% 15%, rgba(39,119,181,.15), transparent 45%), linear-gradient(120deg, #eef5fb, #f8f7ff 60%, #fff); border: 1px solid #d9e6f2; }
.hello { font-size: 14px; color: var(--brand-700); font-weight: 600; }
.hero-card h2 { font-size: 25px; font-weight: 750; margin-top: 6px; }
.hero-card p { font-size: 14px; color: var(--text-2); margin-top: 8px; }
.hero-actions { display: flex; gap: 12px; margin-top: 20px; flex-wrap: wrap; }
.hero-badge { width: 110px; height: 110px; border-radius: 24px; background: linear-gradient(135deg, #2777b5, #3d86c0); color: #fff; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px; font-size: 12px; text-align: center; line-height: 1.3; box-shadow: 0 12px 28px rgba(39,119,181,.28); }
.stats-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 16px; }
.stat-card { display: flex; align-items: center; gap: 14px; background: #fff; border: 1px solid var(--border); border-radius: 18px; padding: 20px; box-shadow: var(--shadow-sm); }
.stat-icon { width: 46px; height: 46px; border-radius: 14px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.stat-icon.indigo { background: #eef5fb; color: #1b5e9e; }
.stat-icon.amber { background: #fef6e7; color: #b45309; }
.stat-icon.green { background: #e9f7f1; color: #0f7b5a; }
.stat-icon.violet { background: #eef5fb; color: #2777b5; }
.stat-label { font-size: 13px; color: var(--text-2); }
.stat-value { font-size: 25px; font-weight: 750; line-height: 1.25; }
.stat-value small { font-size: 13px; font-weight: 400; color: var(--text-3); }
.stat-sub { font-size: 12px; color: var(--text-3); }
.teacher-grid { display: grid; grid-template-columns: 1.4fr 1fr; gap: 18px; }
.duty-card { display: flex; flex-direction: column; gap: 12px; }
.duty-item { padding: 12px 14px; border-radius: 12px; background: #f7fafd; border: 1px solid #edf3f9; display: flex; flex-direction: column; gap: 4px; }
.duty-item b { font-size: 13.5px; }
.duty-item span { font-size: 12.5px; color: var(--text-2); line-height: 1.6; }
.duty-item.muted { background: #f6f6f8; }
.duty-item.muted b { color: var(--text-2); }
.sub-name { font-size: 11px; margin-top: 2px; }
@media (max-width: 1100px) { .stats-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } .teacher-grid { grid-template-columns: 1fr; } }
@media (max-width: 640px) { .stats-grid { grid-template-columns: 1fr; } .hero-card { flex-direction: column; align-items: flex-start; } }
</style>
