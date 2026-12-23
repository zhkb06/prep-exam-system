<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowLeft,
  ArrowRight,
  CheckCircle2,
  Clock,
  FileText,
  History,
  Hourglass,
  ListChecks,
  Play,
  RefreshCw,
  RotateCcw,
  Send,
  Timer,
  Trophy,
} from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import QuestionPanel from '@/components/QuestionPanel.vue'
import { examApi, metaApi } from '@/api'
import type { ExamHistory, ExamPaper, ExamResult, Paper, SubjectVO } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { formatClock, formatDateTime, formatDuration, gradeText } from '@/utils/format'

const router = useRouter()
const toast = useToast()

const meta = ref<SubjectVO[]>([])
const stage = ref<'setup' | 'taking' | 'result'>('setup')
const starting = ref(false)
const submitting = ref(false)
const setup = reactive({ subjectId: '', count: 10, durationMin: 30, title: '' })
const countOptions = [5, 10, 15, 20]
const durationOptions = [10, 15, 30, 45, 60]

const paper = ref<ExamPaper | null>(null)
const answers = ref<Record<string, string>>({})
const currentIdx = ref(0)
const remaining = ref(0)
let ticker: number | undefined

const result = ref<ExamResult | null>(null)
const confirmOpen = ref(false)

const papers = ref<Paper[]>([])
const paperFilter = ref('')
const startingPaperId = ref<string | null>(null)
const loadingPapers = ref(false)

const history = ref<ExamHistory[]>([])
const historyPage = ref(1)
const historySize = 5
const historyPages = ref(1)
const historyTotal = ref(0)
const loadingHistory = ref(false)

const selectedSubject = computed(() => meta.value.find((s) => s.id === setup.subjectId))
const currentQuestion = computed(() => paper.value?.questions[currentIdx.value])
const answeredCount = computed(() => Object.values(answers.value).filter((v) => (v || '').trim() !== '').length)
const unansweredNumbers = computed(() => {
  if (!paper.value) return []
  const nums: number[] = []
  paper.value.questions.forEach((q, i) => {
    if (!(answers.value[q.id] || '').trim()) nums.push(i + 1)
  })
  return nums
})
const scorePct = computed(() => {
  if (!result.value || !result.value.totalScore) return 0
  return Math.min(100, Math.round((Number(result.value.score) / Number(result.value.totalScore)) * 100))
})
const grade = computed(() => {
  const total = Number(result.value?.totalScore || 100)
  return gradeText((Number(result.value?.score || 0) / Math.max(1, total)) * 100)
})

async function loadMeta() {
  try {
    meta.value = await metaApi.subjects()
  } catch (e) {
    toast.error((e as Error).message)
  }
}

async function loadHistory(page = historyPage.value) {
  loadingHistory.value = true
  try {
    const res = await examApi.history(page, historySize)
    history.value = res.records
    historyTotal.value = res.total
    historyPages.value = Math.max(1, res.pages)
    historyPage.value = res.current
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loadingHistory.value = false
  }
}

async function loadPapers() {
  loadingPapers.value = true
  try {
    papers.value = await examApi.papers(paperFilter.value || undefined)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loadingPapers.value = false
  }
}

async function startPaper(p: Paper) {
  startingPaperId.value = p.id
  try {
    const res = await examApi.startPaper(p.id)
    paper.value = res
    answers.value = {}
    currentIdx.value = 0
    result.value = null
    remaining.value = res.durationMin * 60
    stage.value = 'taking'
    window.scrollTo({ top: 0, behavior: 'smooth' })
    startCountdown()
    toast.success(`已开始「${p.title}」，计时开始！`)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    startingPaperId.value = null
  }
}

onMounted(async () => {
  await loadMeta()
  await loadHistory(1)
  await loadPapers()
})

function clampCount() {
  const sub = selectedSubject.value
  if (sub && setup.count > sub.questionCount) {
    const fit = countOptions.filter((c) => c <= sub.questionCount).pop()
    setup.count = fit || sub.questionCount || 5
  }
}

