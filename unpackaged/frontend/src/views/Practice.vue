<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeft,
  ArrowRight,
  Check,
  CheckCheck,
  Clock,
  ListChecks,
  NotebookPen,
  PencilLine,
  RefreshCw,
  RotateCcw,
  Shuffle,
  Sparkles,
  Target,
  X,
} from 'lucide-vue-next'
import QuestionPanel from '@/components/QuestionPanel.vue'
import { favoriteApi, metaApi, practiceApi, smartApi } from '@/api'
import type { AnswerResult, QuestionVO, Recommendation, SubjectVO } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { formatClock, typeLabel } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const toast = useToast()

const modes = [
  { key: 'smart', label: '智能推荐', desc: '结合错题与薄弱知识点智能组题', icon: Sparkles, color: '#2777b5' },
  { key: 'chapter', label: '章节练习', desc: '按科目、章节、知识点逐项突破', icon: Target, color: '#1b5e9e' },
  { key: 'random', label: '随机练习', desc: '随机抽题，检验综合掌握水平', icon: Shuffle, color: '#0f7b5a' },
  { key: 'review', label: '错题重练', desc: '按复习计划重做错题本中的题目', icon: NotebookPen, color: '#b45309' },
]

const meta = ref<SubjectVO[]>([])
const setup = reactive({ mode: 'smart', subjectId: '', chapterId: '', kpId: '', count: 10 })
const counts = [5, 10, 15, 20]

const stage = ref<'setup' | 'answering' | 'summary'>('setup')
const starting = ref(false)
const submitting = ref(false)
const questions = ref<QuestionVO[]>([])
const currentIndex = ref(0)
const currentAnswer = ref('')
const currentResult = ref<AnswerResult | null>(null)
const records = ref<{ question: QuestionVO; answer: string; result: AnswerResult }[]>([])
const elapsed = ref(0)
const recommendation = ref<Recommendation | null>(null)
let ticker: number | undefined
let questionStart = 0

const currentQuestion = computed<QuestionVO | undefined>(() => questions.value[currentIndex.value])
const chapters = computed(() => meta.value.find((s) => s.id === setup.subjectId)?.chapters || [])
const kps = computed(() => chapters.value.find((c) => c.id === setup.chapterId)?.knowledgePoints || [])
const activeMode = computed(() => modes.find((m) => m.key === setup.mode) || modes[0]!)
const progressPct = computed(() => (questions.value.length ? ((currentIndex.value + (currentResult.value ? 1 : 0)) / questions.value.length) * 100 : 0))
const summary = computed(() => {
  const total = records.value.length
  const correct = records.value.filter((r) => r.result.correct).length
  return { total, correct, wrong: total - correct, accuracy: total ? Math.round((correct / total) * 1000) / 10 : 0 }
})

async function loadMeta() {
  try {
    meta.value = await metaApi.subjects()
  } catch (e) {
    toast.error((e as Error).message)
  }
}

function selectMode(key: string) {
  setup.mode = key
  if (key !== 'smart') recommendation.value = null
}

watch(
  () => [setup.mode, setup.subjectId, setup.count],
  () => {
    if (setup.mode === 'smart') loadRecommendation()
  },
)
watch(
  () => setup.subjectId,
  () => {
    setup.chapterId = ''
    setup.kpId = ''
  },
)
watch(
  () => setup.chapterId,
  () => {
    setup.kpId = ''
  },
)

async function loadRecommendation() {
  try {
    recommendation.value = await smartApi.recommendation({
      subjectId: setup.subjectId || undefined,
      count: setup.count,
    })
  } catch {
    recommendation.value = null
  }
}

function startTimer() {
  stopTimer()
  questionStart = Date.now()
  elapsed.value = 0
  ticker = window.setInterval(() => {
    elapsed.value = Math.floor((Date.now() - questionStart) / 1000)
  }, 500)
}
function stopTimer() {
  if (ticker) {
    window.clearInterval(ticker)
    ticker = undefined
  }
}

