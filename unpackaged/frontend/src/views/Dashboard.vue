<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { EChartsOption } from 'echarts'
import {
  ArrowRight,
  CalendarCheck2,
  CheckCircle2,
  ClipboardList,
  Clock,
  Flame,
  ListChecks,
  NotebookPen,
  Target,
  Timer,
  TrendingUp,
} from 'lucide-vue-next'
import ChartBox from '@/components/ChartBox.vue'
import { assignmentApi, smartApi } from '@/api'
import type { Plan, Report, StudentAssignment } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import { useCatalogStore } from '@/stores/catalog'
import { useToast } from '@/composables/useToast'

const router = useRouter()
const auth = useAuthStore()
const catalog = useCatalogStore()
const toast = useToast()

const loading = ref(true)
const report = ref<Report | null>(null)
const plan = ref<Plan | null>(null)
const assignments = ref<StudentAssignment[]>([])

const greeting = computed(() => {
  const h = new Date().getHours()
  if (h < 6) return '夜深了'
  if (h < 12) return '早上好'
  if (h < 14) return '中午好'
  if (h < 18) return '下午好'
  return '晚上好'
})

const overview = computed(() => report.value?.overview)
const weakPoints = computed(() => (report.value?.weakPoints || []).slice(0, 4))
const pendingAssignments = computed(() => assignments.value.filter((a) => !a.submitted && !a.overdue).slice(0, 3))

// 报考大类（由注册时选择的大类 / 具体专业解析得到）：首页科目与系统内容都按大类展示
const myCategory = computed(() => catalog.myCategory)
const specificMajor = computed(() => catalog.mySpecificMajor)
const mySubjects = computed(() => (myCategory.value?.subjects || []).map((s) => ({
  id: s.id,
  name: s.name,
  publicCourse: s.publicCourse,
})))

const trendOption = computed<EChartsOption>(() => {
  const trend = report.value?.trend || []
  return {
    tooltip: { trigger: 'axis', backgroundColor: '#101c2b', borderWidth: 0, textStyle: { color: '#fff', fontSize: 12 } },
    grid: { left: 6, right: 6, top: 26, bottom: 2, containLabel: true },
    legend: { top: 0, right: 0, itemWidth: 9, itemHeight: 9, textStyle: { color: '#7a8ca0', fontSize: 11 } },
    xAxis: {
      type: 'category',
      data: trend.map((t) => t.date.slice(5)),
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisTick: { show: false },
      axisLabel: { color: '#7a8ca0', fontSize: 11 },
    },
    yAxis: [
      { type: 'value', splitLine: { lineStyle: { color: '#edf2f7' } }, axisLabel: { color: '#7a8ca0', fontSize: 11 }, minInterval: 1 },
      { type: 'value', min: 0, max: 100, splitLine: { show: false }, axisLabel: { color: '#7a8ca0', fontSize: 11, formatter: '{value}%' } },
    ],
    series: [
      { name: '答题数', type: 'bar', barWidth: 14, data: trend.map((t) => t.total), itemStyle: { color: '#b8d8f0', borderRadius: [3, 3, 0, 0] } },
      {
        name: '正确率',
        type: 'line',
        yAxisIndex: 1,
        smooth: true,
        symbolSize: 6,
        data: trend.map((t) => Number(t.accuracy)),
        lineStyle: { width: 2, color: '#1b5e9e' },
        itemStyle: { color: '#1b5e9e', borderColor: '#fff', borderWidth: 2 },
      },
    ],
  }
})

async function load() {
  loading.value = true
  try {
    const [r, p] = await Promise.all([smartApi.report(), smartApi.todayPlan()])
    report.value = r
    plan.value = p
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void load()
  // 大类目录 / 作业加载失败不影响学情
  void catalog.ensure().catch(() => {})
  void assignmentApi.studentList().then((asg) => { assignments.value = asg }).catch(() => {})
})

function goPractice(mode = 'smart') {
  router.push({ path: '/practice', query: { mode, autostart: '1' } })
}

function goMySubject(item: { id: string }) {
  router.push({ path: '/practice', query: { mode: 'chapter', subjectId: item.id } })
}