async function startExam() {
  if (!setup.subjectId) {
    toast.info('请选择考试科目')
    return
  }
  const sub = selectedSubject.value
  if (sub && sub.questionCount < setup.count) {
    toast.error(`「${sub.name}」题库仅 ${sub.questionCount} 道题，请减少题目数量`)
    return
  }
  starting.value = true
  try {
    const res = await examApi.start({
      subjectId: setup.subjectId,
      count: setup.count,
      durationMin: setup.durationMin,
      title: setup.title.trim() || undefined,
    })
    paper.value = res
    answers.value = {}
    currentIdx.value = 0
    result.value = null
    remaining.value = res.durationMin * 60
    stage.value = 'taking'
    startCountdown()
    toast.success('试卷已生成，计时开始！')
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    starting.value = false
  }
}

function startCountdown() {
  stopCountdown()
  ticker = window.setInterval(() => {
    remaining.value -= 1
    if (remaining.value <= 0) {
      stopCountdown()
      remaining.value = 0
      toast.info('考试时间到，正在自动交卷…')
      doSubmit()
    }
  }, 1000)
}
function stopCountdown() {
  if (ticker) {
    window.clearInterval(ticker)
    ticker = undefined
  }
}
onBeforeUnmount(stopCountdown)

function updateAnswer(val: string) {
  const q = currentQuestion.value
  if (!q) return
  answers.value = { ...answers.value, [q.id]: val }
}

function goQuestion(i: number) {
  if (i >= 0 && paper.value && i < paper.value.questions.length) currentIdx.value = i
}

function goNext() {
  if (paper.value && currentIdx.value < paper.value.questions.length - 1) currentIdx.value += 1
  else confirmOpen.value = true
}

async function doSubmit() {
  if (submitting.value || !paper.value) return
  confirmOpen.value = false
  submitting.value = true
  stopCountdown()
  try {
    const payload = paper.value.questions.map((q) => ({
      questionId: q.id,
      userAnswer: (answers.value[q.id] || '').trim(),
    }))
    const res = await examApi.submit(paper.value.examId, payload)
    result.value = res
    stage.value = 'result'
    window.scrollTo({ top: 0, behavior: 'smooth' })
    await loadHistory(1)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    submitting.value = false
  }
}

function resetExam() {
  stopCountdown()
  stage.value = 'setup'
  paper.value = null
  answers.value = {}
  result.value = null
  setup.title = ''
}

async function viewHistory(id: string) {
  try {
    result.value = await examApi.detail(id)
    stage.value = 'result'
    window.scrollTo({ top: 0, behavior: 'smooth' })
  } catch (e) {
    toast.error((e as Error).message)
  }
}

function prevHistoryPage() {
  if (historyPage.value > 1) loadHistory(historyPage.value - 1)
}
function nextHistoryPage() {
  if (historyPage.value < historyPages.value) loadHistory(historyPage.value + 1)
}
</script>

