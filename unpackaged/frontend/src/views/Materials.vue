<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  BookOpenCheck,
  CalendarDays,
  Download,
  ExternalLink,
  FileText,
  Info,
  ShieldCheck,
} from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { useCatalogStore } from '@/stores/catalog'
import type { MajorCategory } from '@/api/types'

interface MaterialDoc {
  id: string
  tag: string
  title: string
  issuer: string
  date: string
  source: string
  summary: string
  html: string
}
interface SyllabusItem {
  no: number
  name: string
  type: string
  file: string
  source: string
}
interface TimelineItem {
  time: string
  event: string
  status: string
}
interface MaterialsIndex {
  updatedAt: string
  title: string
  intro: string
  docs: MaterialDoc[]
  syllabus: { year: number; note: string; items: SyllabusItem[] }
  timeline: TimelineItem[]
  notes: string[]
}

const BASE = import.meta.env.BASE_URL || '/'
const catalog = useCatalogStore()

const loading = ref(true)
const error = ref('')
const data = ref<MaterialsIndex | null>(null)
const docOpen = ref(false)
const activeDoc = ref<MaterialDoc | null>(null)
const typeFilter = ref('全部')

const types = ['全部', '公共课', '专业课', '术科']

const docs = computed(() => data.value?.docs || [])
const syllabus = computed(() => data.value?.syllabus.items || [])
const myCategory = computed<MajorCategory | null>(() => catalog.myCategory)

/** 判断某份考试说明是否属于考生的大类：公共文化课（政治 / 英语）人人参考，其余按大类科目匹配 */
function matchesCategory(item: SyllabusItem, cat: MajorCategory): boolean {
  if (item.name === '政治' || item.name === '英语') return true
  const names = cat.subjects.map((s) => s.name)
  // 名称完全相同；或「外语专业综合（英语）」这类带方向后缀的科目对应通用 PDF「外语专业综合」
  // 注意：高等数学（一）/（二）必须严格区分，不能按去掉括号后的「高等数学」前缀匹配
  if (names.some((n) => n === item.name || n.startsWith(item.name) || n.replace(/（.*?）/g, '') === item.name)) {
    return true
  }
  // 艺术类各专业统考（美术 / 声乐 / 器乐 / 舞蹈 / 表演 / 书法等）与教育学类体育专业综合
  if (cat.category === '艺术类' && item.type === '术科') return true
  if (cat.category === '教育学类' && item.name === '体育专业综合') return true
  return false
}

const scopedSyllabus = computed(() => {
  const cat = myCategory.value
  if (!cat) return syllabus.value
  return syllabus.value.filter((item) => matchesCategory(item, cat))
})

const filteredSyllabus = computed(() =>
  typeFilter.value === '全部' ? scopedSyllabus.value : scopedSyllabus.value.filter((s) => s.type === typeFilter.value),
)
const timeline = computed(() => data.value?.timeline || [])

function pdfUrl(item: SyllabusItem): string {
  return `${BASE}materials/${item.file}`
}