function goTask(t: Plan['tasks'][number]) {
  router.push({ path: '/practice', query: { mode: t.actionMode || 'smart', autostart: '1', subjectId: t.actionSubjectId || undefined } })
}
</script>

<template>
  <div class="page">
    <div v-if="loading" class="loading-box"><span class="spinner"></span> 正在加载学情数据…</div>

    <template v-else-if="overview">
      <!-- 顶部：问候 + 倒计时 -->
      <section class="hero-strip">
        <div class="hero-main">
          <h1 class="hero-title">{{ greeting }}，{{ auth.user?.nickname || auth.user?.username }}</h1>
          <p class="hero-desc">
            <template v-if="myCategory">
              报考大类：{{ myCategory.category }}<template v-if="specificMajor"> · 目标专业：{{ specificMajor }}</template>
            </template>
            <template v-else>还未设置报考大类，<router-link to="/profile" class="hero-link">去设置 →</router-link></template>
            <span class="hero-dot">·</span>
            今日已刷 <b class="num">{{ overview.todayAnswered }}</b> 题 / 目标 {{ overview.dailyGoal }} 题
          </p>
          <div class="hero-actions">
            <button class="btn btn-primary" type="button" @click="goPractice('smart')">
              <Target :size="15" /> 开始今日刷题
            </button>
            <button class="btn btn-outline" type="button" @click="router.push('/exam')">
              <Timer :size="15" /> 套卷模考
            </button>
            <button class="btn btn-ghost" type="button" @click="router.push('/assignments')">
              <ClipboardList :size="15" /> 我的作业
              <span v-if="pendingAssignments.length" class="badge badge-amber">{{ pendingAssignments.length }}</span>
            </button>
          </div>
        </div>
        <div v-if="overview.examDate" class="hero-count" :title="`${overview.examDate.slice(0, 4)} 年考试时间由系统按年份自动判定`">
          <div class="count-label">{{ overview.examDate.slice(0, 4) }} 年考试倒计时</div>
          <div class="count-num">{{ overview.daysLeft }}<small> 天</small></div>
          <div class="count-date">{{ overview.examDate }} · 系统自动判定</div>
        </div>
        <router-link v-else to="/profile" class="hero-count hero-count-empty">
          <div class="count-label">设置考试年份</div>
          <div class="count-num">—</div>
          <div class="count-date">去个人设置 →</div>
        </router-link>
      </section>

      <!-- 我的考试科目 -->
      <div v-if="mySubjects.length" class="subject-chips">
        <span class="muted" style="font-size: 12.5px">我的考试科目</span>
        <button v-for="s in mySubjects" :key="s.id" type="button" class="subject-chip" @click="goMySubject(s)">
          <b>{{ s.name }}</b><span>{{ s.publicCourse ? '公共课' : '专业课' }}</span>
        </button>
      </div>

      <!-- KPI -->
      <section class="kpi-grid">
        <button class="kpi" type="button" @click="router.push('/analysis')">
          <div class="kpi-top"><ListChecks :size="16" /> 累计刷题</div>
          <div class="kpi-value">{{ overview.totalAnswered }}<small> 题</small></div>
          <div class="kpi-sub">今日 {{ overview.todayAnswered }} 题</div>
        </button>
        <button class="kpi" type="button" @click="router.push('/analysis')">
          <div class="kpi-top"><Target :size="16" /> 总体正确率</div>
          <div class="kpi-value">{{ overview.accuracy }}<small>%</small></div>
          <div class="kpi-sub">答对 {{ overview.totalCorrect }} 题</div>
        </button>
        <button class="kpi" type="button" @click="router.push('/plan')">
          <div class="kpi-top"><Flame :size="16" /> 连续学习</div>
          <div class="kpi-value">{{ overview.consecutiveDays }}<small> 天</small></div>
          <div class="kpi-sub">累计学习 {{ overview.studyDays }} 天</div>
        </button>
        <button class="kpi kpi-warn" type="button" @click="router.push('/wrong')">
          <div class="kpi-top"><NotebookPen :size="16" /> 待复习错题</div>
          <div class="kpi-value">{{ overview.wrongPending }}<small> 道</small></div>
          <div class="kpi-sub">收藏 {{ overview.favoriteCount }} · 模考 {{ overview.examCount }} 次</div>
        </button>
      </section>

      <!-- 主体两栏 -->
      <div class="dash-cols">
        <div class="dash-left">
          <div class="card">
            <div class="card-head">
              <div class="card-title"><CalendarCheck2 :size="16" /> 今日学习任务 <span class="card-sub">{{ plan?.completedCount || 0 }} / {{ plan?.totalCount || 0 }}</span></div>
              <router-link to="/plan" class="card-link">全部计划 →</router-link>
            </div>
            <div v-if="plan && plan.tasks.length" class="task-list">
              <div v-for="t in plan.tasks" :key="t.id" class="task-item" :class="{ done: t.completed }">
                <div class="task-icon"><CheckCircle2 v-if="t.completed" :size="17" /><Clock v-else :size="17" /></div>
                <div class="task-body">
                  <div class="task-title">{{ t.title }}</div>
                  <div class="task-desc">{{ t.description }}</div>
                  <div v-if="t.targetCount > 0" class="progress"><span :style="{ width: Math.min(100, (t.doneCount / t.targetCount) * 100) + '%' }"></span></div>
                </div>
                <button class="btn btn-sm" :class="t.completed ? 'btn-ghost' : 'btn-outline'" type="button" @click="goTask(t)">
                  {{ t.completed ? '再练一组' : t.doneCount > 0 ? '继续' : '去完成' }}
                </button>
              </div>
            </div>
            <div v-else class="empty" style="padding: 22px">今日暂无学习任务</div>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title"><TrendingUp :size="16" /> 近 7 日学习趋势</div>
              <span class="card-sub">答题量与正确率</span>
            </div>
            <ChartBox :option="trendOption" height="200px" />
          </div>
        </div>

        <div class="dash-right">
          <div class="card">
            <div class="card-head">
              <div class="card-title"><ClipboardList :size="16" /> 待完成作业</div>
              <router-link to="/assignments" class="card-link">全部 →</router-link>
            </div>
            <div v-if="pendingAssignments.length" class="asg-list">
              <router-link v-for="a in pendingAssignments" :key="a.id" to="/assignments" class="asg-item">
                <div class="asg-main">
                  <div class="asg-title">{{ a.title }}</div>
                  <div class="asg-meta">{{ a.subjectName || '综合' }} · {{ a.totalCount }} 题 · 截止 {{ a.dueTime.slice(5, 16) }}</div>
                </div>
                <ArrowRight :size="15" class="asg-arrow" />
              </router-link>
            </div>
            <div v-else class="empty" style="padding: 18px; font-size: 12.5px">暂无待完成作业</div>
          </div>

          <div class="card">
            <div class="card-head">
              <div class="card-title"><Target :size="16" /> 薄弱知识点</div>
              <router-link to="/analysis" class="card-link">学情 →</router-link>
            </div>
            <div v-if="weakPoints.length" class="weak-list">
              <div v-for="w in weakPoints" :key="w.kpId" class="weak-item">
                <div class="weak-main">
                  <div class="weak-name">{{ w.kpName }}</div>
                  <div class="weak-sub">{{ w.subjectName }} · 正确率 {{ w.accuracy }}%</div>
                </div>
                <span class="badge badge-red">掌握度 {{ w.masteryScore }}</span>
              </div>
            </div>
            <div v-else class="empty" style="padding: 18px; font-size: 12.5px">暂无薄弱数据</div>
          </div>
        </div>
      </div>
    </template>

    <div v-else class="card empty">
      <strong>学情数据加载失败</strong>
      <button class="btn btn-primary btn-sm" @click="load">重新加载</button>
    </div>
  </div>