<template>
  <div class="page">
    <!-- ================= 配置阶段 ================= -->
    <template v-if="stage === 'setup'">
      <div class="page-head">
        <div>
          <h1 class="page-title">模拟考试</h1>
          <p class="page-subtitle">任选「全真模拟套卷」或自定义组卷，限时作答，交卷后自动判分并生成逐题解析</p>
        </div>
      </div>

      <!-- 套卷模考 -->
      <div class="card paper-card">
        <div class="card-head">
          <div class="card-title"><FileText :size="18" /> 套卷模考 · 全真模拟卷（{{ papers.length }} 套）</div>
          <select v-model="paperFilter" class="select" style="width: 220px" @change="loadPapers">
            <option value="">全部科目</option>
            <option v-for="s in meta" :key="s.id" :value="s.id">{{ s.name }}</option>
          </select>
        </div>
        <div v-if="loadingPapers" class="loading-box"><span class="spinner"></span> 加载套卷…</div>
        <div v-else-if="!papers.length" class="empty"><FileText :size="28" /><span>该科目暂无套卷，可先使用下方自定义组卷</span></div>
        <div v-else class="paper-grid">
          <div v-for="p in papers" :key="p.id" class="paper-item">
            <div class="paper-top">
              <span class="badge" :class="p.paperType === 'sprint' ? 'badge-red' : 'badge-primary'">{{ p.paperType === 'sprint' ? '冲刺卷' : '全真模拟' }}</span>
              <span class="muted paper-subject">{{ p.subjectName }}</span>
            </div>
            <div class="paper-title">{{ p.title }}</div>
            <div class="paper-meta"><span>{{ p.questionCount }} 题</span><span>满分 {{ p.totalScore }} 分</span><span>{{ p.durationMin }} 分钟</span></div>
            <button class="btn btn-sm btn-primary" :disabled="startingPaperId === p.id" @click="startPaper(p)">
              <Play :size="13" /> {{ startingPaperId === p.id ? '生成试卷…' : '开始模考' }}
            </button>
          </div>
        </div>
      </div>

      <div class="exam-setup-grid">
        <div class="card exam-config">
          <div class="card-head"><div class="card-title"><FileText :size="18" /> 试卷设置</div></div>
          <div class="form-grid">
            <div class="field">
              <label>考试科目</label>
              <select v-model="setup.subjectId" class="select" @change="clampCount">
                <option value="">请选择考试科目</option>
                <option v-for="s in meta" :key="s.id" :value="s.id">{{ s.name }}（题库 {{ s.questionCount }} 题）</option>
              </select>
            </div>
            <div class="field">
              <label>试卷名称（可选）</label>
              <input v-model="setup.title" class="input" maxlength="50" placeholder="默认：科目名 · 模拟考试" />
            </div>
            <div class="field">
              <label>题目数量</label>
              <div class="seg-tabs">
                <button
                  v-for="c in countOptions"
                  :key="c"
                  type="button"
                  :class="{ active: setup.count === c }"
                  :disabled="!!selectedSubject && selectedSubject.questionCount < c"
                  @click="setup.count = c"
                >
                  {{ c }} 题
                </button>
              </div>
            </div>
            <div class="field">
              <label>考试时长</label>
              <div class="seg-tabs">
                <button
                  v-for="d in durationOptions"
                  :key="d"
                  type="button"
                  :class="{ active: setup.durationMin === d }"
                  @click="setup.durationMin = d"
                >
                  {{ d }} 分钟
                </button>
              </div>
            </div>
          </div>

          <div class="exam-rules">
            <div class="rule-item"><Clock :size="17" /><div><b>限时作答</b><span>倒计时结束将自动交卷，请合理分配时间</span></div></div>
            <div class="rule-item"><Trophy :size="17" /><div><b>满分 100 分</b><span>每题分值相同，按答对题数折算总分</span></div></div>
            <div class="rule-item"><ListChecks :size="17" /><div><b>智能复盘</b><span>答错题目自动进入错题本并更新知识点掌握度</span></div></div>
          </div>

          <div class="exam-start-row">
            <button class="btn btn-primary btn-lg" :disabled="starting" @click="startExam">
              <span v-if="starting" class="spinner light"></span>
              <Play v-else :size="17" />
              {{ starting ? '正在组卷…' : '开始考试' }}
            </button>
            <span class="hint">建议先完成章节练习，再用模考检验复习效果</span>
          </div>
        </div>

        <div class="card exam-tips">
          <div class="card-head"><div class="card-title"><Hourglass :size="18" /> 应试小贴士</div></div>
          <ul class="tip-list">
            <li><span>1</span>先易后难：遇到不会的题先标记，利用答题卡快速跳转，避免在一道题上耗时过长。</li>
            <li><span>2</span>多选保守：多选题少选、错选均不得分，不确定的选项务必谨慎作答。</li>
            <li><span>3</span>留出检查时间：建议预留 3~5 分钟检查答题卡，确认没有遗漏题目。</li>
            <li><span>4</span>及时复盘：交卷后逐题查看解析，把错题加入复习计划，比盲目刷题更有效。</li>
          </ul>
          <div class="tip-banner">
            <b>进度提示</b>
            <p>专升本公共课考试题量大、时间紧，每周保持 2~3 次限时模考能显著提升答题节奏。</p>
          </div>
        </div>
      </div>

      <!-- 历史成绩 -->
      <div class="card">
        <div class="card-head">
          <div class="card-title"><History :size="18" /> 历史考试成绩</div>
          <span class="muted" style="font-size: 12.5px">共 {{ historyTotal }} 次模考记录</span>
        </div>
        <div v-if="loadingHistory" class="loading-box"><span class="spinner"></span> 加载考试记录…</div>
        <template v-else-if="history.length">
          <div class="table-wrap">
            <table class="table">
              <thead>
                <tr>
                  <th>试卷</th>
                  <th>科目</th>
                  <th>得分</th>
                  <th>答对</th>
                  <th>用时</th>
                  <th>交卷时间</th>
                  <th style="text-align: right">操作</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="h in history" :key="h.id">
                  <td><b>{{ h.title }}</b></td>
                  <td>{{ h.subjectName || '综合' }}</td>
                  <td>
                    <span class="score-cell" :style="{ color: gradeText((Number(h.score) / Math.max(1, Number(h.totalScore || 100))) * 100).color }">{{ h.score }}<small v-if="h.totalScore"> / {{ h.totalScore }}</small></span>
                    <small class="muted"> / {{ h.totalScore }}</small>
                  </td>
                  <td>{{ h.correctCount }} / {{ h.totalCount }}</td>
                  <td>{{ formatDuration(h.usedSec || 0) }}</td>
                  <td class="muted">{{ formatDateTime(h.submitTime || h.startTime) }}</td>
                  <td style="text-align: right">
                    <button class="btn btn-sm btn-outline" @click="viewHistory(h.id)">查看解析</button>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-if="historyPages > 1" class="pagination">
            <span>第 {{ historyPage }} / {{ historyPages }} 页</span>
            <button class="btn btn-sm btn-outline" :disabled="historyPage <= 1" @click="prevHistoryPage">上一页</button>
            <button class="btn btn-sm btn-outline" :disabled="historyPage >= historyPages" @click="nextHistoryPage">下一页</button>
          </div>
        </template>
        <div v-else class="empty">
          <Timer :size="34" />
          <strong>还没有考试记录</strong>
          <span>选择科目并开始你的第一次模拟考试吧</span>
        </div>
      </div>
    </template>

    <!-- ================= 考试进行中 ================= -->
    <template v-else-if="stage === 'taking' && paper && currentQuestion">
      <div class="exam-bar">
        <div class="exam-bar-left">
          <div class="exam-title">{{ paper.title }}</div>
          <div class="exam-sub">共 {{ paper.count }} 题 · 满分 {{ paper.totalScore }} 分 · 已作答 {{ answeredCount }} 题</div>
        </div>
        <div class="exam-timer" :class="{ warn: remaining <= 300 }">
          <Clock :size="18" />
          <span class="timer-num">{{ formatClock(remaining) }}</span>
          <span class="timer-label">{{ remaining <= 300 ? '剩余时间紧张' : '剩余时间' }}</span>
        </div>
      </div>

      <div class="exam-taking-grid">
        <div class="exam-main">
          <div class="card exam-question-card">
            <div class="q-index">第 {{ currentIdx + 1 }} 题 <span>/ {{ paper.count }}</span></div>
            <QuestionPanel
              :question="currentQuestion"
              :model-value="answers[currentQuestion.id] || ''"
              @update:model-value="updateAnswer"
            />
          </div>
          <div class="exam-nav-btns">
            <button class="btn btn-outline" :disabled="currentIdx === 0" @click="goQuestion(currentIdx - 1)">
              <ArrowLeft :size="16" /> 上一题
            </button>
            <button class="btn btn-primary" @click="goNext">
              {{ currentIdx === paper.count - 1 ? '完成答题' : '下一题' }}
              <ArrowRight :size="16" />
            </button>
          </div>
        </div>

        <aside class="exam-side">
          <div class="card sheet-card">
            <div class="card-head" style="margin-bottom: 12px">
              <div class="card-title"><ListChecks :size="17" /> 答题卡</div>
              <span class="badge badge-primary">{{ answeredCount }} / {{ paper.count }}</span>
            </div>
            <div class="sheet-grid">
              <button
                v-for="(q, i) in paper.questions"
                :key="q.id"
                type="button"
                class="sheet-btn"
                :class="{ current: i === currentIdx, answered: !!(answers[q.id] || '').trim() }"
                @click="goQuestion(i)"
              >
                {{ i + 1 }}
              </button>
            </div>
            <div class="sheet-legend">
              <span><i class="lg answered"></i>已作答</span>
              <span><i class="lg"></i>未作答</span>
              <span><i class="lg current"></i>当前题</span>
            </div>
            <button class="btn btn-primary btn-block" style="margin-top: 16px" :disabled="submitting" @click="confirmOpen = true">
              <Send :size="16" /> 交卷并查看成绩
            </button>
            <p class="sheet-tip">交卷后不可修改答案；倒计时结束系统将自动交卷。</p>
          </div>
        </aside>
      </div>

      <Modal v-model="confirmOpen" title="确认交卷？" width="440px">
        <div class="confirm-body">
          <p>你已作答 <b>{{ answeredCount }}</b> / {{ paper.count }} 题。</p>
          <div v-if="unansweredNumbers.length" class="unanswered">
            <span>以下题目尚未作答：</span>
            <div class="unanswered-list">
              <span v-for="n in unansweredNumbers" :key="n" class="badge badge-amber">第 {{ n }} 题</span>
            </div>
          </div>
          <p v-else class="all-done"><CheckCircle2 :size="16" /> 所有题目均已作答，太棒了！</p>
        </div>
        <template #footer>
          <button class="btn btn-ghost" @click="confirmOpen = false">继续检查</button>
          <button class="btn btn-primary" :disabled="submitting" @click="doSubmit">
            <span v-if="submitting" class="spinner light"></span>
            {{ submitting ? '判分中…' : '确认交卷' }}
          </button>
        </template>
      </Modal>
    </template>

    <!-- ================= 成绩与解析 ================= -->
    <template v-else-if="stage === 'result' && result">
      <div class="result-hero card">
        <div class="result-left">
          <span class="badge badge-primary">{{ result.subjectName || '综合模考' }}</span>
          <h1 class="result-title">{{ result.title }}</h1>
          <div class="result-meta">
            <span>交卷时间：{{ formatDateTime(result.submitTime) }}</span>
            <span>用时：{{ formatDuration(result.usedSec) }}</span>
            <span>满分：{{ result.totalScore }} 分</span>
          </div>
          <div class="result-actions">
            <button class="btn btn-primary" @click="resetExam"><RotateCcw :size="16" /> 再考一次</button>
            <button class="btn btn-outline" @click="router.push('/wrong')"><RefreshCw :size="16" /> 去错题本复习</button>
            <button class="btn btn-ghost" @click="router.push('/analysis')"><ListChecks :size="16" /> 查看学情分析</button>
          </div>
        </div>
        <div class="result-right">
          <div class="score-ring" :style="{ background: `conic-gradient(${grade.color} 0% ${scorePct}%, #e8eaf6 ${scorePct}% 100%)` }">
            <div class="score-inner">
              <span class="score-num" :style="{ color: grade.color }">{{ result.score }}</span>
              <span class="score-label">得分 · {{ grade.label }}</span>
            </div>
          </div>
        </div>
      </div>

      <div class="result-stats">
        <div class="res-stat card">
          <div class="res-icon green"><CheckCircle2 :size="20" /></div>
          <div><span>答对题数</span><b>{{ result.correctCount }} <small>/ {{ result.totalCount }} 题</small></b></div>
        </div>
        <div class="res-stat card">
          <div class="res-icon indigo"><Trophy :size="20" /></div>
          <div><span>正确率</span><b>{{ Math.round((result.correctCount / Math.max(1, result.totalCount)) * 1000) / 10 }}%</b></div>
        </div>
        <div class="res-stat card">
          <div class="res-icon amber"><Clock :size="20" /></div>
          <div><span>考试用时</span><b>{{ formatDuration(result.usedSec) }}</b></div>
        </div>
        <div class="res-stat card">
          <div class="res-icon red"><Timer :size="20" /></div>
          <div><span>限时时长</span><b>{{ result.durationMin }} 分钟</b></div>
        </div>
      </div>

      <div class="card">
        <div class="card-head">
          <div class="card-title"><FileText :size="18" /> 逐题解析</div>
          <span class="muted" style="font-size: 12.5px">答错题目已自动加入错题本，并更新对应知识点掌握度</span>
        </div>
        <div class="detail-list">
          <div v-for="d in result.details" :key="d.questionId" class="detail-item" :class="d.correct ? 'ok' : 'bad'">
            <div class="detail-head">
              <div class="detail-no">
                <span class="no-badge" :class="d.correct ? 'ok' : 'bad'">第 {{ d.orderNo }} 题</span>
              </div>
              <div class="detail-score">
                <span class="badge" :class="d.correct ? 'badge-green' : 'badge-red'">{{ d.correct ? '答对' : '答错' }}</span>
                <span class="pts">+{{ d.score }} 分</span>
              </div>
            </div>
            <QuestionPanel
              :question="{ questionType: d.questionType, difficulty: d.difficulty, stem: d.stem, options: d.options, kpName: d.kpName }"
              :model-value="d.userAnswer"
              submitted
              :correct-answer="d.correctAnswer"
              :analysis="d.analysis"
              :correct="d.correct"
            />
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.exam-setup-grid { display: grid; grid-template-columns: 1.5fr 1fr; gap: 18px; align-items: start; }
.paper-card { margin-bottom: 18px; }
.paper-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(250px, 1fr)); gap: 12px; }
.paper-item { border: 1px solid var(--border); border-radius: 14px; padding: 14px 16px; background: #f8fbfd; display: flex; flex-direction: column; gap: 8px; }
.paper-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.paper-subject { font-size: 12px; }
.paper-title { font-size: 14.5px; font-weight: 650; line-height: 1.4; }
.paper-meta { display: flex; gap: 10px; flex-wrap: wrap; font-size: 12px; color: var(--text-3); }
.paper-item .btn { align-self: flex-start; margin-top: 2px; }
.exam-rules { display: flex; flex-direction: column; gap: 10px; margin-top: 20px; padding: 14px; background: #f7fafd; border-radius: 13px; border: 1px solid #edf3f9; }
.rule-item { display: flex; gap: 10px; align-items: flex-start; color: var(--brand-600); }
.rule-item div { display: flex; flex-direction: column; }
.rule-item b { font-size: 13.5px; color: var(--text-1); }
.rule-item span { font-size: 12.5px; color: var(--text-3); margin-top: 1px; }
.exam-start-row { display: flex; align-items: center; gap: 14px; margin-top: 20px; flex-wrap: wrap; }
.hint { font-size: 12.5px; color: var(--text-3); }
.spinner.light { border-color: rgba(255, 255, 255, 0.4); border-top-color: #fff; width: 15px; height: 15px; }
.tip-list { display: flex; flex-direction: column; gap: 12px; }
.tip-list li { display: flex; gap: 10px; font-size: 13px; color: var(--text-2); line-height: 1.7; }
.tip-list li span { width: 22px; height: 22px; border-radius: 7px; background: var(--brand-50); color: var(--brand-700); font-size: 12px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex-shrink: 0; margin-top: 1px; }
.tip-banner { margin-top: 18px; padding: 14px; border-radius: 13px; background: linear-gradient(135deg, #eef5fb, #eef5fb); border: 1px solid #d9e6f2; }
.tip-banner b { font-size: 13px; color: var(--brand-700); }
.tip-banner p { font-size: 12.5px; color: var(--text-2); margin-top: 4px; line-height: 1.65; }
.score-cell { font-size: 18px; font-weight: 750; }
.seg-tabs button:disabled { opacity: 0.4; cursor: not-allowed; }

.exam-bar { display: flex; align-items: center; justify-content: space-between; gap: 16px; background: #fff; border: 1px solid var(--border); border-radius: 18px; padding: 18px 22px; flex-wrap: wrap; }
.exam-title { font-size: 18px; font-weight: 700; }
.exam-sub { font-size: 12.5px; color: var(--text-3); margin-top: 3px; }
.exam-timer { display: flex; align-items: center; gap: 8px; padding: 10px 16px; border-radius: 13px; background: var(--brand-50); color: var(--brand-700); }
.exam-timer.warn { background: #fdf0ee; color: #c2372c; animation: pulse 1.4s ease infinite; }
.timer-num { font-size: 22px; font-weight: 750; font-variant-numeric: tabular-nums; letter-spacing: 0.02em; }
.timer-label { font-size: 12px; opacity: 0.85; }
@keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.72; } }
.exam-taking-grid { display: grid; grid-template-columns: 1fr 280px; gap: 18px; align-items: start; }
.exam-question-card { padding: 26px 28px; }
.q-index { font-size: 13px; font-weight: 650; color: var(--brand-700); background: var(--brand-50); display: inline-flex; align-items: center; gap: 2px; padding: 4px 12px; border-radius: 999px; margin-bottom: 16px; }
.q-index span { color: var(--text-3); font-weight: 500; }
.exam-nav-btns { display: flex; justify-content: space-between; gap: 12px; }
.exam-side { position: sticky; top: 92px; }
.sheet-grid { display: grid; grid-template-columns: repeat(5, 1fr); gap: 8px; }
.sheet-btn { aspect-ratio: 1; border-radius: 9px; border: 1.5px solid var(--border); background: #fff; color: var(--text-2); font-weight: 600; font-size: 13px; cursor: pointer; transition: all 0.15s; }
.sheet-btn:hover { border-color: var(--brand-400); }
.sheet-btn.answered { background: #eef5fb; border-color: #b8d8f0; color: var(--brand-700); }
.sheet-btn.current { border-color: var(--brand-600); box-shadow: 0 0 0 3px rgba(39, 119, 181, 0.18); }
.sheet-legend { display: flex; gap: 12px; margin-top: 14px; font-size: 11.5px; color: var(--text-3); flex-wrap: wrap; }
.sheet-legend span { display: inline-flex; align-items: center; gap: 4px; }
.lg { width: 11px; height: 11px; border-radius: 3px; border: 1.5px solid var(--border); background: #fff; display: inline-block; }
.lg.answered { background: #eef5fb; border-color: #b8d8f0; }
.lg.current { border-color: var(--brand-600); }
.sheet-tip { font-size: 11.5px; color: var(--text-3); margin-top: 10px; line-height: 1.6; }
.confirm-body { display: flex; flex-direction: column; gap: 12px; font-size: 14px; color: var(--text-2); }
.confirm-body b { color: var(--brand-700); }
.unanswered { display: flex; flex-direction: column; gap: 8px; }
.unanswered-list { display: flex; gap: 6px; flex-wrap: wrap; }
.all-done { display: flex; align-items: center; gap: 6px; color: #0f7b5a; }

.result-hero { display: flex; justify-content: space-between; align-items: center; gap: 24px; background: linear-gradient(120deg, #eef5fb 0%, #ffffff 65%); border-color: #d9e6f2; padding: 28px 30px; flex-wrap: wrap; }
.result-title { font-size: 24px; font-weight: 750; margin: 10px 0 6px; }
.result-meta { display: flex; gap: 16px; flex-wrap: wrap; font-size: 12.5px; color: var(--text-2); }
.result-actions { display: flex; gap: 10px; margin-top: 20px; flex-wrap: wrap; }
.score-ring { width: 150px; height: 150px; border-radius: 50%; display: flex; align-items: center; justify-content: center; box-shadow: 0 14px 30px rgba(39, 119, 181, 0.16); }
.score-inner { width: 124px; height: 124px; border-radius: 50%; background: #fff; display: flex; flex-direction: column; align-items: center; justify-content: center; }
.score-num { font-size: 40px; font-weight: 800; line-height: 1.05; letter-spacing: -0.02em; }
.score-label { font-size: 12px; color: var(--text-2); margin-top: 3px; }
.result-stats { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.res-stat { display: flex; align-items: center; gap: 12px; padding: 16px 18px; }
.res-stat > div:last-child { display: flex; flex-direction: column; }
.res-stat span { font-size: 12px; color: var(--text-3); }
.res-stat b { font-size: 18px; font-weight: 750; margin-top: 2px; }
.res-stat small { font-size: 12px; font-weight: 400; color: var(--text-3); }
.res-icon { width: 40px; height: 40px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.res-icon.green { background: #e9f7f1; color: #0f7b5a; }
.res-icon.indigo { background: #eef5fb; color: #1b5e9e; }
.res-icon.amber { background: #fef6e7; color: #b45309; }
.res-icon.red { background: #fdf0ee; color: #c2372c; }
.detail-list { display: flex; flex-direction: column; gap: 16px; }
.detail-item { border: 1px solid var(--border); border-radius: 16px; padding: 18px 20px; }
.detail-item.ok { border-left: 4px solid #149a72; }
.detail-item.bad { border-left: 4px solid #d14335; }
.detail-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; flex-wrap: wrap; gap: 8px; }
.detail-no { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.no-badge { font-size: 13px; font-weight: 700; padding: 3px 10px; border-radius: 8px; }
.no-badge.ok { background: #e9f7f1; color: #0c634a; }
.no-badge.bad { background: #fdf0ee; color: #9e2a22; }
.detail-score { display: flex; align-items: center; gap: 8px; }
.pts { font-size: 13px; font-weight: 650; color: var(--brand-700); }
@media (max-width: 1100px) {
  .exam-setup-grid { grid-template-columns: 1fr; }
  .exam-taking-grid { grid-template-columns: 1fr; }
  .exam-side { position: static; }
  .result-stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 640px) {
  .result-stats { grid-template-columns: 1fr; }
  .result-hero { flex-direction: column; align-items: flex-start; }
  .exam-question-card { padding: 18px; }
  .sheet-grid { grid-template-columns: repeat(8, 1fr); }
}
</style>
