<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { CalendarDays, FileText, Search, ShieldCheck } from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { adminApi } from '@/api'
import type { OperationLog } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'

const toast = useToast()
const list = ref<OperationLog[]>([])
const loading = ref(true)
const page = ref(1)
const size = 10
const pages = ref(1)
const total = ref(0)
const filters = reactive({ module: '', keyword: '' })
const detail = ref<OperationLog | null>(null)
const detailOpen = ref(false)

const modules = [
  { value: '', label: '全部模块' },
  { value: 'auth', label: '认证登录' },
  { value: 'admin', label: '账号管理' },
  { value: 'question', label: '题库管理' },
  { value: 'notice', label: '公告管理' },
  { value: 'exam', label: '模拟考试' },
]

async function load() {
  loading.value = true
  try {
    const res = await adminApi.operationLogs({
      page: page.value, size,
      module: filters.module || undefined,
      keyword: filters.keyword.trim() || undefined,
    })
    list.value = res.records
    total.value = res.total
    pages.value = Math.max(1, res.pages)
  } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}
onMounted(load)

function search() { page.value = 1; load() }
function goPage(p: number) { if (p >= 1 && p <= pages.value) { page.value = p; load() } }
function openDetail(row: OperationLog) { detail.value = row; detailOpen.value = true }
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">操作日志</h1>
        <p class="page-subtitle">管理员端职责：审计关键操作，包括登录、账号变更、题库维护、公告发布与考试交卷</p>
      </div>
      <span class="badge badge-primary" style="padding: 6px 14px; font-size: 13px">共 {{ total }} 条记录</span>
    </div>

    <div class="card">
      <div class="card-head">
        <div class="card-title"><ShieldCheck :size="18" /> 审计记录</div>
        <div class="flex gap-8 wrap">
          <select v-model="filters.module" class="select" style="width: 150px" @change="search">
            <option v-for="m in modules" :key="m.value" :value="m.value">{{ m.label }}</option>
          </select>
          <div class="search-box"><Search :size="15" /><input v-model="filters.keyword" class="input" placeholder="搜索用户 / 操作 / 目标" @keyup.enter="search" /></div>
          <button class="btn btn-sm btn-primary" @click="search"><Search :size="13" /> 查询</button>
        </div>
      </div>
      <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载日志…</div>
      <template v-else-if="list.length">
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>时间</th><th>操作人</th><th>角色</th><th>模块</th><th>操作</th><th>目标</th><th>详情</th><th>IP</th></tr></thead>
            <tbody>
              <tr v-for="l in list" :key="l.id">
                <td class="muted">{{ formatDateTime(l.createTime) }}</td>
                <td><b>{{ l.username }}</b></td>
                <td><span class="badge" :class="l.role === 'admin' ? 'badge-violet' : l.role === 'teacher' ? 'badge-cyan' : 'badge-primary'">{{ l.role }}</span></td>
                <td>{{ modules.find(m => m.value === l.module)?.label || l.module }}</td>
                <td>{{ l.action }}</td>
                <td class="target-cell">{{ l.target }}</td>
                <td><div class="detail-link" @click="openDetail(l)">{{ l.detail || '—' }}</div></td>
                <td class="muted">{{ l.ip || '—' }}</td>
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
      <div v-else class="empty"><FileText :size="32" /><strong>暂无操作日志</strong><span>关键操作发生后会自动记录在这里</span></div>
    </div>

    <Modal v-model="detailOpen" title="操作详情" width="560px">
      <template v-if="detail">
        <div class="meta-row"><CalendarDays :size="15" /> {{ formatDateTime(detail.createTime) }}</div>
        <p class="detail-text">{{ detail.detail || '无详情' }}</p>
        <div class="meta-row muted">目标：{{ detail.target || '—' }} ｜ IP：{{ detail.ip || '—' }}</div>
      </template>
      <template #footer><button class="btn btn-primary" @click="detailOpen = false">关闭</button></template>
    </Modal>
  </div>
</template>

<style scoped>
.search-box { position: relative; width: 240px; }
.search-box > svg { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--text-3); }
.search-box .input { padding-left: 32px; }
.target-cell, .detail-link { max-width: 240px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.detail-link { color: var(--brand-600); cursor: pointer; }
.meta-row { display: flex; align-items: center; gap: 6px; font-size: 12.5px; margin-bottom: 10px; }
.detail-text { white-space: pre-wrap; line-height: 1.8; background: #f7fafd; border: 1px solid #edf3f9; border-radius: 12px; padding: 14px; font-size: 13.5px; }
</style>