async function startPractice() {
  if (setup.mode === 'chapter' && !setup.subjectId) {
    toast.info('请先选择练习科目')
    return
  }
  starting.value = true
  try {
    const list = await practiceApi.questions({
      subjectId: setup.subjectId || undefined,
      chapterId: setup.mode === 'chapter' ? setup.chapterId || undefined : undefined,
      kpId: setup.mode === 'chapter' ? setup.kpId || undefined : undefined,
      mode: setup.mode,
      count: setup.count,
    })
    if (!list.length) {
      toast.info(setup.mode === 'review' ? '错题本里暂时没有待复习的错题，先去练习吧' : '当前条件下暂无可用题目')
      return
    }
    questions.value = list
    currentIndex.value = 0
    currentAnswer.value = ''
    currentResult.value = null
    records.value = []
    stage.value = 'answering'
    startTimer()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    starting.value = false
  }
}

async function submitCurrent() {
  const q = currentQuestion.value
  if (!q) return
  if (!currentAnswer.value.trim()) {
    toast.info(q.questionType === 4 ? '请先填写答案' : '请先选择答案')
    return
  }
  submitting.value = true
  try {
    const res = await practiceApi.submit({
      questionId: q.id,
      userAnswer: currentAnswer.value.trim(),
      durationSec: elapsed.value,
      mode: setup.mode,
    })
    currentResult.value = res
    stopTimer()
    records.value.push({ question: q, answer: currentAnswer.value.trim(), result: res })
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    submitting.value = false
  }
}

function nextQuestion() {
  if (currentIndex.value + 1 >= questions.value.length) {
    stopTimer()
    stage.value = 'summary'
    return
  }
  currentIndex.value += 1
  currentAnswer.value = ''
  currentResult.value = null
  startTimer()
}

async function toggleFavorite() {
  const q = currentQuestion.value
  if (!q) return
  const target = !q.favorite
  try {
    if (target) await favoriteApi.add(q.id)
    else await favoriteApi.remove(q.id)
    q.favorite = target
    toast.success(target ? '已收藏本题' : '已取消收藏')
  } catch (e) {
    toast.error((e as Error).message)
  }
}

function resetAll() {
  stopTimer()
  stage.value = 'setup'
  questions.value = []
  records.value = []
  currentIndex.value = 0
  currentAnswer.value = ''
  currentResult.value = null
  if (setup.mode === 'smart') loadRecommendation()
}

function reviewWrongAgain() {
  setup.mode = 'review'
  setup.subjectId = ''
  setup.chapterId = ''
  setup.kpId = ''
  startPractice()
}

function applyQuery() {
  const mode = typeof route.query.mode === 'string' ? route.query.mode : ''
  if (mode && modes.some((m) => m.key === mode)) {
    setup.mode = mode
    if (typeof route.query.subjectId === 'string') setup.subjectId = route.query.subjectId
    if (typeof route.query.chapterId === 'string') setup.chapterId = route.query.chapterId
    if (typeof route.query.kpId === 'string') setup.kpId = route.query.kpId
    if (typeof route.query.count === 'string') setup.count = Number(route.query.count) || 10
    if (route.query.autostart === '1') {
      window.setTimeout(() => startPractice(), 0)
    } else if (mode === 'smart') {
      loadRecommendation()
    }
  }
}

onMounted(async () => {
  await loadMeta()
  applyQuery()
  if (stage.value === 'setup' && setup.mode === 'smart' && !recommendation.value) {
    loadRecommendation()
  }
})

watch(
  () => route.query,
  () => {
    if (stage.value === 'setup') applyQuery()
  },
)

onBeforeUnmount(stopTimer)
</script>

