<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import type { EChartsOption } from 'echarts'
import {
  Activity,
  Award,
  BarChart3,
  BookOpenCheck,
  BrainCircuit,
  CircleAlert,
  Lightbulb,
  Radar,
  RefreshCw,
  Sparkles,
  Target,
  TrendingUp,
  Zap,
} from 'lucide-vue-next'
import ChartBox from '@/components/ChartBox.vue'
import KnowledgeSkyline from '@/components/KnowledgeSkyline.vue'
import type { SkyNode } from '@/components/skyline'
import { smartApi } from '@/api'
import type { Report } from '@/api/types'
import { useToast } from '@/composables/useToast'

const router = useRouter()
const toast = useToast()

const loading = ref(true)
const report = ref<Report | null>(null)

const palette = ['#2777b5', '#2777b5', '#d9820f', '#ec4899', '#149a72', '#3d86c0']

function shortName(name: string): string {
  return (
    ({
      政治: '政治',
      英语: '英语',
      '高等数学（一）': '高数(一)',
      信息技术概论: '信息技术',
    } as Record<string, string>)[name] || name
  )
}

const subjectChartHeight = computed(() => `${Math.max(280, (report.value?.subjectStats?.length || 0) * 22 + 56)}px`)

const subjectOption = computed<EChartsOption>(() => {
  const stats = [...(report.value?.subjectStats || [])].sort((a, b) => Number(b.accuracy) - Number(a.accuracy))
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 8, right: 44, top: 16, bottom: 4, containLabel: true },
    xAxis: {
      type: 'value',
      max: 100,
      splitLine: { lineStyle: { color: '#e7edf3' } },
      axisLabel: { color: '#7a8ca0', fontSize: 11, formatter: '{value}%' },
    },
    yAxis: {
      type: 'category',
      inverse: true,
      data: stats.map((s) => shortName(s.subjectName)),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#44596e', fontSize: 11 },
    },
    series: [
      {
        name: '正确率',
        type: 'bar',
        barWidth: 12,
        data: stats.map((s, i) => ({
          value: Number(s.accuracy),
          itemStyle: { color: s.color || palette[i % palette.length], borderRadius: [0, 4, 4, 0] },
        })),
        label: { show: true, position: 'right', formatter: '{c}%', color: '#44596e', fontSize: 11 },
      },
    ],
  }
})

const trendOption = computed<EChartsOption>(() => {
  const trend = report.value?.trend || []
  return {
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, itemWidth: 10, itemHeight: 10, textStyle: { color: '#7a8ca0', fontSize: 12 } },
    grid: { left: 8, right: 8, top: 32, bottom: 4, containLabel: true },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: trend.map((t) => t.date),
      axisLine: { lineStyle: { color: '#e2e8f0' } },
      axisTick: { show: false },
      axisLabel: { color: '#7a8ca0', fontSize: 11 },
    },
    yAxis: [
      { type: 'value', name: '题数', minInterval: 1, splitLine: { lineStyle: { color: '#e7edf3' } }, axisLabel: { color: '#7a8ca0', fontSize: 11 }, nameTextStyle: { color: '#7a8ca0', fontSize: 11 } },
      { type: 'value', name: '正确率%', min: 0, max: 100, splitLine: { show: false }, axisLabel: { color: '#7a8ca0', fontSize: 11, formatter: '{value}%' }, nameTextStyle: { color: '#7a8ca0', fontSize: 11 } },
    ],
    series: [
      {
        name: '答题数',
        type: 'bar',
        barWidth: 16,
        data: trend.map((t) => t.total),
        itemStyle: { color: '#b8d8f0', borderRadius: [6, 6, 0, 0] },
      },
      {
        name: '正确率',
        type: 'line',
        yAxisIndex: 1,
        smooth: true,
        symbolSize: 7,
        data: trend.map((t) => Number(t.accuracy)),
        lineStyle: { width: 3, color: '#2777b5' },
        itemStyle: { color: '#2777b5', borderColor: '#fff', borderWidth: 2 },
        areaStyle: { color: 'rgba(39,119,181,0.08)' },
      },
    ],
  }
})

