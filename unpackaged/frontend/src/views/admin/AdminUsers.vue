<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Ban, CheckCircle, Plus, RotateCcw, Search, ShieldCheck, Trash2, UserCog, Users } from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { adminApi } from '@/api'
import type { AdminUser, UserCreatePayload } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import { useCatalogStore } from '@/stores/catalog'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'
import { defaultExamYears, examDateOfYear } from '@/utils/examCalendar'

const auth = useAuthStore()
const catalog = useCatalogStore()
const toast = useToast()
const yearOptions = defaultExamYears()

const list = ref<AdminUser[]>([])
const loading = ref(true)
const page = ref(1)
const size = 8
const total = ref(0)
const pages = ref(1)
const filters = reactive({ keyword: '', role: '', status: undefined as number | undefined })

const createOpen = ref(false)
const createSaving = ref(false)
const createForm = reactive({
  username: '', password: '123456', nickname: '', role: 'teacher',
  category: '', examYear: yearOptions[0] as number, targetMajor: '', dailyGoal: 20,
})
const createExamDate = computed(() => (createForm.role === 'student' && createForm.examYear ? examDateOfYear(createForm.examYear) : null))

const roleTarget = ref<AdminUser | null>(null)
const roleValue = ref('student')
const pwdTarget = ref<AdminUser | null>(null)
const pwdValue = ref('')
const statusTarget = ref<AdminUser | null>(null)
const deleteTarget = ref<AdminUser | null>(null)
const deleting = ref(false)

const roleLabel = (role: string) => (role === 'admin' ? '管理员' : role === 'teacher' ? '教师' : '学生')
const roleClass = (role: string) => (role === 'admin' ? 'badge-violet' : role === 'teacher' ? 'badge-cyan' : 'badge-primary')

async function load() {
  loading.value = true
  try {
    const res = await adminApi.users({
      page: page.value, size,
      keyword: filters.keyword.trim() || undefined,
      role: filters.role || undefined,
      status: filters.status,
    })
    list.value = res.records
    total.value = res.total
    pages.value = Math.max(1, res.pages)
  } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}
onMounted(() => {
  void load()
  void catalog.ensure().catch(() => {})
})

function search() { page.value = 1; load() }
function goPage(p: number) { if (p >= 1 && p <= pages.value) { page.value = p; load() } }

function openCreate() {
  createForm.username = ''
  createForm.password = '123456'
  createForm.nickname = ''
  createForm.role = 'teacher'
  createForm.category = ''
  createForm.examYear = yearOptions[0] as number
  createForm.targetMajor = ''
  createForm.dailyGoal = 20
  createOpen.value = true
}

async function submitCreate() {
  if (!createForm.username.trim() || createForm.password.length < 6) { toast.error('请填写用户名与至少 6 位的初始密码'); return }
  if (createForm.role === 'student' && !createForm.category) { toast.error('请选择学生的报考大类'); return }
  createSaving.value = true
  const payload: UserCreatePayload = {
    username: createForm.username.trim(),
    password: createForm.password,
    nickname: createForm.nickname.trim() || undefined,
    role: createForm.role,
    examDate: null,
    // 学生只提交考试年份，后端自动换算考试日期；教师 / 管理员填所属部门
    examYear: createForm.role === 'student' ? createForm.examYear : null,
    targetMajor: createForm.role === 'student' ? createForm.category : createForm.targetMajor.trim() || undefined,
    dailyGoal: createForm.dailyGoal,
  }
  try {
    const created = await adminApi.createUser(payload)
    toast.success(`已创建 ${roleLabel(created.role)} 账号：${created.username}`)
    createOpen.value = false
    await load()
  } catch (e) { toast.error((e as Error).message) } finally { createSaving.value = false }
}