</template>

<style scoped>
.hero-strip {
  display: flex; align-items: center; justify-content: space-between; gap: 20px;
  background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg);
  padding: 20px 22px; flex-wrap: wrap;
}
.hero-main { min-width: 0; }
.hero-title { font-size: 22px; font-weight: 700; color: var(--text-1); letter-spacing: -0.01em; }
.hero-desc { margin-top: 4px; font-size: 13px; color: var(--text-2); }
.hero-desc b { color: var(--text-1); }
.hero-link { color: var(--brand-600); font-weight: 500; }
.hero-dot { margin: 0 8px; color: var(--ink-300); }
.hero-actions { display: flex; gap: 8px; margin-top: 12px; flex-wrap: wrap; }
.hero-count {
  min-width: 124px; text-align: center; padding: 12px 18px;
  background: var(--accent-50); border-radius: var(--radius-md); color: var(--accent-600);
  text-decoration: none;
}
.count-label { font-size: 12px; }
.count-num { font-size: 34px; font-weight: 700; line-height: 1.25; font-variant-numeric: tabular-nums; }
.count-num small { font-size: 13px; font-weight: 500; }
.count-date { font-size: 11.5px; color: var(--accent-600); opacity: 0.8; }

.subject-chips { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.subject-chip {
  display: inline-flex; align-items: center; gap: 6px; height: 28px; padding: 0 10px;
  border: 1px solid var(--border); background: var(--surface); border-radius: var(--radius-md);
  cursor: pointer; font-size: 12.5px; color: var(--text-2);
}
.subject-chip b { color: var(--brand-700); font-weight: 600; }
.subject-chip:hover { border-color: var(--brand-300); background: var(--brand-50); }

.kpi-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.kpi {
  text-align: left; background: var(--surface); border: 1px solid var(--border);
  border-radius: var(--radius-lg); padding: 14px 16px; cursor: pointer; transition: border-color 0.15s;
}
.kpi:hover { border-color: var(--brand-300); }
.kpi-top { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--text-3); }
.kpi-top svg { color: var(--brand-500); }
.kpi-value { font-size: 26px; font-weight: 700; color: var(--text-1); line-height: 1.3; margin-top: 4px; font-variant-numeric: tabular-nums; }
.kpi-value small { font-size: 12.5px; font-weight: 400; color: var(--text-3); }
.kpi-sub { font-size: 12px; color: var(--text-3); margin-top: 2px; }
.kpi-warn .kpi-top svg { color: var(--accent-600); }
.kpi-warn:hover { border-color: var(--accent-500); }

