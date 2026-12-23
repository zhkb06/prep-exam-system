<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  ClipboardList,
  FileText,
  Plus,
  Trash2,
  Users,
} from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { assignmentApi, classApi, examApi, metaApi } from '@/api'
import type {
  AssignmentSubmission,
  ClassVO,
  Paper,
  SubjectVO,
  TeacherAssignment,
} from '@/api/types'
import { useToast } from '@/composables/useToast'

const toast = useToast()
const role = 'teacher' as const

const loading = ref(true)
const list = ref<TeacherAssignment[]>([])
const classes = ref<ClassVO[]>([])
const subjects = ref<SubjectVO[]>([])
const papers = ref<Paper[]>([])
const classFilter = ref('')

const createOpen = ref(false)
const creating = ref(false)
const form = reactive({
  classId: '',
  title: '',
  description: '',
  mode: 'chapter' as 'chapter' | 'paper',
  subjectId: '',
  chapterId: '',
  paperId: '',
  count: 10,
  dueLocal: '',
})

const subOpen = ref(false)
const activeAssignment = ref<TeacherAssignment | null>(null)
const submissions = ref<AssignmentSubmission[]>([])
const loadingSubs = ref(false)

const formChapters = computed(() => {
  const s = subjects.value.find((x) => x.id === form.subjectId)
  return s ? s.chapters : []
})
const formPapers = computed(() => papers.value.filter((p) => !form.subjectId || p.subjectId === form.subjectId))

async function load() {
  loading.value = true
  try {
    list.value = await assignmentApi.teacherList(classFilter.value || undefined)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    const [c, s, p] = await Promise.all([classApi.list(role), metaApi.subjects(), examApi.papers()])
    classes.value = c
    subjects.value = s
    papers.value = p
  } catch {
    // 下拉数据失败不阻断列表
  }
  await load()
})

watch(classFilter, () => { void load() })
watch(() => form.subjectId, () => {
  form.chapterId = ''
  if (form.mode === 'paper') {
    const first = formPapers.value[0]
    form.paperId = first ? first.id : ''
  }
})

function openCreate() {
  form.classId = classes.value[0]?.id || ''
  form.title = ''
  form.description = ''
  form.mode = 'chapter'
  form.subjectId = subjects.value[0]?.id || ''
  form.chapterId = ''
  form.paperId = ''
  form.count = 10
  const due = new Date(Date.now() + 3 * 86400000)
  const pad = (n: number) => String(n).padStart(2, '0')
  form.dueLocal = `${due.getFullYear()}-${pad(due.getMonth() + 1)}-${pad(due.getDate())}T${pad(due.getHours())}:${pad(due.getMinutes())}`
  createOpen.value = true
}

function toServerTime(local: string): string {
  if (!local) return ''
  const [d, t] = local.split('T')
  const time = (t || '23:59').slice(0, 5)
  return `${d} ${time}:00`
}

async function doCreate() {
  if (!form.classId) { toast.error('请先创建班级'); return }
  if (!form.title.trim()) { toast.error('请输入作业标题'); return }
  if (!form.dueLocal) { toast.error('请设置截止时间'); return }
  if (form.mode === 'paper' && !form.paperId) { toast.error('请选择套卷'); return }
  creating.value = true
  try {
    const payload: Parameters<typeof assignmentApi.create>[0] = {
      classId: form.classId,
      title: form.title.trim(),
      description: form.description.trim() || undefined,
      dueTime: toServerTime(form.dueLocal),
    }
    if (form.mode === 'paper') {
      payload.paperId = form.paperId
      payload.subjectId = form.subjectId || undefined
    } else {
      payload.subjectId = form.subjectId || undefined
      payload.chapterId = form.chapterId || undefined
      payload.count = Number(form.count) || 10
    }
    await assignmentApi.create(payload)
    toast.success('作业已布置')
    createOpen.value = false
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    creating.value = false
  }
}

async function remove(a: TeacherAssignment) {
  if (!window.confirm(`确认删除作业「${a.title}」？学生已提交的记录会一并清除。`)) return
  try {
    await assignmentApi.remove(a.id)
    toast.success('已删除')
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  }
}

async function openSubs(a: TeacherAssignment) {
  activeAssignment.value = a
  subOpen.value = true
  loadingSubs.value = true
  submissions.value = []
  try {
    submissions.value = await assignmentApi.submissions(a.id)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loadingSubs.value = false
  }
}