function openRole(user: AdminUser) { roleTarget.value = user; roleValue.value = user.role }
async function submitRole() {
  const user = roleTarget.value; if (!user) return
  roleTarget.value = null
  try {
    const updated = await adminApi.updateUserRole(user.id, roleValue.value)
    toast.success(`已将 ${updated.username} 的角色改为「${roleLabel(updated.role)}」`)
    await load()
  } catch (e) { toast.error((e as Error).message) }
}
function openPwd(user: AdminUser) { pwdTarget.value = user; pwdValue.value = '' }
async function submitPwd() {
  const user = pwdTarget.value; if (!user) return
  if (pwdValue.value.length < 6) { toast.error('新密码至少 6 位'); return }
  pwdTarget.value = null
  try { await adminApi.resetPassword(user.id, pwdValue.value); toast.success(`已重置 ${user.username} 的密码，该用户已被强制下线`); await load() }
  catch (e) { toast.error((e as Error).message) }
}
async function submitStatus() {
  const user = statusTarget.value; if (!user) return
  statusTarget.value = null
  const next = user.status === 1 ? 0 : 1
  try { await adminApi.updateUserStatus(user.id, next); toast.success(next === 0 ? `已禁用 ${user.username}` : `已启用 ${user.username}`); await load() }
  catch (e) { toast.error((e as Error).message) }
}