.dash-cols { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr); gap: 16px; align-items: start; }
.dash-left, .dash-right { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
.card-link { font-size: 12.5px; color: var(--brand-600); }
.card-link:hover { text-decoration: underline; }

.task-list { display: flex; flex-direction: column; }
.task-item { display: flex; align-items: center; gap: 10px; padding: 10px 0; border-bottom: 1px solid var(--ink-100); }
.task-item:last-child { border-bottom: none; padding-bottom: 0; }
.task-icon { color: var(--text-3); flex-shrink: 0; }
.task-item.done .task-icon { color: var(--success-500); }
.task-body { flex: 1; min-width: 0; }
.task-title { font-size: 13.5px; font-weight: 600; color: var(--text-1); }
.task-item.done .task-title { color: var(--text-3); }
.task-desc { font-size: 12.5px; color: var(--text-3); margin: 2px 0 6px; }
.task-body .progress { height: 4px; }

.asg-list { display: flex; flex-direction: column; }
.asg-item { display: flex; align-items: center; gap: 8px; padding: 9px 0; border-bottom: 1px solid var(--ink-100); }
.asg-item:last-child { border-bottom: none; }
.asg-main { flex: 1; min-width: 0; }
.asg-title { font-size: 13.5px; font-weight: 600; color: var(--text-1); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.asg-meta { font-size: 12px; color: var(--text-3); margin-top: 2px; }
.asg-arrow { color: var(--text-3); flex-shrink: 0; }
.asg-item:hover .asg-title { color: var(--brand-700); }
.asg-item:hover .asg-arrow { color: var(--brand-600); }

.weak-list { display: flex; flex-direction: column; }
.weak-item { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 8px 0; border-bottom: 1px solid var(--ink-100); }
.weak-item:last-child { border-bottom: none; }
.weak-name { font-size: 13px; font-weight: 600; color: var(--text-1); }
.weak-sub { font-size: 12px; color: var(--text-3); margin-top: 1px; }

@media (max-width: 1080px) {
  .kpi-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .dash-cols { grid-template-columns: 1fr; }
}
@media (max-width: 620px) {
  .hero-title { font-size: 19px; }
  .kpi-grid { grid-template-columns: 1fr 1fr; }
}
</style>
