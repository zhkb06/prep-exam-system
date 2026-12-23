<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Bell, BellRing, CalendarDays, Check, MailOpen, Megaphone, Sparkles } from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { noticeApi } from '@/api'
import type { Notice } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'

const toast = useToast()
const list = ref<Notice[]>([])
const loading = ref(true)
const page = ref(1)
const size = 10
const pages = ref(1)
const total = ref(0)
const type = ref('')
const detailOpen = ref(false)
const detail = ref<Notice | null>(null)
const unread = ref(0)

const tabs = [
  { label: '全部', value: '' },
  { label: '系统', value: 'system' },
  { label: '教学', value: 'course' },
  { label: '考试', value: 'exam' },
]

const typeMeta: Record<string, { label: string; cls: string; icon: typeof Bell }> = {
  system: { label: '系统公告', cls: 'badge-violet', icon: Sparkles },
  course: { label: '教学通知', cls: 'badge-primary', icon: Megaphone },
  exam: { label: '考试安排', cls: 'badge-amber', icon: BellRing },
  notice: { label: '通知', cls: 'badge', icon: Bell },
}

const iconFor = (t: string) => typeMeta[t]?.icon || Bell
const labelFor = (t: string) => typeMeta[t]?.label || '通知'
const classFor = (t: string) => typeMeta[t]?.cls || 'badge'

async function load() {
  loading.value = true
  try {
    const [res, count] = await Promise.all([
      noticeApi.list({ page: page.value, size, type: type.value || undefined }),
      noticeApi.unreadCount(),
    ])
    list.value = res.records
    total.value = res.total
    pages.value = Math.max(1, res.pages)
    unread.value = count
  } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}

onMounted(load)

function changeType(value: string) { type.value = value; page.value = 1; load() }
function goPage(p: number) { if (p >= 1 && p <= pages.value) { page.value = p; load() } }

async function openDetail(n: Notice) {
  detail.value = n
  detailOpen.value = true
  if (!n.read) {
    try {
      await noticeApi.markRead(n.id)
      n.read = true
      unread.value = Math.max(0, unread.value - 1)
    } catch (e) { toast.error((e as Error).message) }
  }
}

async function readAll() {
  try { await noticeApi.readAll(); toast.success('已将全部公告标记为已读'); await load() }
  catch (e) { toast.error((e as Error).message) }
}

const unreadCount = computed(() => list.value.filter(n => !n.read).length)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">通知公告</h1>
        <p class="page-subtitle">接收系统、教学与考试相关通知，未读公告会用圆点标记</p>
      </div>
      <div class="flex gap-8">
        <span class="badge badge-red" v-if="unread > 0"><BellRing :size="13" /> {{ unread }} 条未读</span>
        <button class="btn btn-outline" :disabled="unread === 0" @click="readAll"><MailOpen :size="15" /> 全部标为已读</button>
      </div>
    </div>

    <div class="seg-tabs tabs">
      <button v-for="t in tabs" :key="t.value" type="button" :class="{ active: type === t.value }" @click="changeType(t.value)">{{ t.label }}</button>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载公告…</div>
    <template v-else-if="list.length">
      <div
        v-for="n in list"
        :key="n.id"
        class="card notice-card"
        :class="{ unread: !n.read, pinned: n.topFlag === 1 }"
        @click="openDetail(n)"
      >
        <div class="notice-icon" :class="classFor(n.type)"><component :is="iconFor(n.type)" :size="20" /></div>
        <div class="notice-main">
          <div class="notice-top">
            <h3>{{ n.title }} <span class="badge" :class="classFor(n.type)">{{ labelFor(n.type) }}</span><span v-if="n.topFlag === 1" class="badge badge-red">置顶</span></h3>
            <span v-if="!n.read" class="unread-dot" title="未读"></span>
          </div>
          <p class="notice-excerpt">{{ n.content }}</p>
          <div class="notice-meta"><span><Bell :size="12" /> {{ n.creatorName }}</span><span><CalendarDays :size="12" /> {{ formatDateTime(n.createTime) }}</span></div>
        </div>
        <div class="notice-arrow"><Check v-if="n.read" :size="14" class="muted" /><span v-else>查看详情</span></div>
      </div>
      <div v-if="pages > 1" class="pagination">
        <span>共 {{ total }} 条 · 第 {{ page }} / {{ pages }} 页 · 本页未读 {{ unreadCount }} 条</span>
        <button class="btn btn-sm btn-outline" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
        <button class="btn btn-sm btn-outline" :disabled="page >= pages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>
    <div v-else class="card empty"><Bell :size="34" /><strong>暂无公告</strong><span>系统、教师或管理员发布公告后，会显示在这里</span></div>

    <Modal v-model="detailOpen" title="公告详情" width="660px">
      <template v-if="detail">
        <h2 class="detail-title">{{ detail.title }}</h2>
        <div class="detail-meta">
          <span class="badge" :class="classFor(detail.type)">{{ labelFor(detail.type) }}</span>
          <span v-if="detail.topFlag === 1" class="badge badge-red">置顶</span>
          <span class="muted">{{ detail.creatorName }} · {{ formatDateTime(detail.createTime) }}</span>
        </div>
        <div class="detail-content">{{ detail.content }}</div>
      </template>
      <template #footer><button class="btn btn-primary" @click="detailOpen = false">我知道了</button></template>
    </Modal>
  </div>
</template>

<style scoped>
.tabs { width: fit-content; }
.notice-card { display: flex; align-items: flex-start; gap: 14px; cursor: pointer; transition: all .18s; margin-bottom: 12px; padding: 18px 20px; }
.notice-card:hover { transform: translateY(-2px); box-shadow: var(--shadow-md); }
.notice-card.unread { border-left: 4px solid var(--brand-500); }
.notice-card.pinned { background: linear-gradient(120deg, #fffdf5, #fff); }
.notice-icon { width: 42px; height: 42px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; color: var(--brand-700); }
.notice-main { flex: 1; min-width: 0; }
.notice-top { display: flex; align-items: center; gap: 8px; }
.notice-top h3 { font-size: 15.5px; font-weight: 650; line-height: 1.5; }
.unread-dot { width: 8px; height: 8px; border-radius: 50%; background: #d14335; flex-shrink: 0; }
.notice-excerpt { font-size: 13px; color: var(--text-2); margin-top: 6px; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; line-height: 1.6; }
.notice-meta { display: flex; gap: 16px; margin-top: 8px; font-size: 12px; color: var(--text-3); }
.notice-meta span { display: inline-flex; align-items: center; gap: 4px; }
.notice-arrow { font-size: 12px; color: var(--brand-600); white-space: nowrap; align-self: center; }
.detail-title { font-size: 21px; font-weight: 700; }
.detail-meta { display: flex; align-items: center; gap: 8px; margin: 12px 0 16px; font-size: 12.5px; }
.detail-content { white-space: pre-wrap; font-size: 14px; line-height: 1.9; color: var(--text-1); background: #f7fafd; border: 1px solid #edf3f9; border-radius: 12px; padding: 16px; }
@media (max-width: 640px) { .notice-arrow { display: none; } }
</style>