async function submitDelete() {
  const user = deleteTarget.value; if (!user) return
  deleting.value = true
  try {
    await adminApi.deleteUser(user.id)
    deleteTarget.value = null
    toast.success(`已删除账号 ${user.username}`)
    if (list.value.length <= 1 && page.value > 1) page.value -= 1
    await load()
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    deleting.value = false
  }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">用户与角色</h1>
        <p class="page-subtitle">管理员端职责：创建账号、分配学生/教师/管理员角色、启停账号与重置密码</p>
      </div>
      <button class="btn btn-primary" @click="openCreate"><Plus :size="16" /> 新建账号</button>
    </div>

    <div class="card filter-card">
      <div class="filter-row">
        <div class="search-box"><Search :size="16" /><input v-model="filters.keyword" class="input" placeholder="搜索用户名 / 昵称" @keyup.enter="search" /></div>
        <select v-model="filters.role" class="select" style="width: 140px" @change="search">
          <option value="">全部角色</option><option value="student">学生</option><option value="teacher">教师</option><option value="admin">管理员</option>
        </select>
        <select v-model="filters.status" class="select" style="width: 130px" @change="search">
          <option :value="undefined">全部状态</option><option :value="1">正常</option><option :value="0">已禁用</option>
        </select>
        <button class="btn btn-primary" @click="search"><Search :size="15" /> 查询</button>
        <button class="btn btn-ghost" @click="filters.keyword = ''; filters.role = ''; filters.status = undefined; search()">重置</button>
      </div>
    </div>

    <div class="card">
      <div class="card-head"><div class="card-title"><Users :size="18" /> 用户列表</div><span class="muted" style="font-size: 12.5px">共 {{ total }} 个账号</span></div>
      <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载用户…</div>
      <template v-else-if="list.length">
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>用户</th><th>角色</th><th>报考/部门信息</th><th>状态</th><th>每日目标</th><th>注册时间</th><th style="text-align: right">操作</th></tr></thead>
            <tbody>
              <tr v-for="u in list" :key="u.id">
                <td>
                  <div class="user-cell">
                    <div class="u-avatar" :class="{ admin: u.role === 'admin', teacher: u.role === 'teacher' }">{{ (u.nickname || u.username).slice(0, 1) }}</div>
                    <div><div class="u-name">{{ u.nickname || u.username }}</div><div class="u-id">@{{ u.username }}</div></div>
                  </div>
                </td>
                <td><span class="badge" :class="roleClass(u.role)"><ShieldCheck v-if="u.role !== 'student'" :size="12" />{{ roleLabel(u.role) }}</span></td>
                <td><div class="info-cell"><span>{{ u.targetMajor || '未填写' }}</span><small class="muted">{{ u.role === 'student' ? (u.examDate ? `${u.examDate.slice(0, 4)} 年 · ${u.examDate}` : '未设置考试年份') : '—' }}</small></div></td>
                <td><span class="badge" :class="u.status === 1 ? 'badge-green' : 'badge-red'">{{ u.status === 1 ? '正常' : '已禁用' }}</span></td>
                <td>{{ u.role === 'student' ? u.dailyGoal + ' 题' : '—' }}</td>
                <td class="muted">{{ formatDateTime(u.createTime) }}</td>
                <td>
                  <div class="row-actions">
                    <button class="btn btn-sm btn-outline" :disabled="u.id === auth.user?.id" title="管理员不能修改自己的角色" @click="openRole(u)"><UserCog :size="13" /> 改角色</button>
                    <button class="btn btn-sm btn-outline" :disabled="u.id === auth.user?.id" title="请在个人设置中修改本人密码" @click="openPwd(u)"><RotateCcw :size="13" /> 重置密码</button>
                    <button v-if="u.status === 1" class="btn btn-sm btn-danger" :disabled="u.id === auth.user?.id" @click="statusTarget = u"><Ban :size="13" /> 禁用</button>
                    <button v-else class="btn btn-sm btn-success" @click="statusTarget = u"><CheckCircle :size="13" /> 启用</button>
                    <button class="btn btn-sm btn-danger" :disabled="u.id === auth.user?.id" title="删除账号会同时清除该用户的学习记录" @click="deleteTarget = u"><Trash2 :size="13" /> 删除</button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="pages > 1" class="pagination">
          <span>第 {{ page }} / {{ pages }} 页</span>
          <button class="btn btn-sm btn-outline" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
          <button class="btn btn-sm btn-outline" :disabled="page >= pages" @click="goPage(page + 1)">下一页</button>
        </div>
      </template>
      <div v-else class="empty"><Users :size="32" /><strong>没有符合条件的账号</strong><span>调整筛选条件，或点击右上角新建账号</span></div>
    </div>

    <!-- 新建账号 -->
    <Modal v-model="createOpen" title="新建账号并分配角色" width="580px">
      <div class="form-grid">
        <div class="field"><label>用户名（3~20 位）</label><input v-model="createForm.username" class="input" placeholder="如 teacher01" /></div>
        <div class="field"><label>初始密码（至少 6 位）</label><input v-model="createForm.password" class="input" placeholder="如 123456" /></div>
        <div class="field"><label>昵称</label><input v-model="createForm.nickname" class="input" placeholder="选填" /></div>
        <div class="field"><label>角色（决定进入哪个端）</label><select v-model="createForm.role" class="select"><option value="student">学生端 · student</option><option value="teacher">教师端 · teacher</option><option value="admin">管理员端 · admin</option></select></div>
        <div v-if="createForm.role === 'student'" class="field">
          <label>报考大类</label>
          <select v-model="createForm.category" class="select">
            <option value="" disabled>请选择报考大类</option>
            <option v-for="c in catalog.categories" :key="c.category" :value="c.category">{{ c.category }}（{{ c.majorCount }} 个专业）</option>
          </select>
        </div>
        <div v-else class="field"><label>所属部门 / 教研室</label><input v-model="createForm.targetMajor" class="input" placeholder="如：公共课教研室" /></div>
        <div v-if="createForm.role === 'student'" class="field">
          <label>考试年份</label>
          <select v-model.number="createForm.examYear" class="select">
            <option v-for="y in yearOptions" :key="y" :value="y">{{ y }} 年</option>
          </select>
          <span v-if="createExamDate" class="muted" style="font-size: 12px">系统判定考试时间：{{ createExamDate.date }}{{ createExamDate.official ? '（官方公告）' : '（按往年规律推算）' }}</span>
        </div>
        <div v-if="createForm.role === 'student'" class="field"><label>每日刷题目标</label><input v-model.number="createForm.dailyGoal" type="number" min="1" max="200" class="input" /></div>
      </div>
      <template #footer><button class="btn btn-ghost" @click="createOpen = false">取消</button><button class="btn btn-primary" :disabled="createSaving" @click="submitCreate">{{ createSaving ? '创建中…' : '创建账号' }}</button></template>
    </Modal>

    <!-- 修改角色 -->
    <Modal :model-value="!!roleTarget" title="修改用户角色" width="440px" @update:model-value="roleTarget = null">
      <p class="muted">将 <b>{{ roleTarget?.username }}</b> 的角色调整为：</p>
      <select v-model="roleValue" class="select"><option value="student">学生端 · student</option><option value="teacher">教师端 · teacher</option><option value="admin">管理员端 · admin</option></select>
      <p class="hint">角色变更后该用户会被强制下线，重新登录后进入对应端。</p>
      <template #footer><button class="btn btn-ghost" @click="roleTarget = null">取消</button><button class="btn btn-primary" @click="submitRole">确认修改</button></template>
    </Modal>

    <!-- 重置密码 -->
    <Modal :model-value="!!pwdTarget" title="重置用户密码" width="440px" @update:model-value="pwdTarget = null">
      <p class="muted">为 <b>{{ pwdTarget?.username }}</b> 设置新密码（至少 6 位）：</p>
      <input v-model="pwdValue" class="input" type="password" placeholder="输入新密码" />
      <p class="hint">重置后该用户将被强制下线，需使用新密码登录。</p>
      <template #footer><button class="btn btn-ghost" @click="pwdTarget = null">取消</button><button class="btn btn-primary" @click="submitPwd">确认重置</button></template>
    </Modal>

    <!-- 启停确认 -->
    <Modal :model-value="!!statusTarget" :title="statusTarget?.status === 1 ? '禁用账号？' : '启用账号？'" width="420px" @update:model-value="statusTarget = null">
      <p class="muted">{{ statusTarget?.status === 1 ? '禁用后该账号立即下线且无法登录。' : '启用后该账号可以重新登录系统。' }}</p>
      <template #footer><button class="btn btn-ghost" @click="statusTarget = null">取消</button><button class="btn" :class="statusTarget?.status === 1 ? 'btn-danger' : 'btn-primary'" @click="submitStatus">确认</button></template>
    </Modal>

    <!-- 删除确认 -->
    <Modal :model-value="!!deleteTarget" title="删除账号？" width="440px" @update:model-value="deleteTarget = null">
      <p class="muted">
        确定删除账号 <b>{{ deleteTarget?.username }}</b>（{{ roleLabel(deleteTarget?.role || 'student') }}）吗？
        删除后将同步清除该用户的答题记录、错题本、收藏、模考记录、知识点掌握与学习计划，且不可恢复。
      </p>
      <template #footer>
        <button class="btn btn-ghost" @click="deleteTarget = null">取消</button>
        <button class="btn btn-danger" :disabled="deleting" @click="submitDelete">{{ deleting ? '删除中…' : '确认删除' }}</button>
      </template>
    </Modal>
  </div>
</template>

<style scoped>
.filter-card { padding: 16px 20px; }
.filter-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.search-box { position: relative; flex: 1; min-width: 220px; }
.search-box > svg { position: absolute; left: 11px; top: 50%; transform: translateY(-50%); color: var(--text-3); }
.search-box .input { padding-left: 34px; }
.user-cell { display: flex; align-items: center; gap: 10px; }
.u-avatar { width: 36px; height: 36px; border-radius: 50%; background: linear-gradient(135deg, #2777b5, #2c6fa8); color: #fff; display: flex; align-items: center; justify-content: center; font-weight: 650; flex-shrink: 0; }
.u-avatar.teacher { background: linear-gradient(135deg, #2777b5, #2777b5); }
.u-avatar.admin { background: linear-gradient(135deg, #d9820f, #d9820f); }
.u-name { font-weight: 600; font-size: 13.5px; }
.u-id { font-size: 11.5px; color: var(--text-3); }
.info-cell { display: flex; flex-direction: column; font-size: 13px; }
.row-actions { display: flex; justify-content: flex-end; gap: 6px; flex-wrap: wrap; }
.hint { font-size: 12px; color: var(--text-3); margin-top: 8px; }
</style>