// 3D 知识掌握沙盘节点：直接取后端知识库全量知识点统计（含未练习知识点、题库题量、掌握度、正确率）
const skylineNodes = computed<SkyNode[]>(() => (report.value?.knowledgeStats || []).map(k => ({
  id: k.kpId,
  name: k.kpName,
  subjectId: k.subjectId,
  subjectName: k.subjectName,
  masteryScore: Number(k.masteryScore),
  totalCount: k.totalCount,
  correctCount: k.correctCount,
  accuracy: Number(k.accuracy),
  questionCount: k.questionCount,
})))

function onSkylineSelect(node: SkyNode) {
  practiceWeak(node.id, node.subjectId)
}


const radarData = computed(() => {
  const stats = (report.value?.knowledgeStats || []).filter((k) => k.totalCount > 0)
  const sorted = [...stats].sort((a, b) => a.masteryScore - b.masteryScore).slice(0, 6)
  return sorted
})

const radarOption = computed<EChartsOption>(() => {
  const list = radarData.value
  return {
    tooltip: {},
    radar: {
      indicator: list.map((k) => ({ name: k.kpName, max: 100 })),
      radius: '62%',
      splitNumber: 4,
      axisName: { color: '#44596e', fontSize: 11 },
      splitLine: { lineStyle: { color: '#e2e8f0' } },
      splitArea: { areaStyle: { color: ['rgba(39,119,181,0.03)', 'rgba(39,119,181,0.07)'] } },
      axisLine: { lineStyle: { color: '#e0e3f0' } },
    },
    series: [
      {
        type: 'radar',
        data: [
          {
            name: '掌握度',
            value: list.map((k) => Number(k.masteryScore)),
            areaStyle: { color: 'rgba(39,119,181,0.22)' },
            lineStyle: { color: '#2777b5', width: 2.5 },
            itemStyle: { color: '#2777b5' },
          },
        ],
      },
    ],
  }
})