function fmtTime(s: string | null): string {
  if (!s) return '—'
  return s.replace('T', ' ').slice(0, 16)
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">作业管理</h1>
        <p class="page-subtitle">按班级布置作业（套卷或章节抽题），学生提交后自动判分并统计</p>
      </div>
      <div class="flex gap-8">
        <select v-model="classFilter" class="select" style="width: 180px">
          <option value="">全部班级</option>
          <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}</option>
        </select>
        <button class="btn btn-primary" type="button" :disabled="!classes.length" @click="openCreate">
          <Plus :size="15" /> 布置作业
        </button>
      </div>
    </div>

    <div v-if="!classes.length && !loading" class="card empty">
      <Users :size="28" />
      <strong>还没有班级</strong>
      <div>先到「班级管理」创建班级并分配学生，再来布置作业</div>
      <router-link to="/teacher/classes" class="btn btn-primary btn-sm">去创建班级</router-link>
    </div>

    <div v-else-if="loading" class="loading-box"><span class="spinner"></span> 加载作业…</div>

    <div v-else-if="!list.length" class="card empty">
      <ClipboardList :size="28" />
      <strong>暂无作业</strong>
      <div>点击右上角「布置作业」为本班学生布置第一份作业</div>
    </div>

    <div v-else class="table-wrap">
      <table class="table">
        <thead>
          <tr>
            <th>作业</th>
            <th>班级</th>
            <th>科目</th>
            <th>题量 / 满分</th>
            <th>提交情况</th>
            <th>平均分</th>
            <th>截止时间</th>
            <th style="width: 170px">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="a in list" :key="a.id">
            <td>
              <div style="font-weight: 600">{{ a.title }}</div>
              <div v-if="a.description" class="muted" style="font-size: 12px">{{ a.description }}</div>
            </td>
            <td>{{ a.className }}</td>
            <td>{{ a.subjectName || '综合' }}</td>
            <td>{{ a.totalCount }} 题 / {{ a.totalScore }} 分</td>
            <td>
              <span class="badge" :class="a.submittedCount >= a.studentCount && a.studentCount > 0 ? 'badge-green' : 'badge-primary'">
                {{ a.submittedCount }} / {{ a.studentCount }}
              </span>
            </td>
            <td class="num">{{ a.avgScore }}</td>
            <td>{{ a.dueTime }}</td>
            <td>
              <div class="flex gap-8">
                <button class="btn btn-sm btn-outline" type="button" @click="openSubs(a)"><FileText :size="13" /> 提交情况</button>
                <button class="btn btn-sm btn-danger" type="button" @click="remove(a)"><Trash2 :size="13" /></button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <Modal v-model="createOpen" title="布置作业" width="560px">
      <div class="form-grid">
        <div class="field">
          <label>班级</label>
          <select v-model="form.classId" class="select">
            <option v-for="c in classes" :key="c.id" :value="c.id">{{ c.name }}（{{ c.studentCount }} 人）</option>
          </select>
        </div>
        <div class="field">
          <label>截止时间</label>
          <input v-model="form.dueLocal" type="datetime-local" class="input" />
        </div>
        <div class="field span-2">
          <label>作业标题</label>
          <input v-model="form.title" class="input" maxlength="80" placeholder="如：政治 · 马原部分限时练习" />
        </div>
        <div class="field span-2">
          <label>作业说明</label>
          <textarea v-model="form.description" class="textarea" maxlength="500" placeholder="选填，如：完成后对照解析订正错题" style="min-height: 70px" />
        </div>
        <div class="field span-2">
          <label>出题方式</label>
          <div class="seg-tabs">
            <button type="button" :class="{ active: form.mode === 'chapter' }" @click="form.mode = 'chapter'">按科目/章节抽题</button>
            <button type="button" :class="{ active: form.mode === 'paper' }" @click="form.mode = 'paper'">使用现成套卷</button>
          </div>
        </div>
        <div class="field">
          <label>科目</label>
          <select v-model="form.subjectId" class="select">
            <option value="">（不限）</option>
            <option v-for="s in subjects" :key="s.id" :value="s.id">{{ s.name }}</option>
          </select>
        </div>
        <template v-if="form.mode === 'chapter'">
          <div class="field">
            <label>章节</label>
            <select v-model="form.chapterId" class="select">
              <option value="">（整科均匀抽取）</option>
              <option v-for="c in formChapters" :key="c.id" :value="c.id">{{ c.name }}</option>
            </select>
          </div>
          <div class="field span-2">
            <label>题目数量（1~50）</label>
            <input v-model.number="form.count" type="number" min="1" max="50" class="input" />
          </div>
        </template>
        <div v-else class="field span-2">
          <label>套卷</label>
          <select v-model="form.paperId" class="select">
            <option value="">请选择套卷</option>
            <option v-for="p in formPapers" :key="p.id" :value="p.id">{{ p.title }}（{{ p.questionCount }} 题 / {{ p.totalScore }} 分）</option>
          </select>
        </div>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="createOpen = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="creating" @click="doCreate">{{ creating ? '布置中…' : '布置作业' }}</button>
      </template>
    </Modal>

    <Modal v-model="subOpen" :title="`${activeAssignment?.title || ''} · 提交情况`" width="640px">
      <div v-if="loadingSubs" class="loading-box">加载中…</div>
      <div v-else-if="!submissions.length" class="empty" style="padding: 24px">还没有学生提交</div>
      <div v-else class="table-wrap">
        <table class="table">
          <thead>
            <tr><th>学生</th><th>得分</th><th>答对</th><th>提交时间</th></tr>
          </thead>
          <tbody>
            <tr v-for="s in submissions" :key="s.studentId">
              <td>{{ s.studentName }} <span class="muted">@{{ s.username }}</span></td>
              <td class="num"><b>{{ s.score }}</b> / {{ activeAssignment?.totalScore }}</td>
              <td>{{ s.correctCount }} / {{ s.totalCount }}</td>
              <td>{{ fmtTime(s.submitTime) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </Modal>
  </div>
</template>
