<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowRight,
  CalendarCheck2,
  CalendarDays,
  Check,
  Clock,
  Flag,
  Lightbulb,
  NotebookPen,
  PencilLine,
  Plus,
  RefreshCw,
  Save,
  Sparkles,
  Target,
} from 'lucide-vue-next'
import { authApi, smartApi } from '@/api'
import type { Plan, PlanTask } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import { useToast } from '@/composables/useToast'
import Modal from '@/components/Modal.vue'
import { defaultExamYears, examDateOfYear, examYearOf } from '@/utils/examCalendar'

const router = useRouter()
const auth = useAuthStore()
const toast = useToast()

const loading = ref(true)
const plan = ref<Plan | null>(null)
const saving = ref(false)
const yearOptions = defaultExamYears()
const form = reactive({ examYear: null as number | null, dailyGoal: 20 })
const examDateInfo = computed(() => (form.examYear ? examDateOfYear(form.examYear) : null))
const yearSelectOptions = computed(() => {
  const set = new Set<number>(yearOptions)
  if (form.examYear) set.add(form.examYear)
  return Array.from(set).sort((a, b) => a - b)
})

const showCreate = ref(false)
const creating = ref(false)
const planForm = reactive({ title: '', description: '', targetCount: 0 })

const taskIcons: Record<string, typeof PencilLine> = {
  practice: PencilLine,
  review: NotebookPen,
  smart: Sparkles,
  custom: Flag,
}
const taskColors: Record<string, string> = {
  practice: '#1b5e9e',
  review: '#b45309',
  smart: '#2777b5',
  custom: '#2777b5',
}

const phase = computed(() => {
  const days = plan.value?.daysLeft ?? 0
  if (!plan.value?.examDate) {
    return {
      name: '待规划',
      desc: '设置考试年份后，系统会自动判定考试时间并给出更贴合倒计时的备考节奏建议。',
      tips: ['先在右侧选择考试年份与每日刷题目标。', '建议从每天 20 题开始，保持稳定节奏。'],
    }
  }
  if (days > 90) {
    return {
      name: '基础夯实期',
      desc: '时间充裕，现阶段以系统覆盖知识点为主，先打牢基础再追求速度。',
      tips: ['按科目章节顺序完成章节练习，尽量覆盖每个知识点。', '错题当天复盘，理解解析后再进入下一章。', '每周安排 1 次全科模式模拟考试，熟悉题型分布。'],
    }
  }
  if (days > 30) {
    return {
      name: '强化提升期',
      desc: '基础已逐步建立，重点转向薄弱知识点专项突破与限时训练。',
      tips: ['每天优先完成「智能攻坚」，集中攻克正确率低于 75% 的知识点。', '每周完成 2~3 套限时模拟考试，训练答题节奏。', '错题本按复习计划清空「待复习」错题。'],
    }
  }
  return {
    name: '冲刺模考期',
    desc: '进入最后冲刺，以全真模考、错题复盘和高频考点回顾为主。',
    tips: ['隔天完成一套模拟考试，严格按考试时长作答。', '考前一天不再大量做新题，重点浏览错题本与收藏夹。', '保持规律作息，调整心态，自信应考。'],
  }
})

