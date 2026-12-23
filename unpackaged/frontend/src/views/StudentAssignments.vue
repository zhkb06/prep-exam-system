<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  CheckCircle2,
  ClipboardList,
  Clock,
  FileText,
  Send,
  UserRound,
} from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import QuestionPanel from '@/components/QuestionPanel.vue'
import { assignmentApi } from '@/api'
import type { AssignmentDetail, AssignmentResult, StudentAssignment } from '@/api/types'
import { useToast } from '@/composables/useToast'

const toast = useToast()

const loading = ref(true)
const list = ref<StudentAssignment[]>([])
const detailOpen = ref(false)
const detail = ref<AssignmentDetail | null>(null)
const detailLoading = ref(false)
const answers = reactive<Record<string, string>>({})
const submitting = ref(false)
const result = ref<AssignmentResult | null>(null)

const pendingCount = computed(() => list.value.filter((a) => !a.submitted && !a.overdue).length)
const doneCount = computed(() => list.value.filter((a) => a.submitted).length)

async function load() {
  loading.value = true
  try {
    list.value = await assignmentApi.studentList()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function statusOf(a: StudentAssignment): { text: string; cls: string } {
  if (a.submitted) return { text: `已提交 ${a.score} 分`, cls: 'badge-green' }
  if (a.overdue) return { text: '已截止', cls: 'badge-red' }
  return { text: '待完成', cls: 'badge-amber' }
}

async function openDetail(a: StudentAssignment) {
  detailOpen.value = true
  detail.value = null
  result.value = null
  for (const k of Object.keys(answers)) delete answers[k]
  detailLoading.value = true
  try {
    detail.value = await assignmentApi.studentDetail(a.id)
  } catch (e) {
    toast.error((e as Error).message)
    detailOpen.value = false
  } finally {
    detailLoading.value = false
  }
}

async function doSubmit() {
  if (!detail.value) return
  const unanswered = detail.value.questions.filter((q) => !(answers[q.id] || '').trim()).length
  if (unanswered > 0) {
    toast.error(`还有 ${unanswered} 道题未作答，请完成后再提交`)
    return
  }
  submitting.value = true
  try {
    const payload = detail.value.questions.map((q) => ({ questionId: q.id, userAnswer: (answers[q.id] || '').trim() }))
    const res = await assignmentApi.submit(detail.value.id, payload)
    result.value = res
    toast.success(`提交成功：${res.score} / ${res.totalScore} 分`)
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    submitting.value = false
  }
}

async function redo() {
  detailOpen.value = false
  await load()
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">我的作业</h1>
        <p class="page-subtitle">教师为本班布置的作业，请在截止前完成并提交，系统自动判分</p>
      </div>
      <div class="as-summary">
        <span class="badge badge-amber">待完成 {{ pendingCount }}</span>
        <span class="badge badge-green">已提交 {{ doneCount }}</span>
      </div>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 正在加载作业…</div>

    <div v-else-if="!list.length" class="card empty">
      <ClipboardList :size="28" />
      <strong>暂无作业</strong>
      <div>暂时没有教师为本班布置的作业，先去做几组练习吧</div>
      <router-link to="/practice" class="btn btn-primary btn-sm">去刷题</router-link>
    </div>

    <div v-else class="as-list">
      <div v-for="a in list" :key="a.id" class="card as-item">
        <div class="as-main">
          <div class="as-title-row">
            <span class="as-title">{{ a.title }}</span>
            <span class="badge" :class="statusOf(a).cls">{{ statusOf(a).text }}</span>
          </div>
          <p v-if="a.description" class="as-desc">{{ a.description }}</p>
          <div class="as-meta">
            <span><UserRound :size="13" /> {{ a.teacherName }}</span>
            <span><FileText :size="13" /> {{ a.subjectName || '综合' }}</span>
            <span>{{ a.totalCount }} 题 / {{ a.totalScore }} 分</span>
            <span><Clock :size="13" /> 截止 {{ a.dueTime }}</span>
          </div>
        </div>
        <div class="as-action">
          <button
            class="btn"
            :class="a.submitted ? 'btn-outline' : a.overdue ? 'btn-ghost' : 'btn-primary'"
            type="button"
            :disabled="a.overdue && !a.submitted"
            @click="openDetail(a)"
          >
            {{ a.submitted ? '查看成绩' : a.overdue ? '已截止' : '开始作答' }}
          </button>
        </div>
      </div>
    </div>

    <Modal v-model="detailOpen" :title="detail?.title || '作业详情'" width="780px">
      <div v-if="detailLoading" class="loading-box"><span class="spinner"></span> 加载题目…</div>

      <template v-else-if="detail">
        <div class="as-detail-meta">
          <span class="badge badge-primary">{{ detail.subjectName || '综合' }}</span>
          <span class="muted">{{ detail.teacherName }} · {{ detail.totalCount }} 题 · 满分 {{ detail.totalScore }} 分</span>
          <span class="muted">截止 {{ detail.dueTime }}</span>
        </div>

        <div v-if="result" class="as-result">
          <CheckCircle2 :size="30" />
          <div class="as-result-score">{{ result.score }}<small> / {{ result.totalScore }} 分</small></div>
          <div class="muted">答对 {{ result.correctCount }} / {{ result.totalCount }} 题，成绩已记录</div>
        </div>

        <div v-else-if="detail.submitted" class="as-result">
          <CheckCircle2 :size="30" />
          <div class="as-result-score">{{ detail.score }}<small> / {{ detail.totalScore }} 分</small></div>
          <div class="muted">已于 {{ detail.submitTime }} 提交，答对 {{ detail.correctCount }} / {{ detail.totalCount }} 题</div>
        </div>

        <template v-else>
          <p v-if="detail.description" class="as-detail-desc">{{ detail.description }}</p>
          <div class="as-questions">
            <div v-for="(q, i) in detail.questions" :key="q.id" class="as-question">
              <div class="as-q-no">第 {{ i + 1 }} 题</div>
              <QuestionPanel :question="q" :model-value="answers[q.id] || ''" @update:model-value="answers[q.id] = $event" />
            </div>
          </div>
        </template>
      </template>

      <template #footer>
        <template v-if="detail && !detail.submitted && !result">
          <button class="btn btn-ghost" type="button" @click="detailOpen = false">稍后再做</button>
          <button class="btn btn-primary" type="button" :disabled="submitting" @click="doSubmit">
            <span v-if="submitting" class="spinner light"></span>
            <Send v-else :size="14" />
            {{ submitting ? '提交中…' : '提交作业' }}
          </button>
        </template>
        <button v-else class="btn btn-primary" type="button" @click="redo">关闭</button>
      </template>
    </Modal>
  </div>
</template>

<style scoped>
.as-summary { display: flex; gap: 8px; }
.as-list { display: flex; flex-direction: column; gap: 12px; }
.as-item { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 16px 18px; }
.as-main { min-width: 0; flex: 1; }
.as-title-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.as-title { font-size: 15px; font-weight: 650; color: var(--text-1); }
.as-desc { font-size: 13px; color: var(--text-2); margin-top: 4px; }
.as-meta { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; margin-top: 8px; font-size: 12.5px; color: var(--text-3); }
.as-meta span { display: inline-flex; align-items: center; gap: 4px; }
.as-action { flex-shrink: 0; }

.as-detail-meta { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; font-size: 12.5px; margin-bottom: 12px; }
.as-detail-desc { font-size: 13.5px; color: var(--text-2); background: var(--surface-2); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 10px 12px; margin-bottom: 12px; line-height: 1.7; }
.as-questions { display: flex; flex-direction: column; gap: 12px; }
.as-question { border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 12px 14px; background: var(--surface-2); }
.as-q-no { font-size: 12px; font-weight: 600; color: var(--brand-600); margin-bottom: 4px; }
.as-result { display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 26px 0; color: var(--success-600); text-align: center; }
.as-result-score { font-size: 30px; font-weight: 700; color: var(--text-1); font-variant-numeric: tabular-nums; }
.as-result-score small { font-size: 15px; color: var(--text-3); font-weight: 400; }

@media (max-width: 720px) {
  .as-item { flex-direction: column; align-items: stretch; }
  .as-action { display: flex; justify-content: flex-end; }
}
</style>
