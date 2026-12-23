<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Bell, CalendarDays, Check, CircleAlert, Megaphone, Plus, SquarePen, Trash2 } from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { noticeApi } from '@/api'
import type { Notice, NoticePublishPayload } from '@/api/types'
import { useAuthStore } from '@/stores/auth'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'

const auth = useAuthStore()
const toast = useToast()
const role = computed<'teacher' | 'admin'>(() => auth.user?.role === 'admin' ? 'admin' : 'teacher')

const list = ref<Notice[]>([])
const loading = ref(true)
const page = ref(1)
const size = 8
const pages = ref(1)
const total = ref(0)
const filterType = ref('')

const types = [
  { value: 'system', label: '系统公告' },
  { value: 'course', label: '教学通知' },
  { value: 'exam', label: '考试安排' },
  { value: 'notice', label: '普通通知' },
]
const roles = [
  { value: 'all', label: '所有人' },
  { value: 'student', label: '仅学生' },
  { value: 'teacher', label: '仅教师' },
  { value: 'admin', label: '仅管理员' },
]

const form = reactive({
  title: '', content: '', type: 'course', targetRole: 'all', topFlag: 0, status: 1,
})
const editId = ref<string | null>(null)
const formOpen = ref(false)
const saving = ref(false)
const detail = ref<Notice | null>(null)
const detailOpen = ref(false)
const offlineTarget = ref<Notice | null>(null)

async function load() {
  loading.value = true
  try {
    const res = await noticeApi.manageList({ page: page.value, size, type: filterType.value || undefined }, role.value)
    list.value = res.records
    total.value = res.total
    pages.value = Math.max(1, res.pages)
  } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}
onMounted(load)

