<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  Plus,
  School,
  Trash2,
  UserPlus,
  Users,
  X,
} from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { classApi } from '@/api'
import type { ClassVO, StudentBrief } from '@/api/types'
import { useToast } from '@/composables/useToast'

const toast = useToast()
const role = 'teacher' as const

const loading = ref(true)
const classes = ref<ClassVO[]>([])
const createOpen = ref(false)
const creating = ref(false)
const form = reactive({ name: '', description: '' })

const studentOpen = ref(false)
const activeClass = ref<ClassVO | null>(null)
const students = ref<StudentBrief[]>([])
const candidates = ref<StudentBrief[]>([])
const loadingStudents = ref(false)
const adding = ref(false)
const selected = ref<string[]>([])

async function load() {
  loading.value = true
  try {
    classes.value = await classApi.list(role)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}
onMounted(load)

function openCreate() {
  form.name = ''
  form.description = ''
  createOpen.value = true
}

async function doCreate() {
  if (!form.name.trim()) {
    toast.error('请输入班级名称')
    return
  }
  creating.value = true
  try {
    await classApi.create(role, { name: form.name.trim(), description: form.description.trim() || undefined })
    toast.success('班级已创建')
    createOpen.value = false
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    creating.value = false
  }
}

async function removeClass(c: ClassVO) {
  if (!window.confirm(`确认删除班级「${c.name}」？班级下的作业与提交记录会一并清除，学生将移出班级。`)) return
  try {
    await classApi.remove(role, c.id)
    toast.success('已删除')
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  }
}

async function openStudents(c: ClassVO) {
  activeClass.value = c
  studentOpen.value = true
  adding.value = false
  selected.value = []
  await loadStudents()
}

async function loadStudents() {
  if (!activeClass.value) return
  loadingStudents.value = true
  try {
    const [st, cand] = await Promise.all([
      classApi.students(role, activeClass.value.id),
      classApi.candidates(role, activeClass.value.id),
    ])
    students.value = st
    candidates.value = cand
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loadingStudents.value = false
  }
}

function toggle(id: string) {
  selected.value = selected.value.includes(id) ? selected.value.filter((x) => x !== id) : [...selected.value, id]
}

async function doAssign() {
  if (!activeClass.value || !selected.value.length) {
    toast.error('请先勾选学生')
    return
  }
  try {
    await classApi.assign(role, activeClass.value.id, selected.value)
    toast.success(`已加入 ${selected.value.length} 名学生`)
    adding.value = false
    selected.value = []
    await loadStudents()
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  }
}

async function removeStudent(s: StudentBrief) {
  if (!activeClass.value) return
  try {
    await classApi.removeStudent(role, activeClass.value.id, s.id)
    toast.success('已移出班级')
    await loadStudents()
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
        <h1 class="page-title">班级管理</h1>
        <p class="page-subtitle">创建自己的教学班并分配学生；作业与学情都按班级组织</p>
      </div>
      <button class="btn btn-primary" type="button" @click="openCreate"><Plus :size="15" /> 新建班级</button>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载班级…</div>

    <div v-else-if="!classes.length" class="card empty">
      <School :size="28" />
      <strong>还没有班级</strong>
      <div>先创建一个教学班，再把学生分配进来</div>
      <button class="btn btn-primary btn-sm" type="button" @click="openCreate"><Plus :size="14" /> 新建班级</button>
    </div>

    <div v-else class="tc-grid">
      <div v-for="c in classes" :key="c.id" class="card tc-card">
        <div class="tc-head">
          <div class="tc-name">{{ c.name }}</div>
          <span class="badge badge-primary">{{ c.studentCount }} 名学生</span>
        </div>
        <p class="tc-desc">{{ c.description || '暂无班级说明' }}</p>
        <div class="tc-foot">
          <span class="muted">创建于 {{ c.createTime?.slice(0, 10) }}</span>
          <div class="tc-actions">
            <button class="btn btn-sm btn-outline" type="button" @click="openStudents(c)"><Users :size="13" /> 学生管理</button>
            <button class="btn btn-sm btn-danger" type="button" @click="removeClass(c)"><Trash2 :size="13" /> 删除</button>
          </div>
        </div>
      </div>
    </div>

    <Modal v-model="createOpen" title="新建班级" width="460px">
      <div class="field">
        <label>班级名称</label>
        <input v-model="form.name" class="input" maxlength="50" placeholder="如：2026 计算机一班" />
      </div>
      <div class="field" style="margin-top: 12px">
        <label>班级说明</label>
        <textarea v-model="form.description" class="textarea" maxlength="200" placeholder="选填，如：冲刺阶段小班" />
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="createOpen = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="creating" @click="doCreate">{{ creating ? '创建中…' : '创建' }}</button>
      </template>
    </Modal>

    <Modal v-model="studentOpen" :title="`${activeClass?.name || ''} · 学生管理`" width="560px">
      <div class="sm-head">
        <span class="muted">共 {{ students.length }} 名学生</span>
        <button v-if="!adding" class="btn btn-sm btn-primary" type="button" @click="adding = true"><UserPlus :size="13" /> 添加学生</button>
        <button v-else class="btn btn-sm btn-ghost" type="button" @click="adding = false"><X :size="13" /> 取消添加</button>
      </div>

      <div v-if="adding" class="sm-candidates">
        <div class="sm-sub">可选学生（未分班或已在本班）</div>
        <div v-if="!candidates.length" class="empty" style="padding: 18px">没有可添加的学生，请先由管理员创建学生账号</div>
        <div v-else class="sm-cand-list">
          <label v-for="s in candidates" :key="s.id" class="sm-cand">
            <input type="checkbox" :checked="selected.includes(s.id)" @change="toggle(s.id)" />
            <span class="sm-name">{{ s.nickname || s.username }}</span>
            <span class="muted">{{ s.username }} · {{ s.targetMajor || '未填专业' }}</span>
            <span v-if="s.classId === activeClass?.id" class="badge badge-green">本班</span>
          </label>
        </div>
        <div class="sm-actions">
          <button class="btn btn-primary btn-sm" type="button" :disabled="!selected.length" @click="doAssign">
            加入班级（{{ selected.length }}）
          </button>
        </div>
      </div>

      <div v-if="loadingStudents" class="loading-box">加载中…</div>
      <div v-else-if="!students.length" class="empty" style="padding: 20px">班级里还没有学生</div>
      <div v-else class="sm-list">
        <div v-for="s in students" :key="s.id" class="sm-row">
          <div class="sm-avatar">{{ (s.nickname || s.username).slice(0, 1) }}</div>
          <div class="sm-info">
            <div class="sm-name">{{ s.nickname || s.username }}</div>
            <div class="muted" style="font-size: 12px">{{ s.username }} · {{ s.targetMajor || '未填专业' }}</div>
          </div>
          <button class="btn btn-sm btn-ghost" type="button" title="移出班级" @click="removeStudent(s)"><X :size="14" /> 移出</button>
        </div>
      </div>
    </Modal>
  </div>
</template>

<style scoped>
.tc-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(280px, 1fr)); gap: 14px; }
.tc-card { display: flex; flex-direction: column; gap: 8px; }
.tc-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.tc-name { font-size: 15.5px; font-weight: 650; color: var(--text-1); }
.tc-desc { font-size: 13px; color: var(--text-2); min-height: 22px; flex: 1; line-height: 1.65; }
.tc-foot { display: flex; align-items: center; justify-content: space-between; gap: 8px; border-top: 1px solid var(--border); padding-top: 10px; flex-wrap: wrap; }
.tc-actions { display: flex; gap: 6px; }

.sm-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.sm-candidates { border: 1px dashed var(--border-strong); border-radius: var(--radius-md); padding: 10px 12px; margin-bottom: 12px; background: var(--surface-2); }
.sm-sub { font-size: 12px; color: var(--text-3); margin-bottom: 6px; }
.sm-cand-list { max-height: 160px; overflow-y: auto; display: flex; flex-direction: column; gap: 2px; }
.sm-cand { display: flex; align-items: center; gap: 8px; padding: 6px 4px; font-size: 13px; cursor: pointer; border-radius: var(--radius-sm); }
.sm-cand:hover { background: var(--surface-3); }
.sm-actions { display: flex; justify-content: flex-end; margin-top: 8px; }
.sm-list { display: flex; flex-direction: column; }
.sm-row { display: flex; align-items: center; gap: 10px; padding: 9px 4px; border-bottom: 1px solid var(--ink-100); }
.sm-row:last-child { border-bottom: none; }
.sm-avatar { width: 30px; height: 30px; border-radius: 50%; background: var(--brand-50); color: var(--brand-700); display: flex; align-items: center; justify-content: center; font-weight: 600; font-size: 13px; flex-shrink: 0; }
.sm-info { flex: 1; min-width: 0; }
.sm-name { font-size: 13.5px; font-weight: 600; color: var(--text-1); }
</style>