function openDoc(doc: MaterialDoc) {
  activeDoc.value = doc
  docOpen.value = true
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const res = await fetch(`${BASE}materials/index.json`, { cache: 'no-cache' })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    data.value = (await res.json()) as MaterialsIndex
  } catch (e) {
    error.value = (e as Error).message
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void catalog.ensure().catch(() => {})
  void load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">备考资料</h1>
        <p class="page-subtitle">2027 年及以后 · 河北专升本官方政策与考试说明（采集于 2026-12-23，来源：河北省教育厅 / 河北省教育考试院）</p>
      </div>
      <div v-if="data" class="mt-head-tags">
        <span class="badge badge-primary"><ShieldCheck :size="12" /> 官方公开来源</span>
        <span class="badge badge-outline">{{ docs.length }} 份政策文件</span>
        <span class="badge badge-outline">{{ scopedSyllabus.length }} 份考试说明 PDF</span>
      </div>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 正在加载资料…</div>

    <div v-else-if="error" class="card empty">
      <strong>资料加载失败</strong>
      <span>请确认服务器上的 /materials/index.json 已随前端发布（{{ error }}）</span>
      <button class="btn btn-primary btn-sm" type="button" @click="load">重新加载</button>
    </div>

    <template v-else-if="data">
      <div class="mt-alert">
        <Info :size="16" />
        <div>
          <b>2027 年资料更新状态：</b>2027 招生工作通知已发布；2027 考试说明、报考公告、招生计划与专业对照表尚未发布（预计 2026-12 下旬 — 2027-03）。
          当前暂以 <b>2026 版考试说明</b> 为复习基准，新版发布后本页会同步更新，请以官方当年公告为准。
        </div>
      </div>

      <!-- 政策文件 -->
      <section class="mt-section">
        <div class="mt-sec-head">
          <div class="card-title"><FileText :size="17" /> 政策文件与公告</div>
          <span class="card-sub">点击「查看全文」在系统内阅读</span>
        </div>
        <div class="mt-doc-grid">
          <article v-for="d in docs" :key="d.id" class="card mt-doc">
            <div class="mt-doc-top">
              <span class="badge badge-primary">{{ d.tag }}</span>
              <span class="muted">{{ d.date }}</span>
            </div>
            <h3 class="mt-doc-title">{{ d.title }}</h3>
            <p class="mt-doc-summary">{{ d.summary }}</p>
            <div class="mt-doc-foot">
              <span class="muted mt-issuer">{{ d.issuer }}</span>
              <div class="flex gap-8">
                <a class="btn btn-sm btn-ghost" :href="d.source" target="_blank" rel="noopener" title="官方原文">
                  <ExternalLink :size="13" /> 原文
                </a>
                <button class="btn btn-sm btn-outline" type="button" @click="openDoc(d)">查看全文</button>
              </div>
            </div>
          </article>
        </div>
      </section>

      <!-- 考试说明 PDF -->
      <section class="card mt-syllabus">
        <div class="card-head">
          <div class="card-title"><BookOpenCheck :size="17" /> {{ data.syllabus.year }} 年考试说明（{{ scopedSyllabus.length }} 科 · 官方 PDF 离线缓存）</div>
          <div class="seg-tabs">
            <button v-for="t in types" :key="t" type="button" :class="{ active: typeFilter === t }" @click="typeFilter = t">{{ t }}</button>
          </div>
        </div>
        <p class="mt-syllabus-note">
          {{ data.syllabus.note }}
          <template v-if="myCategory">
            <br />已按你的报考大类「{{ myCategory.category }}」筛选：公共文化课 + 本大类专业考核科目，共 {{ scopedSyllabus.length }} 科。
          </template>
        </p>
        <div v-if="!filteredSyllabus.length" class="muted" style="font-size: 12.5px">
          当前大类暂无「{{ typeFilter }}」类考试说明，可切换其他分类查看。
        </div>
        <div v-else class="mt-syl-grid">
          <a
            v-for="s in filteredSyllabus"
            :key="s.no"
            class="mt-syl-item"
            :href="pdfUrl(s)"
            target="_blank"
            rel="noopener"
            :title="`查看《${s.name}》考试说明 PDF`"
          >
            <span class="mt-syl-no">{{ String(s.no).padStart(2, '0') }}</span>
            <span class="mt-syl-name">{{ s.name }}</span>
            <span class="badge" :class="s.type === '公共课' ? 'badge-primary' : s.type === '术科' ? 'badge-amber' : 'badge-outline'">{{ s.type }}</span>
            <Download :size="13" class="mt-syl-dl" />
          </a>
        </div>
      </section>

      <!-- 2027 时间线 -->
      <section class="card">
        <div class="card-head">
          <div class="card-title"><CalendarDays :size="17" /> 2027 备考时间节点</div>
          <span class="card-sub">按官方通知与往年规律整理，具体以当年公告为准</span>
        </div>
        <ul class="mt-timeline">
          <li v-for="(t, i) in timeline" :key="i" class="mt-tl-item">
            <span class="mt-tl-dot" :class="{ done: t.status === '已发布', pending: t.status !== '已发布' }"></span>
            <span class="mt-tl-time">{{ t.time }}</span>
            <span class="mt-tl-event">{{ t.event }}</span>
            <span class="badge" :class="t.status === '已发布' ? 'badge-green' : 'badge-outline'">{{ t.status }}</span>
          </li>
        </ul>
      </section>

      <div class="mt-notes">
        <p v-for="(n, i) in data.notes" :key="i">{{ n }}</p>
      </div>
    </template>

    <Modal v-model="docOpen" :title="activeDoc?.title || '资料详情'" width="860px">
      <template v-if="activeDoc">
        <div class="mt-doc-meta">
          <span class="badge badge-primary">{{ activeDoc.tag }}</span>
          <span class="muted">{{ activeDoc.issuer }} · {{ activeDoc.date }}</span>
          <a class="mt-src-link" :href="activeDoc.source" target="_blank" rel="noopener"><ExternalLink :size="13" /> 官方原文</a>
        </div>
        <div class="md-body" v-html="activeDoc.html"></div>
      </template>
      <template #footer>
        <button class="btn btn-primary" type="button" @click="docOpen = false">我知道了</button>
      </template>
    </Modal>
  </div>
</template>

<style scoped>
.mt-head-tags { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; }
.mt-alert {
  display: flex; gap: 10px; align-items: flex-start;
  background: var(--brand-50); border: 1px solid var(--brand-100);
  color: var(--brand-800); border-radius: var(--radius-lg);
  padding: 12px 14px; font-size: 13px; line-height: 1.7;
}
.mt-alert svg { color: var(--brand-600); flex-shrink: 0; margin-top: 2px; }

.mt-section { display: flex; flex-direction: column; gap: 10px; }
.mt-sec-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
.mt-doc-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(300px, 1fr)); gap: 14px; }
.mt-doc { display: flex; flex-direction: column; gap: 8px; }
.mt-doc-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; font-size: 12px; }
.mt-doc-title { font-size: 14.5px; font-weight: 650; line-height: 1.5; color: var(--text-1); }
.mt-doc-summary { font-size: 12.5px; color: var(--text-2); line-height: 1.7; flex: 1; }
.mt-doc-foot { display: flex; align-items: center; justify-content: space-between; gap: 8px; border-top: 1px solid var(--border); padding-top: 10px; }
.mt-issuer { font-size: 12px; }