<template>
  <div class="page">
    <!-- ============ 配置阶段 ============ -->
    <template v-if="stage === 'setup'">
      <div class="page-head">
        <div>
          <h1 class="page-title">智能刷题</h1>
          <p class="page-subtitle">选择练习模式与范围，系统会自动判分并更新错题本与知识点掌握度</p>
        </div>
      </div>

      <div class="mode-grid">
        <button
          v-for="m in modes"
          :key="m.key"
          type="button"
          class="mode-card"
          :class="{ active: setup.mode === m.key }"
          @click="selectMode(m.key)"
        >
          <div class="mode-icon" :style="{ background: m.color + '16', color: m.color }">
            <component :is="m.icon" :size="22" />
          </div>
          <div class="mode-info">
            <div class="mode-title">{{ m.label }}</div>
            <div class="mode-desc">{{ m.desc }}</div>
          </div>
          <div class="mode-radio"><Check v-if="setup.mode === m.key" :size="13" /></div>
        </button>
      </div>

      <div class="setup-grid">
        <div class="card">
          <div class="card-head"><div class="card-title"><Target :size="18" /> 练习范围</div></div>
          <div class="form-grid">
            <div class="field">
              <label>{{ setup.mode === 'chapter' ? '科目（必选）' : '科目（可选）' }}</label>
              <select v-model="setup.subjectId" class="select">
                <option value="">{{ setup.mode === 'chapter' ? '请选择科目' : '全部科目' }}</option>
                <option v-for="s in meta" :key="s.id" :value="s.id">{{ s.name }}（{{ s.questionCount }} 题）</option>
              </select>
            </div>
            <div class="field">
              <label>每组题量</label>
              <div class="seg-tabs count-tabs">
                <button v-for="c in counts" :key="c" type="button" :class="{ active: setup.count === c }" @click="setup.count = c">{{ c }} 题</button>
              </div>
            </div>
            <template v-if="setup.mode === 'chapter'">
              <div class="field">
                <label>章节（可选）</label>
                <select v-model="setup.chapterId" class="select" :disabled="!setup.subjectId">
                  <option value="">{{ setup.subjectId ? '全部章节' : '请先选择科目' }}</option>
                  <option v-for="c in chapters" :key="c.id" :value="c.id">{{ c.name }}</option>
                </select>
              </div>
              <div class="field">
                <label>知识点（可选）</label>
                <select v-model="setup.kpId" class="select" :disabled="!setup.chapterId">
                  <option value="">{{ setup.chapterId ? '全部知识点' : '请先选择章节' }}</option>
                  <option v-for="k in kps" :key="k.id" :value="k.id">{{ k.name }}</option>
                </select>
              </div>
            </template>
            <div v-else-if="setup.mode === 'smart'" class="span-2 smart-tip">
              <Sparkles :size="16" />
              智能模式会自动优先安排「到期的错题」和「正确率低于 75% 的知识点」相关题目，再补充未做过的新题。
            </div>
            <div v-else-if="setup.mode === 'review'" class="span-2 smart-tip amber">
              <NotebookPen :size="16" />
              将从错题本中按复习时间先后抽取题目；连续复习答对 3 次后自动标记为已掌握。
            </div>
          </div>
          <div class="start-row">
            <button class="btn btn-primary btn-lg" :disabled="starting" @click="startPractice">
              <span v-if="starting" class="spinner light"></span>
              <component :is="activeMode.icon" v-if="!starting" :size="17" />
              {{ starting ? '组题中…' : `开始${activeMode.label}` }}
            </button>
            <span class="start-hint">共 {{ setup.count }} 道题 · 提交后立即查看解析</span>
          </div>
        </div>

        <div class="card smart-card">
          <div class="card-head"><div class="card-title"><Sparkles :size="18" /> 智能学情速览</div></div>
          <template v-if="setup.mode === 'smart' && recommendation">
            <div class="reco-title">{{ recommendation.title }}</div>
            <p class="reco-desc">{{ recommendation.description }}</p>
            <div class="reco-reasons">
              <div v-for="(r, i) in recommendation.reasons" :key="i" class="reco-reason"><span class="dot"></span>{{ r }}</div>
            </div>
            <div v-if="recommendation.weakPoints.length" class="weak-list">
              <div class="weak-head">薄弱知识点</div>
              <div v-for="w in recommendation.weakPoints" :key="w.kpId" class="weak-item">
                <div class="weak-top">
                  <span>{{ w.kpName }} <em>{{ w.subjectName }}</em></span>
                  <b>{{ w.accuracy }}%</b>
                </div>
                <div class="progress red"><span :style="{ width: Math.max(4, Number(w.accuracy)) + '%' }"></span></div>
              </div>
            </div>
          </template>
          <template v-else-if="setup.mode === 'smart'">
            <div class="empty" style="padding: 20px"><Sparkles :size="28" /><span>选择科目后查看智能组题依据</span></div>
          </template>
          <template v-else>
            <div class="side-illustration">
              <div class="side-icon" :style="{ background: activeMode.color + '16', color: activeMode.color }">
                <component :is="activeMode.icon" :size="30" />
              </div>
              <div class="side-title">{{ activeMode.label }}</div>
              <p class="side-desc">{{ activeMode.desc }}。每组最多 50 题，答题结束后会生成本次练习小结。</p>
            </div>
          </template>
        </div>
      </div>
    </template>

    <!-- ============ 答题阶段 ============ -->
    <template v-else-if="stage === 'answering' && currentQuestion">
      <div class="quiz-top">
        <button class="btn btn-ghost btn-sm" @click="resetAll"><ArrowLeft :size="15" /> 退出练习</button>
        <div class="quiz-progress">
          <div class="quiz-progress-text">
            <span>第 <b>{{ currentIndex + 1 }}</b> / {{ questions.length }} 题</span>
            <span class="badge badge-primary">{{ activeMode.label }}</span>
          </div>
          <div class="progress"><span :style="{ width: progressPct + '%' }"></span></div>
        </div>
        <div class="quiz-timer"><Clock :size="15" /> {{ formatClock(elapsed) }}</div>
      </div>

      <div class="card quiz-card">
        <QuestionPanel
          :question="currentQuestion"
          v-model="currentAnswer"
          :submitted="!!currentResult"
          :correct-answer="currentResult?.correctAnswer ?? null"
          :analysis="currentResult?.analysis ?? null"
          :correct="currentResult ? currentResult.correct : null"
          show-favorite
          @toggle-favorite="toggleFavorite"
        />
      </div>

      <div class="quiz-actions">
        <div class="quiz-tip">
          <template v-if="!currentResult">选择或填写答案后点击「提交答案」</template>
          <template v-else-if="currentResult.correct"><CheckCheck :size="15" /> 回答正确，掌握度已更新</template>
          <template v-else><NotebookPen :size="15" /> 已记入错题本，{{ currentResult.wrongCount }} 天后再次遇到将优先复习</template>
        </div>
        <div class="flex gap-12">
          <button v-if="!currentResult" class="btn btn-primary btn-lg" :disabled="submitting" @click="submitCurrent">
            <span v-if="submitting" class="spinner light"></span>
            {{ submitting ? '判分中…' : '提交答案' }}
          </button>
          <button v-else class="btn btn-primary btn-lg" @click="nextQuestion">
            {{ currentIndex + 1 >= questions.length ? '查看练习小结' : '下一题' }}
            <ArrowRight :size="17" />
          </button>
        </div>
      </div>
    </template>

    <!-- ============ 小结阶段 ============ -->
    <template v-else-if="stage === 'summary'">
      <div class="summary-hero card">
        <div class="summary-head">
          <div>
            <span class="badge badge-primary">{{ activeMode.label }}完成</span>
            <h1 class="summary-title">本组练习已完成</h1>
            <p class="page-subtitle">错题已自动进入错题本，并按照间隔复习计划安排下次复习时间。</p>
          </div>
          <div class="summary-ring">
            <div class="summary-ring-inner">
              <span class="ring-num">{{ summary.accuracy }}<small>%</small></span>
              <span class="ring-label">正确率</span>
            </div>
          </div>
        </div>
        <div class="summary-stats">
          <div class="sum-stat"><span>做题总数</span><b>{{ summary.total }}</b></div>
          <div class="sum-stat green"><span>答对</span><b>{{ summary.correct }}</b></div>
          <div class="sum-stat red"><span>答错</span><b>{{ summary.wrong }}</b></div>
        </div>
        <div class="summary-actions">
          <button class="btn btn-primary" @click="resetAll"><RotateCcw :size="16" /> 再练一组</button>
          <button class="btn btn-outline" @click="reviewWrongAgain"><RefreshCw :size="16" /> 重练错题</button>
          <button class="btn btn-outline" @click="router.push('/wrong')"><NotebookPen :size="16" /> 查看错题本</button>
          <button class="btn btn-ghost" @click="router.push('/analysis')"><ListChecks :size="16" /> 查看学情分析</button>
        </div>
      </div>

      <div class="card">
        <div class="card-head"><div class="card-title"><PencilLine :size="18" /> 本次答题回顾</div></div>
        <div class="review-list">
          <div v-for="(r, i) in records" :key="r.question.id" class="review-item" :class="r.result.correct ? 'ok' : 'bad'">
            <div class="review-status">
              <Check v-if="r.result.correct" :size="15" />
              <X v-else :size="15" />
            </div>
            <div class="review-main">
              <div class="review-meta">
                <span>第 {{ i + 1 }} 题</span>
                <span class="badge" :class="r.result.correct ? 'badge-green' : 'badge-red'">{{ r.result.correct ? '正确' : '错误' }}</span>
                <span class="badge">{{ typeLabel(r.question.questionType) }}</span>
                <span v-if="r.question.kpName" class="badge badge-primary">{{ r.question.kpName }}</span>
              </div>
              <div class="review-stem">{{ r.question.stem }}</div>
              <div class="review-answer">
                你的答案：<b :class="r.result.correct ? 'ans-ok' : 'ans-bad'">{{ r.answer || '未作答' }}</b>
                <span class="sep">｜</span>
                正确答案：<b class="ans-ok">{{ r.result.correctAnswer }}</b>
              </div>
            </div>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.mode-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.mode-card {
  position: relative;
  display: flex;
  gap: 12px;
  align-items: flex-start;
  text-align: left;
  background: #fff;
  border: 1.5px solid var(--border);
  border-radius: 16px;
  padding: 16px;
  cursor: pointer;
  transition: all 0.18s;
}
.mode-card:hover { border-color: var(--brand-400); transform: translateY(-2px); box-shadow: var(--shadow-sm); }
.mode-card.active { border-color: var(--brand-500); background: #f8f8ff; box-shadow: 0 8px 22px rgba(39, 119, 181, 0.14); }
.mode-icon { width: 42px; height: 42px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.mode-title { font-size: 15px; font-weight: 650; }
.mode-desc { font-size: 12px; color: var(--text-3); margin-top: 3px; line-height: 1.5; }
.mode-radio { position: absolute; top: 12px; right: 12px; width: 18px; height: 18px; border-radius: 50%; border: 1.5px solid #d5d8e8; display: flex; align-items: center; justify-content: center; color: #fff; }
.mode-card.active .mode-radio { background: var(--brand-600); border-color: var(--brand-600); }
.setup-grid { display: grid; grid-template-columns: 1.6fr 1fr; gap: 18px; align-items: start; }
.count-tabs { width: fit-content; }
.smart-tip { display: flex; align-items: flex-start; gap: 8px; padding: 12px 14px; border-radius: 12px; background: #eef5fb; color: #5b21b6; font-size: 13px; line-height: 1.65; }
.smart-tip.amber { background: #fef6e7; color: #92400e; }
.start-row { display: flex; align-items: center; gap: 14px; margin-top: 22px; flex-wrap: wrap; }
.start-hint { font-size: 12.5px; color: var(--text-3); }
.spinner.light { border-color: rgba(255, 255, 255, 0.4); border-top-color: #fff; width: 15px; height: 15px; }
.smart-card { background: linear-gradient(160deg, #ffffff 0%, #f8f7ff 100%); }
.reco-title { font-size: 16px; font-weight: 650; }
.reco-desc { font-size: 13px; color: var(--text-2); margin-top: 4px; }
.reco-reasons { display: flex; flex-direction: column; gap: 8px; margin-top: 14px; }
.reco-reason { display: flex; align-items: flex-start; gap: 8px; font-size: 13px; color: var(--text-2); line-height: 1.55; }
.reco-reason .dot { width: 6px; height: 6px; border-radius: 50%; background: var(--brand-500); margin-top: 7px; flex-shrink: 0; }
.weak-list { margin-top: 16px; display: flex; flex-direction: column; gap: 10px; }
.weak-head { font-size: 12.5px; color: var(--text-3); font-weight: 550; }
.weak-top { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 5px; }
.weak-top em { font-style: normal; font-size: 11.5px; color: var(--text-3); margin-left: 4px; }
.weak-top b { color: #c2372c; }
.side-illustration { text-align: center; padding: 18px 10px 8px; }
.side-icon { width: 64px; height: 64px; border-radius: 18px; display: flex; align-items: center; justify-content: center; margin: 0 auto 14px; }
.side-title { font-weight: 650; font-size: 16px; }
.side-desc { font-size: 13px; color: var(--text-2); margin-top: 8px; line-height: 1.7; }

.quiz-top { display: flex; align-items: center; gap: 18px; background: #fff; border: 1px solid var(--border); border-radius: 16px; padding: 14px 18px; }
.quiz-progress { flex: 1; min-width: 0; }
.quiz-progress-text { display: flex; justify-content: space-between; align-items: center; font-size: 13px; color: var(--text-2); margin-bottom: 7px; }
.quiz-progress-text b { color: var(--brand-700); font-size: 15px; }
.quiz-timer { display: inline-flex; align-items: center; gap: 6px; font-variant-numeric: tabular-nums; font-weight: 650; color: var(--brand-700); background: var(--brand-50); padding: 7px 12px; border-radius: 10px; font-size: 13.5px; }
.quiz-card { padding: 28px 30px; }
.quiz-actions { display: flex; align-items: center; justify-content: space-between; gap: 14px; flex-wrap: wrap; }
.quiz-tip { display: flex; align-items: center; gap: 6px; color: var(--text-2); font-size: 13px; }

.summary-hero { background: linear-gradient(120deg, #eef5fb, #ffffff 70%); border-color: #d9e6f2; }
.summary-head { display: flex; justify-content: space-between; align-items: center; gap: 20px; flex-wrap: wrap; }
.summary-title { font-size: 24px; font-weight: 750; margin: 10px 0 4px; }
.summary-ring { width: 118px; height: 118px; border-radius: 50%; background: conic-gradient(#2777b5 0% 78%, #dcecf8 78% 100%); display: flex; align-items: center; justify-content: center; }
.summary-ring-inner { width: 98px; height: 98px; border-radius: 50%; background: #fff; display: flex; flex-direction: column; align-items: center; justify-content: center; }
.ring-num { font-size: 27px; font-weight: 800; color: var(--brand-700); line-height: 1.1; }
.ring-num small { font-size: 13px; }
.ring-label { font-size: 11.5px; color: var(--text-3); }
.summary-stats { display: flex; gap: 28px; margin-top: 18px; flex-wrap: wrap; }
.sum-stat { display: flex; flex-direction: column; font-size: 12.5px; color: var(--text-2); }
.sum-stat b { font-size: 22px; color: var(--text-1); line-height: 1.3; }
.sum-stat.green b { color: #0f7b5a; }
.sum-stat.red b { color: #c2372c; }
.summary-actions { display: flex; gap: 10px; margin-top: 20px; flex-wrap: wrap; }
.review-list { display: flex; flex-direction: column; gap: 10px; }
.review-item { display: flex; gap: 12px; padding: 14px; border-radius: 13px; border: 1px solid var(--border); background: #fff; }
.review-item.ok { border-color: #d8f1e6; background: #fbfffd; }
.review-item.bad { border-color: #fde2e2; background: #fffafa; }
.review-status { width: 26px; height: 26px; border-radius: 50%; display: flex; align-items: center; justify-content: center; color: #fff; flex-shrink: 0; margin-top: 2px; }
.review-item.ok .review-status { background: #149a72; }
.review-item.bad .review-status { background: #d14335; }
.review-main { flex: 1; min-width: 0; }
.review-meta { display: flex; gap: 6px; align-items: center; flex-wrap: wrap; font-size: 12.5px; color: var(--text-3); }
.review-stem { font-size: 14px; margin-top: 6px; line-height: 1.65; white-space: pre-wrap; word-break: break-word; }
.review-answer { font-size: 12.5px; color: var(--text-2); margin-top: 7px; }
.review-answer .sep { color: #cbd0e0; margin: 0 4px; }
.ans-ok { color: #0f7b5a; }
.ans-bad { color: #c2372c; }
@media (max-width: 1100px) {
  .mode-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .setup-grid { grid-template-columns: 1fr; }
}
@media (max-width: 640px) {
  .mode-grid { grid-template-columns: 1fr; }
  .quiz-top { flex-wrap: wrap; gap: 10px; }
  .quiz-card { padding: 18px; }
}
</style>