function openCreate() {
  editId.value = null
  form.title = ''; form.content = ''; form.type = 'course'; form.targetRole = 'all'; form.topFlag = 0; form.status = 1
  formOpen.value = true
}
function openEdit(n: Notice) {
  editId.value = n.id
  form.title = n.title; form.content = n.content; form.type = n.type; form.targetRole = n.targetRole
  form.topFlag = n.topFlag; form.status = 1
  formOpen.value = true
}
function payload(): NoticePublishPayload {
  return { title: form.title.trim(), content: form.content.trim(), type: form.type, targetRole: form.targetRole, topFlag: form.topFlag, status: form.status }
}
async function submit() {
  const p = payload()
  if (!p.title || !p.content) { toast.info('请填写标题和内容'); return }
  saving.value = true
  try {
    if (editId.value) { await noticeApi.update(editId.value, p, role.value); toast.success('公告已更新') }
    else { await noticeApi.publish(p, role.value); toast.success('公告已发布') }
    formOpen.value = false
    await load()
  } catch (e) { toast.error((e as Error).message) } finally { saving.value = false }
}
async function confirmOffline() {
  const n = offlineTarget.value; if (!n) return
  offlineTarget.value = null
  try { await noticeApi.offline(n.id, role.value); toast.success('公告已下线'); await load() }
  catch (e) { toast.error((e as Error).message) }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">公告管理</h1>
        <p class="page-subtitle">{{ role === 'admin' ? '管理员端' : '教师端' }}职责：发布系统/教学/考试通知，按角色定向推送（教师可管理教学公告与自己发布的公告；系统/管理员公告仅查看）</p>
      </div>
      <button class="btn btn-primary" @click="openCreate"><Plus :size="16" /> 发布公告</button>
    </div>

    <div class="card">
      <div class="card-head">
        <div class="card-title"><Megaphone :size="18" /> 公告列表</div>
        <div class="flex gap-8">
          <select v-model="filterType" class="select" style="width: 150px" @change="page = 1; load()">
            <option value="">全部类型</option>
            <option v-for="t in types" :key="t.value" :value="t.value">{{ t.label }}</option>
          </select>
          <span class="muted" style="font-size: 12.5px">共 {{ total }} 条</span>
        </div>
      </div>
      <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载公告…</div>
      <template v-else-if="list.length">
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>标题</th><th>类型</th><th>接收角色</th><th>发布人</th><th>已读</th><th>发布时间</th><th style="text-align: right">操作</th></tr></thead>
            <tbody>
              <tr v-for="n in list" :key="n.id">
                <td>
                  <div class="title-cell" @click="detail = n; detailOpen = true">
                    <span v-if="n.topFlag === 1" class="badge badge-red">置顶</span> {{ n.title }}
                  </div>
                  <div class="muted excerpt">{{ n.content }}</div>
                </td>
                <td><span class="badge badge-primary">{{ types.find(t => t.value === n.type)?.label || '通知' }}</span></td>
                <td>{{ roles.find(r => r.value === n.targetRole)?.label || n.targetRole }}</td>
                <td>{{ n.creatorName }}</td>
                <td>{{ n.readCount }} 人</td>
                <td class="muted">{{ formatDateTime(n.createTime) }}</td>
                <td>
                  <div v-if="n.canEdit" class="row-actions">
                    <button class="btn btn-sm btn-outline" @click="openEdit(n)"><SquarePen :size="13" /> 编辑</button>
                    <button class="btn btn-sm btn-danger" @click="offlineTarget = n"><Trash2 :size="13" /> 下线</button>
                  </div>
                  <span v-else class="muted" style="font-size: 12px">仅查看</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="pages > 1" class="pagination">
          <span>第 {{ page }} / {{ pages }} 页</span>
          <button class="btn btn-sm btn-outline" :disabled="page <= 1" @click="page--; load()">上一页</button>
          <button class="btn btn-sm btn-outline" :disabled="page >= pages" @click="page++; load()">下一页</button>
        </div>
      </template>
      <div v-else class="empty"><Bell :size="32" /><strong>暂无公告</strong><span>点击右上角发布第一条公告</span></div>
    </div>

    <Modal v-model="formOpen" :title="editId ? '编辑公告' : '发布公告'" width="680px">
      <div class="form-grid">
        <div class="field span-2"><label>标题</label><input v-model="form.title" class="input" maxlength="200" placeholder="请输入公告标题" /></div>
        <div class="field"><label>公告类型</label><select v-model="form.type" class="select"><option v-for="t in types" :key="t.value" :value="t.value">{{ t.label }}</option></select></div>
        <div class="field"><label>接收角色</label><select v-model="form.targetRole" class="select"><option v-for="r in roles" :key="r.value" :value="r.value">{{ r.label }}</option></select></div>
        <div class="field span-2"><label>内容</label><textarea v-model="form.content" class="textarea" rows="7" maxlength="4000" placeholder="请输入公告正文"></textarea></div>
        <div class="field"><label>置顶</label><select v-model.number="form.topFlag" class="select"><option :value="0">否</option><option :value="1">是</option></select></div>
        <div class="field"><label>发布状态</label><select v-model.number="form.status" class="select"><option :value="1">发布</option><option :value="0">草稿</option></select></div>
      </div>
      <template #footer><button class="btn btn-ghost" @click="formOpen = false">取消</button><button class="btn btn-primary" :disabled="saving" @click="submit">{{ saving ? '保存中…' : editId ? '保存修改' : '立即发布' }}</button></template>
    </Modal>

    <Modal v-model="detailOpen" title="公告预览" width="660px">
      <template v-if="detail">
        <h2 class="detail-title">{{ detail.title }}</h2>
        <div class="detail-meta"><span class="badge badge-primary">{{ types.find(t => t.value === detail!.type)?.label }}</span><span class="muted">{{ detail.creatorName }} · {{ formatDateTime(detail.createTime) }} · 已读 {{ detail.readCount }} 人</span></div>
        <div class="detail-content">{{ detail.content }}</div>
      </template>
      <template #footer><button class="btn btn-primary" @click="detailOpen = false">关闭</button></template>
    </Modal>

    <Modal :model-value="!!offlineTarget" title="下线公告？" width="420px" @update:model-value="offlineTarget = null">
      <p class="muted">下线后对应角色将不再看到该公告，历史记录保留。确定下线吗？</p>
      <template #footer><button class="btn btn-ghost" @click="offlineTarget = null">取消</button><button class="btn btn-danger" @click="confirmOffline">确认下线</button></template>
    </Modal>
  </div>
</template>

<style scoped>
.form-grid .span-2 { grid-column: span 2; }
.row-actions { display: flex; gap: 6px; justify-content: flex-end; }
.title-cell { font-weight: 600; cursor: pointer; color: var(--brand-700); }
.excerpt { font-size: 12px; margin-top: 4px; max-width: 420px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.detail-title { font-size: 20px; font-weight: 700; }
.detail-meta { display: flex; align-items: center; gap: 8px; margin: 12px 0 16px; font-size: 12.5px; }
.detail-content { white-space: pre-wrap; line-height: 1.9; background: #f7fafd; border: 1px solid #edf3f9; border-radius: 12px; padding: 16px; }
@media (max-width: 720px) { .form-grid .span-2 { grid-column: span 1; } }
</style>