.mt-syllabus { display: flex; flex-direction: column; }
.mt-syllabus-note { font-size: 12.5px; color: var(--text-3); margin: -4px 0 12px; line-height: 1.7; }
.mt-syl-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(230px, 1fr)); gap: 8px; }
.mt-syl-item {
  display: flex; align-items: center; gap: 8px;
  height: 46px; padding: 0 12px;
  border: 1px solid var(--border); border-radius: var(--radius-md);
  background: var(--surface); transition: all 0.15s; color: var(--text-1);
}
.mt-syl-item:hover { border-color: var(--brand-300); background: var(--brand-50); }
.mt-syl-no { font-size: 11.5px; color: var(--text-3); font-variant-numeric: tabular-nums; width: 18px; }
.mt-syl-name { flex: 1; font-size: 13.5px; font-weight: 550; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mt-syl-dl { color: var(--text-3); flex-shrink: 0; }
.mt-syl-item:hover .mt-syl-dl { color: var(--brand-600); }

.mt-timeline { display: flex; flex-direction: column; }
.mt-tl-item { display: flex; align-items: center; gap: 10px; padding: 9px 0; border-bottom: 1px solid var(--ink-100); font-size: 13px; }
.mt-tl-item:last-child { border-bottom: none; }
.mt-tl-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
.mt-tl-dot.done { background: var(--success-500); }
.mt-tl-dot.pending { background: var(--ink-300); }
.mt-tl-time { width: 150px; flex-shrink: 0; color: var(--text-2); font-weight: 550; font-size: 12.5px; }
.mt-tl-event { flex: 1; color: var(--text-1); line-height: 1.6; }

.mt-notes { font-size: 12px; color: var(--text-3); line-height: 1.8; padding: 0 2px; }

.mt-doc-meta { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 12.5px; margin-bottom: 12px; }
.mt-src-link { display: inline-flex; align-items: center; gap: 3px; color: var(--brand-600); margin-left: auto; }
.mt-src-link:hover { text-decoration: underline; }

/* 渲染后的资料正文 */
.md-body { font-size: 14px; color: var(--text-1); line-height: 1.85; }
.md-body :deep(h2) { font-size: 18px; font-weight: 700; margin: 6px 0 10px; color: var(--text-1); }
.md-body :deep(h3) { font-size: 15.5px; font-weight: 650; margin: 18px 0 8px; padding-left: 9px; border-left: 3px solid var(--brand-500); }
.md-body :deep(h4) { font-size: 14.5px; font-weight: 600; margin: 12px 0 6px; }
.md-body :deep(p) { margin: 6px 0; }
.md-body :deep(strong) { color: var(--brand-800); }
.md-body :deep(ul), .md-body :deep(ol) { margin: 6px 0 10px; padding-left: 20px; }
.md-body :deep(li) { margin: 3px 0; list-style: disc; }
.md-body :deep(ol li) { list-style: decimal; }
.md-body :deep(code) { background: var(--surface-3); padding: 1px 5px; border-radius: 4px; font-size: 12.5px; }
.md-body :deep(.table-wrap) { margin: 10px 0 14px; border-radius: var(--radius-md); }
.md-body :deep(table) { width: 100%; border-collapse: collapse; font-size: 12.5px; }
.md-body :deep(th) { background: var(--surface-2); text-align: left; padding: 8px 10px; border-bottom: 1px solid var(--border); font-weight: 600; color: var(--text-2); }
.md-body :deep(td) { padding: 8px 10px; border-bottom: 1px solid var(--ink-100); vertical-align: top; line-height: 1.6; }
.md-body :deep(hr) { border: none; border-top: 1px solid var(--border); margin: 14px 0; }

@media (max-width: 720px) {
  .mt-tl-time { width: 104px; }
  .mt-syl-grid { grid-template-columns: 1fr 1fr; }
  .mt-syl-name { font-size: 12.5px; }
}
</style>
