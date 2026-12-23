<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Plus, School, Trash2, Users } from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { classApi } from '@/api'
import type { ClassVO, StudentBrief } from '@/api/types'
import { useToast } from '@/composables/useToast'

const toast = useToast()
const role = 'admin' as const

const loading = ref(true)
const classes = ref<ClassVO[]>([])
const createOpen = ref(false)
const creating = ref(false)
const form = reactive({ name: '', description: '' })

const studentOpen = ref(false)
const activeClass = ref<ClassVO | null>(null)
const students = ref<StudentBrief[]>([])
const loadingStudents = ref(false)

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
  if (!form.name.trim()) { toast.error('请输入班级名称'); return }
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
  if (!window.confirm(`确认删除班级「${c.name}」？其下作业与提交记录会一并清除。`)) return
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
  loadingStudents.value = true
  students.value = []
  try {
    students.value = await classApi.students(role, c.id)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loadingStudents.value = false
  }
}

async function removeStudent(s: StudentBrief) {
  if (!activeClass.value) return
  try {
    await classApi.removeStudent(role, activeClass.value.id, s.id)
    toast.success('已移出班级')
    students.value = students.value.filter((x) => x.id !== s.id)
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
        <p class="page-subtitle">查看全平台教学班级、授课教师与学生规模；班级由教师端创建与维护</p>
      </div>
      <button class="btn btn-primary" type="button" @click="openCreate"><Plus :size="15" /> 新建班级</button>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载班级…</div>
    <div v-else-if="!classes.length" class="card empty">
      <School :size="28" />
      <strong>暂无班级</strong>
      <div>教师登录后可在「班级管理」创建班级</div>
    </div>

    <div v-else class="table-wrap">
      <table class="table">
        <thead>
          <tr><th>班级</th><th>授课教师</th><th>学生数</th><th>说明</th><th>创建时间</th><th style="width: 150px">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="c in classes" :key="c.id">
            <td style="font-weight: 600">{{ c.name }}</td>
            <td>{{ c.teacherName }}</td>
            <td><span class="badge badge-primary">{{ c.studentCount }} 人</span></td>
            <td class="muted">{{ c.description || '—' }}</td>
            <td>{{ c.createTime?.slice(0, 10) }}</td>
            <td>
              <div class="flex gap-8">
                <button class="btn btn-sm btn-outline" type="button" @click="openStudents(c)"><Users :size="13" /> 学生</button>
                <button class="btn btn-sm btn-danger" type="button" @click="removeClass(c)"><Trash2 :size="13" /></button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <Modal v-model="createOpen" title="新建班级" width="440px">
      <div class="field">
        <label>班级名称</label>
        <input v-model="form.name" class="input" maxlength="50" placeholder="如：2026 英语强化班" />
      </div>
      <div class="field" style="margin-top: 12px">
        <label>班级说明</label>
        <textarea v-model="form.description" class="textarea" maxlength="200" placeholder="选填" />
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="createOpen = false">取消</button>
        <button class="btn btn-primary" type="button" :disabled="creating" @click="doCreate">{{ creating ? '创建中…' : '创建' }}</button>
      </template>
    </Modal>

    <Modal v-model="studentOpen" :title="`${activeClass?.name || ''} · 学生`" width="520px">
      <div v-if="loadingStudents" class="loading-box">加载中…</div>
      <div v-else-if="!students.length" class="empty" style="padding: 22px">班级暂无学生，请教师在「班级管理 · 学生管理」中添加</div>
      <div v-else>
        <div v-for="s in students" :key="s.id" class="ac-row">
          <div class="ac-avatar">{{ (s.nickname || s.username).slice(0, 1) }}</div>
          <div class="ac-info">
            <div style="font-weight: 600; font-size: 13.5px">{{ s.nickname || s.username }}</div>
            <div class="muted" style="font-size: 12px">{{ s.username }} · {{ s.targetMajor || '未填专业' }}</div>
          </div>
          <button class="btn btn-sm btn-ghost" type="button" @click="removeStudent(s)">移出</button>
        </div>
      </div>
    </Modal>
  </div>
</template>

<style scoped>
.ac-row { display: flex; align-items: center; gap: 10px; padding: 9px 2px; border-bottom: 1px solid var(--ink-100); }
.ac-row:last-child { border-bottom: none; }
.ac-avatar { width: 30px; height: 30px; border-radius: 50%; background: var(--brand-50); color: var(--brand-700); display: flex; align-items: center; justify-content: center; font-weight: 600; font-size: 13px; flex-shrink: 0; }
.ac-info { flex: 1; min-width: 0; }
</style>