async function load() {
  loading.value = true
  try {
    report.value = await smartApi.report()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function practiceWeak(kpId?: string, subjectId?: string) {
  if (kpId && subjectId) {
    router.push({ path: '/practice', query: { mode: 'chapter', subjectId, kpId, autostart: '1', count: '5' } })
  } else {
    router.push({ path: '/practice', query: { mode: 'smart', subjectId, autostart: '1', count: '10' } })
  }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">学情分析</h1>
        <p class="page-subtitle">基于答题记录与知识点掌握度模型，全面诊断你的备考状态</p>
      </div>
      <button class="btn btn-outline" :disabled="loading" @click="load"><RefreshCw :size="15" /> 刷新数据</button>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 正在分析学情数据…</div>

    <template v-else-if="report">
      <!-- 顶部概览 -->
      <div class="overview-grid">
        <div class="ov-card card">
          <div class="ov-icon indigo"><BookOpenCheck :size="20" /></div>
          <span>累计答题</span>
          <b>{{ report.overview.totalAnswered }} <small>题</small></b>
          <em>答对 {{ report.overview.totalCorrect }} 题</em>
        </div>
        <div class="ov-card card">
          <div class="ov-icon green"><Target :size="20" /></div>
          <span>综合正确率</span>
          <b>{{ report.overview.accuracy }}<small>%</small></b>
          <em>今日 {{ report.overview.todayAnswered }} 题 / 正确 {{ report.overview.todayCorrect }} 题</em>
        </div>
        <div class="ov-card card">
          <div class="ov-icon amber"><Activity :size="20" /></div>
          <span>学习天数</span>
          <b>{{ report.overview.studyDays }} <small>天</small></b>
          <em>连续学习 {{ report.overview.consecutiveDays }} 天</em>
        </div>
        <div class="ov-card card">
          <div class="ov-icon violet"><Award :size="20" /></div>
          <span>模考均分</span>
          <b>{{ report.overview.avgExamScore }} <small>分</small></b>
          <em>已完成 {{ report.overview.examCount }} 次模考</em>
        </div>
      </div>

      <!-- 图表区 -->
      <div class="chart-grid">
        <div class="card">
          <div class="card-head">
            <div class="card-title"><BarChart3 :size="18" /> 各科目正确率</div>
            <span class="badge">共 {{ report.subjectStats.length }} 个科目</span>
          </div>
          <ChartBox :option="subjectOption" :height="subjectChartHeight" />
        </div>
        <div class="card">
          <div class="card-head">
            <div class="card-title"><TrendingUp :size="18" /> 近 7 日学习趋势</div>
            <span class="badge badge-primary">今日 {{ report.overview.todayAnswered }} 题</span>
          </div>
          <ChartBox :option="trendOption" height="270px" />
        </div>
      </div>

      <div class="card galaxy-card">
        <div class="card-head">
          <div class="card-title"><Sparkles :size="18" /> 3D 知识掌握沙盘</div>
          <span class="muted" style="font-size: 12.5px">每个柱体是一个知识点，柱高与颜色表示掌握度（灰色为未练习），按科目分区；点击柱体直接进入专项练习</span>
        </div>
        <KnowledgeSkyline :nodes="skylineNodes" mode="mastery" height="420px" @select="onSkylineSelect" />
      </div>

      <div class="chart-grid-2">
        <div class="card">
          <div class="card-head">
            <div class="card-title"><Radar :size="18" /> 薄弱知识点掌握度雷达</div>
            <span class="muted" style="font-size: 12px">展示掌握度最低的 6 个知识点</span>
          </div>
          <ChartBox v-if="radarData.length >= 3" :option="radarOption" height="300px" />
          <div v-else class="empty">
            <BrainCircuit :size="32" />
            <strong>知识点数据还不足</strong>
            <span>至少练习 3 个不同知识点后，即可生成掌握度雷达图</span>
            <button class="btn btn-primary btn-sm" @click="practiceWeak()">去智能练习</button>
          </div>
        </div>

        <div class="card">
          <div class="card-head">
            <div class="card-title"><Zap :size="18" /> 薄弱点专项突破</div>
            <button class="btn btn-sm btn-primary" @click="practiceWeak()"><BrainCircuit :size="14" /> 智能组题</button>
          </div>
          <div v-if="report.weakPoints.length" class="weak-list">
            <div v-for="w in report.weakPoints" :key="w.kpId" class="weak-card">
              <div class="weak-top">
                <div>
                  <b>{{ w.kpName }}</b>
                  <span class="muted"> · {{ w.subjectName }}</span>
                </div>
                <span class="weak-acc">{{ w.accuracy }}%</span>
              </div>
              <div class="progress red"><span :style="{ width: Math.max(4, Number(w.accuracy)) + '%' }"></span></div>
              <div class="weak-foot">
                <span>掌握分 {{ w.masteryScore }} · 已练 {{ w.totalCount }} 题</span>
                <button class="btn btn-sm btn-outline" @click="practiceWeak(w.kpId, w.subjectId)">专项练习</button>
              </div>
            </div>
          </div>
          <div v-else class="empty">
            <CircleAlert :size="30" />
            <strong>{{ report.overview.totalAnswered === 0 ? '暂无学习数据' : '暂未发现明显薄弱知识点' }}</strong>
            <span>{{ report.overview.totalAnswered === 0 ? '完成几组练习后，这里会显示正确率偏低的知识点' : '保持当前节奏，继续拓展新题和模拟考试' }}</span>
          </div>
        </div>
      </div>

      <!-- 建议 -->
      <div class="card suggest-card">
        <div class="card-head">
          <div class="card-title"><Lightbulb :size="18" /> 个性化学习建议</div>
        </div>
        <div class="suggest-list">
          <div v-for="(s, i) in report.suggestions" :key="i" class="suggest-row">
            <span class="suggest-no">{{ i + 1 }}</span>
            <p>{{ s }}</p>
          </div>
        </div>
      </div>

      <!-- 知识点明细 -->
      <div class="card">
        <div class="card-head">
          <div class="card-title"><BookOpenCheck :size="18" /> 知识点掌握度明细</div>
          <span class="muted" style="font-size: 12.5px">掌握分 = 正确率 × 70% + 题目覆盖率 × 30%</span>
        </div>
        <div v-if="report.knowledgeStats.length" class="table-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>知识点</th>
                <th>所属科目 / 章节</th>
                <th>练习次数</th>
                <th>答对</th>
                <th>正确率</th>
                <th style="min-width: 190px">掌握度</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="k in report.knowledgeStats" :key="k.kpId">
                <td><b>{{ k.kpName }}</b></td>
                <td class="muted">{{ k.subjectName }} / {{ k.chapterName }}</td>
                <td>{{ k.totalCount }}</td>
                <td>{{ k.correctCount }}</td>
                <td>{{ k.accuracy }}%</td>
                <td>
                  <div class="mastery-cell">
                    <div class="progress" :class="Number(k.masteryScore) >= 80 ? 'green' : Number(k.masteryScore) >= 60 ? '' : 'red'">
                      <span :style="{ width: Math.min(100, Number(k.masteryScore)) + '%' }"></span>
                    </div>
                    <span class="mastery-num">{{ k.masteryScore }}</span>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="empty">
          <BrainCircuit :size="32" />
          <strong>还没有知识点统计数据</strong>
          <span>完成任意一次刷题或模拟考试后，这里会自动更新掌握度</span>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.overview-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 16px; }
.ov-card { display: flex; flex-direction: column; gap: 3px; padding: 20px; }
.ov-icon { width: 40px; height: 40px; border-radius: 12px; display: flex; align-items: center; justify-content: center; margin-bottom: 8px; }
.ov-icon.indigo { background: #eef5fb; color: #1b5e9e; }
.ov-icon.green { background: #e9f7f1; color: #0f7b5a; }
.ov-icon.amber { background: #fef6e7; color: #b45309; }
.ov-icon.violet { background: #eef5fb; color: #2777b5; }
.ov-card span { font-size: 12.5px; color: var(--text-3); }
.ov-card b { font-size: 26px; font-weight: 750; letter-spacing: -0.02em; }
.ov-card small { font-size: 13px; font-weight: 400; color: var(--text-3); }
.ov-card em { font-style: normal; font-size: 12px; color: var(--text-2); }
.chart-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 18px; }
.chart-grid-2 { display: grid; grid-template-columns: 1fr 1.05fr; gap: 18px; align-items: stretch; }
.weak-list { display: flex; flex-direction: column; gap: 12px; }
.weak-card { padding: 13px 14px; border: 1px solid #f1e4e4; background: #fffbfb; border-radius: 13px; }
.weak-top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; font-size: 14px; }
.weak-acc { font-weight: 750; color: #c2372c; }
.weak-foot { display: flex; justify-content: space-between; align-items: center; margin-top: 9px; font-size: 12px; color: var(--text-3); gap: 8px; flex-wrap: wrap; }
.suggest-card { background: linear-gradient(140deg, #ffffff, #f8f7ff); }
.suggest-list { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.suggest-row { display: flex; gap: 10px; padding: 11px 13px; border-radius: 11px; background: #fff; border: 1px solid #edf3f9; }
.suggest-no { width: 22px; height: 22px; border-radius: 7px; background: var(--brand-600); color: #fff; font-size: 12px; font-weight: 650; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.suggest-row p { font-size: 13px; color: var(--text-2); line-height: 1.65; }
.mastery-cell { display: flex; align-items: center; gap: 8px; }
.mastery-cell .progress { flex: 1; }
.mastery-num { font-size: 12px; font-weight: 650; color: var(--text-2); width: 34px; text-align: right; }
@media (max-width: 1100px) {
  .overview-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .chart-grid, .chart-grid-2 { grid-template-columns: 1fr; }
}
@media (max-width: 640px) {
  .overview-grid { grid-template-columns: 1fr; }
  .suggest-list { grid-template-columns: 1fr; }
}
</style>