async function load() {
  loading.value = true
  try {
    plan.value = await smartApi.todayPlan()
    form.examYear = examYearOf(plan.value.examDate || auth.user?.examDate, auth.user?.examYear) || yearOptions[0] || null
    form.dailyGoal = auth.user?.dailyGoal || 20
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(load)

async function saveSetting() {
  if (form.dailyGoal < 1 || form.dailyGoal > 200) {
    toast.error('每日目标需在 1~200 题之间')
    return
  }
  saving.value = true
  try {
    const user = await authApi.updateProfile({
      // 只需提交考试年份，后端自动换算成当年考试日期
      examYear: form.examYear,
      dailyGoal: form.dailyGoal,
    })
    auth.updateUser(user)
    toast.success('学习目标已更新')
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    saving.value = false
  }
}

function goTask(task: PlanTask) {
  router.push({
    path: '/practice',
    query: {
      mode: task.actionMode,
      autostart: '1',
      count: String(task.targetCount > 0 ? Math.min(20, Math.max(5, task.targetCount)) : 10),
      ...(task.actionSubjectId ? { subjectId: task.actionSubjectId } : {}),
    },
  })
}

function goFreePractice(mode: string) {
  router.push({ path: '/practice', query: { mode, autostart: mode === 'review' ? '1' : undefined } })
}

function openCreate() {
  planForm.title = ''
  planForm.description = ''
  planForm.targetCount = 0
  showCreate.value = true
}

async function createPlan() {
  const title = planForm.title.trim()
  if (!title) {
    toast.error('请填写计划标题')
    return
  }
  if (planForm.targetCount < 0 || planForm.targetCount > 200) {
    toast.error('目标题数需在 0~200 题之间')
    return
  }
  creating.value = true
  try {
    await smartApi.createPlan({
      title,
      description: planForm.description.trim() || undefined,
      targetCount: planForm.targetCount || 0,
    })
    showCreate.value = false
    toast.success('学习计划已创建')
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    creating.value = false
  }
}

async function completeTask(t: PlanTask) {
  try {
    await smartApi.completePlan(t.id)
    toast.success('已打卡完成，继续保持！')
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">学习计划</h1>
        <p class="page-subtitle">每日自动生成「刷题 + 攻坚 + 复盘」任务，完成情况实时同步</p>
      </div>
      <button class="btn btn-outline" :disabled="loading" @click="load"><RefreshCw :size="15" /> 刷新计划</button>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 正在生成今日计划…</div>

    <template v-else-if="plan">
      <!-- 顶部倒计时横幅 -->
      <section class="plan-banner">
        <div class="banner-left">
          <span class="banner-pill"><CalendarDays :size="14" /> {{ plan.date }}</span>
          <h2 v-if="plan.examDate">
            <template v-if="plan.daysLeft > 0">{{ plan.examDate.slice(0, 4) }} 年考试倒计时：还有 <em>{{ plan.daysLeft }}</em> 天</template>
            <template v-else-if="plan.daysLeft === 0">今天就是 {{ plan.examDate.slice(0, 4) }} 年考试日，稳住心态！</template>
            <template v-else>{{ plan.examDate.slice(0, 4) }} 年考试已结束，继续积累吧</template>
          </h2>
          <h2 v-else>还没有设置考试年份</h2>
          <p>{{ plan.examDate ? `系统判定考试时间：${plan.examDate} · 当前阶段：${phase.name}` : '在右侧选择考试年份，系统会自动判定考试时间并开启专属倒计时。' }}</p>
        </div>
        <div class="banner-progress">
          <div class="bp-top">
            <span>今日任务进度</span>
            <b>{{ plan.completedCount }} / {{ plan.totalCount }}</b>
          </div>
          <div class="progress green" style="height: 10px">
            <span :style="{ width: Math.round((plan.completedCount / Math.max(1, plan.totalCount)) * 100) + '%' }"></span>
          </div>
          <span class="bp-tip">{{ plan.completedCount === plan.totalCount ? '今日任务全部完成，太棒了' : '完成任务后进度会自动更新' }}</span>
        </div>
      </section>

      <div class="plan-grid">
        <!-- 今日任务 -->
        <div class="plan-main">
          <div class="card">
            <div class="card-head">
              <div class="card-title"><CalendarCheck2 :size="18" /> 今日学习任务</div>
              <div class="head-actions">
                <span class="badge badge-primary">完成 {{ plan.completedCount }} / {{ plan.totalCount }}</span>
                <button class="btn btn-sm btn-outline" type="button" @click="openCreate"><Plus :size="14" /> 新建计划</button>
              </div>
            </div>
            <div class="task-cards">
              <div v-for="t in plan.tasks" :key="t.id" class="task-card" :class="{ done: t.completed }">
                <div class="task-icon" :style="{ background: (taskColors[t.taskType] || '#1b5e9e') + '15', color: taskColors[t.taskType] || '#1b5e9e' }">
                  <component :is="taskIcons[t.taskType] || PencilLine" :size="22" />
                </div>
                <div class="task-body">
                  <div class="task-top">
                    <div>
                      <div class="task-name">
                        {{ t.title }}
                        <span v-if="t.taskType === 'custom'" class="task-tag">自定义</span>
                      </div>
                      <div class="task-desc">{{ t.description }}</div>
                    </div>
                    <span class="task-status" :class="{ done: t.completed }">
                      <Check v-if="t.completed" :size="13" />
                      {{ t.completed ? '已完成' : '进行中' }}
                    </span>
                  </div>
                  <div v-if="t.taskType === 'custom'" class="task-free" :class="{ 'custom-done': t.completed }">
                    {{ t.completed ? '已打卡完成' : (t.targetCount > 0 ? `目标 ${t.targetCount} 题，完成后点击右侧「完成打卡」` : '完成后点击右侧「完成打卡」') }}
                  </div>
                  <div v-else-if="t.targetCount > 0" class="task-progress">
                    <div class="progress" :class="t.completed ? 'green' : ''">
                      <span :style="{ width: Math.min(100, (t.doneCount / t.targetCount) * 100) + '%' }"></span>
                    </div>
                    <span class="task-count">{{ t.doneCount }} / {{ t.targetCount }} 题</span>
                  </div>
                  <div v-else class="task-free">今日暂无待复习错题，保持良好状态即可</div>
                  <div class="task-actions">
                    <button
                      v-if="t.taskType === 'custom'"
                      class="btn btn-sm"
                      :class="t.completed ? 'btn-outline' : 'btn-primary'"
                      :disabled="t.completed"
                      type="button"
                      @click="completeTask(t)"
                    >
                      <Check :size="14" /> {{ t.completed ? '已打卡' : '完成打卡' }}
                    </button>
                    <button v-else class="btn btn-sm btn-primary" @click="goTask(t)">
                      {{ t.completed ? '再练一组' : '去完成' }} <ArrowRight :size="14" />
                    </button>
                  </div>
                </div>
              </div>
            </div>
            <div class="quick-links">
              <span class="muted">快捷入口：</span>
              <button class="chip-btn" @click="goFreePractice('chapter')"><Target :size="13" /> 章节练习</button>
              <button class="chip-btn" @click="goFreePractice('random')"><PencilLine :size="13" /> 随机练习</button>
              <button class="chip-btn" @click="goFreePractice('smart')"><Sparkles :size="13" /> 智能组题</button>
              <button class="chip-btn" @click="router.push('/exam')"><Clock :size="13" /> 模拟考试</button>
            </div>
          </div>

          <!-- 阶段建议 -->
          <div class="card">
            <div class="card-head">
              <div class="card-title"><Flag :size="18" /> {{ phase.name }} · 阶段备考建议</div>
            </div>
            <p class="phase-desc">{{ phase.desc }}</p>
            <ul class="phase-tips">
              <li v-for="(tip, i) in phase.tips" :key="i"><span>{{ i + 1 }}</span>{{ tip }}</li>
            </ul>
          </div>
        </div>

        <!-- 右侧设置 & 提示 -->
        <aside class="plan-side">
          <div class="card">
            <div class="card-head"><div class="card-title"><Target :size="18" /> 目标设置</div></div>
            <div class="field" style="margin-bottom: 14px">
              <label>考试年份（自动判定考试时间）</label>
              <select v-model.number="form.examYear" class="select">
                <option v-for="y in yearSelectOptions" :key="y" :value="y">{{ y }} 年</option>
              </select>
              <span v-if="examDateInfo" class="muted" style="font-size: 12px; line-height: 1.55">
                {{ examDateInfo.year }} 年考试时间：{{ examDateInfo.date }}
                {{ examDateInfo.official ? '（省考试院公告日期）' : '（按往年 4 月第 3 个周六推算，以官方公告为准）' }}
              </span>
            </div>
            <div class="field" style="margin-bottom: 16px">
              <label>每日刷题目标（题）</label>
              <input v-model.number="form.dailyGoal" type="number" min="1" max="200" class="input" />
            </div>
            <button class="btn btn-primary btn-block" :disabled="saving" @click="saveSetting">
              <span v-if="saving" class="spinner light"></span>
              <Save v-else :size="16" />
              {{ saving ? '保存中…' : '保存目标' }}
            </button>
          </div>

          <div class="card tips-card">
            <div class="card-head"><div class="card-title"><Lightbulb :size="18" /> 今日提醒</div></div>
            <div class="tips-list">
              <div v-for="(tip, i) in plan.tips" :key="i" class="tip-item">
                <span class="tip-dot"></span>
                <p>{{ tip }}</p>
              </div>
            </div>
          </div>
        </aside>
      </div>
    </template>

    <Modal v-model="showCreate" title="新建学习计划" width="520px">
      <div class="field" style="margin-bottom: 14px">
        <label>计划标题</label>
        <input v-model="planForm.title" class="input" maxlength="50" placeholder="例如：背诵英语高频词 30 个" />
      </div>
      <div class="field" style="margin-bottom: 14px">
        <label>计划说明（可选）</label>
        <input v-model="planForm.description" class="input" maxlength="200" placeholder="补充说明，如资料来源、完成时间" />
      </div>
      <div class="field" style="margin-bottom: 4px">
        <label>目标题数（可选，0 表示不计题数）</label>
        <input v-model.number="planForm.targetCount" type="number" min="0" max="200" class="input" />
      </div>
      <template #footer>
        <button class="btn btn-outline" type="button" @click="showCreate = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="creating" @click="createPlan">
          <span v-if="creating" class="spinner light"></span>
          {{ creating ? '创建中…' : '创建计划' }}
        </button>
      </template>
    </Modal>
  </div>
</template>

<style scoped>
.plan-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 26px;
  flex-wrap: wrap;
  padding: 28px 30px;
  border-radius: 22px;
  background:
    radial-gradient(circle at 88% 10%, rgba(39,119,181, 0.2), transparent 42%),
    linear-gradient(120deg, #101c2b, #312e81 60%, #154b7d);
  color: #fff;
  box-shadow: 0 18px 40px rgba(49, 46, 129, 0.28);
}
.banner-pill { display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; background: rgba(255, 255, 255, 0.12); border: 1px solid rgba(255, 255, 255, 0.18); padding: 4px 11px; border-radius: 999px; color: #dcecf8; margin-bottom: 12px; }
.plan-banner h2 { font-size: 25px; font-weight: 750; letter-spacing: -0.01em; }
.plan-banner h2 em { font-style: normal; color: #c9651f; font-size: 32px; margin: 0 2px; }
.plan-banner p { font-size: 13px; color: #c3c8fb; margin-top: 6px; }
.banner-progress { min-width: 250px; flex: 1; max-width: 360px; }
.bp-top { display: flex; justify-content: space-between; font-size: 13px; color: #dcecf8; margin-bottom: 8px; }
.bp-top b { color: #fff; }
.banner-progress .progress { background: rgba(255, 255, 255, 0.16); }
.banner-progress .progress span { background: linear-gradient(90deg, #b9e6d4, #3cb98f); }
.bp-tip { display: block; font-size: 12px; color: #aeb4f5; margin-top: 8px; }
.plan-grid { display: grid; grid-template-columns: 1.65fr 1fr; gap: 18px; align-items: start; }
.plan-main { display: flex; flex-direction: column; gap: 18px; }
.plan-side { display: flex; flex-direction: column; gap: 18px; }
.task-cards { display: flex; flex-direction: column; gap: 13px; }
.task-card { display: flex; gap: 14px; padding: 16px; border: 1px solid var(--border); border-radius: 15px; background: #fff; transition: all 0.18s; }
.task-card.done { background: #f6fef9; border-color: #d8f1e6; }
.task-icon { width: 46px; height: 46px; border-radius: 13px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.task-body { flex: 1; min-width: 0; }
.task-top { display: flex; justify-content: space-between; gap: 10px; align-items: flex-start; }
.task-name { font-size: 15px; font-weight: 650; }
.task-desc { font-size: 12.5px; color: var(--text-3); margin-top: 3px; line-height: 1.55; }
.task-status { display: inline-flex; align-items: center; gap: 4px; font-size: 11.5px; font-weight: 600; padding: 3px 9px; border-radius: 999px; background: #eef5fb; color: var(--brand-700); white-space: nowrap; }
.task-status.done { background: #d8f1e6; color: #0c634a; }
.task-progress { display: flex; align-items: center; gap: 10px; margin-top: 11px; }
.task-progress .progress { flex: 1; height: 7px; }
.task-count { font-size: 12px; color: var(--text-3); min-width: 56px; text-align: right; }
.task-free { font-size: 12.5px; color: #0f7b5a; margin-top: 10px; }
.task-actions { margin-top: 12px; }
.quick-links { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 18px; padding-top: 16px; border-top: 1px dashed var(--border); font-size: 12.5px; }
.chip-btn { display: inline-flex; align-items: center; gap: 4px; border: 1px solid var(--border); background: #f8fbfd; color: var(--text-2); padding: 5px 11px; border-radius: 999px; font-size: 12.5px; cursor: pointer; transition: all 0.15s; }
.chip-btn:hover { border-color: var(--brand-400); color: var(--brand-700); background: var(--brand-50); }
.phase-desc { font-size: 13.5px; color: var(--text-2); line-height: 1.7; margin-bottom: 12px; }
.phase-tips { display: flex; flex-direction: column; gap: 9px; }
.phase-tips li { display: flex; gap: 10px; font-size: 13.5px; color: var(--text-2); line-height: 1.65; }
.phase-tips li span { width: 21px; height: 21px; border-radius: 7px; background: var(--brand-50); color: var(--brand-700); font-size: 12px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex-shrink: 0; margin-top: 1px; }
.tips-list { display: flex; flex-direction: column; gap: 11px; }
.tip-item { display: flex; gap: 9px; align-items: flex-start; }
.tip-dot { width: 6px; height: 6px; border-radius: 50%; background: var(--brand-500); margin-top: 8px; flex-shrink: 0; }
.tip-item p { font-size: 13px; color: var(--text-2); line-height: 1.65; }
.spinner.light { border-color: rgba(255, 255, 255, 0.4); border-top-color: #fff; width: 15px; height: 15px; }
.head-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.task-tag { display: inline-block; font-size: 11px; font-weight: 600; color: #154b7d; background: #e0f2fe; border-radius: 999px; padding: 1px 8px; margin-left: 6px; vertical-align: middle; }
.task-free.custom-done { color: #0c634a; font-weight: 600; }
@media (max-width: 1100px) { .plan-grid { grid-template-columns: 1fr; } }
@media (max-width: 640px) { .plan-banner { padding: 22px; } .plan-banner h2 { font-size: 21px; } }
</style>
