<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { CheckCheck, Download, NotebookPen, RefreshCw, Star, Trash2 } from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import QuestionPanel from '@/components/QuestionPanel.vue'
import { favoriteApi, metaApi, smartApi, wrongApi } from '@/api'
import type { SubjectVO, WrongQuestionVO } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'
import { exportCsv } from '@/utils/exportCsv'

const router = useRouter()
const toast = useToast()

const meta = ref<SubjectVO[]>([])
const list = ref<WrongQuestionVO[]>([])
const loading = ref(true)
const total = ref(0)
const pages = ref(1)
const page = ref(1)
const size = 5
const filters = reactive<{ subjectId: string; status: number | undefined }>({ subjectId: '', status: undefined })
const pendingCount = ref(0)
const removeTarget = ref<WrongQuestionVO | null>(null)
const exporting = ref(false)

const statusTabs = [
  { label: '全部', value: undefined },
  { label: '今日待复习', value: -1 },
  { label: '待复习', value: 0 },
  { label: '已掌握', value: 1 },
]

const hasFilter = computed(() => !!filters.subjectId || filters.status !== undefined)

async function load() {
  loading.value = true
  try {
    if (filters.status === -1) {
      const due = await wrongApi.due(50)
      list.value = filters.subjectId ? due.filter((w) => w.subjectName === meta.value.find((m) => m.id === filters.subjectId)?.name) : due
      total.value = list.value.length
      pages.value = 1
      return
    }
    const res = await wrongApi.list({
      page: page.value,
      size,
      subjectId: filters.subjectId || undefined,
      status: filters.status,
    })
    list.value = res.records
    total.value = res.total
    pages.value = Math.max(1, res.pages)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function loadPending() {
  try {
    const overview = await smartApi.overview()
    pendingCount.value = overview.wrongPending
  } catch {
    // 忽略
  }
}

onMounted(async () => {
  try {
    meta.value = await metaApi.subjects()
  } catch {
    // 忽略
  }
  await Promise.all([load(), loadPending()])
})

function changeStatus(value: number | undefined) {
  filters.status = value
  page.value = 1
  load()
}
function changeSubject() {
  page.value = 1
  load()
}
function goPage(p: number) {
  if (p < 1 || p > pages.value) return
  page.value = p
  load()
}

async function toggleFavorite(item: WrongQuestionVO) {
  const target = !item.favorite
  try {
    if (target) await favoriteApi.add(item.questionId)
    else await favoriteApi.remove(item.questionId)
    item.favorite = target
    toast.success(target ? '已收藏本题' : '已取消收藏')
  } catch (e) {
    toast.error((e as Error).message)
  }
}

async function markMastered(item: WrongQuestionVO) {
  try {
    await wrongApi.mastered(item.questionId)
    toast.success('已标记为掌握，继续保持！')
    await Promise.all([load(), loadPending()])
  } catch (e) {
    toast.error((e as Error).message)
  }
}

async function confirmRemove() {
  const item = removeTarget.value
  if (!item) return
  removeTarget.value = null
  try {
    await wrongApi.remove(item.questionId)
    toast.success('已移出错题本')
    if (list.value.length === 1 && page.value > 1) page.value -= 1
    await Promise.all([load(), loadPending()])
  } catch (e) {
    toast.error((e as Error).message)
  }
}

function startReview() {
  router.push({ path: '/practice', query: { mode: 'review', autostart: '1', count: '10' } })
}

async function exportWrongBook() {
  exporting.value = true
  try {
    const all: WrongQuestionVO[] = []
    let p = 1
    while (true) {
      const res = await wrongApi.list({
        page: p, size: 100,
        subjectId: filters.subjectId || undefined,
        status: filters.status,
      })
      all.push(...res.records)
      if (p >= res.pages || res.records.length === 0) break
      p += 1
    }
    if (!all.length) { toast.info('当前筛选条件下没有可导出的错题'); return }
    exportCsv(
      '错题本.csv',
      ['题号', '科目', '知识点', '题型', '题干', '选项', '正确答案', '解析', '答错次数', '掌握度', '状态', '最近答错', '下次复习'],
      all.map((w) => [
        w.questionId, w.subjectName, w.kpName, w.questionType, w.stem,
        w.options.map((o) => `${o.key}. ${o.text}`).join('；'), w.answer, w.analysis || '',
        w.wrongCount, `${w.mastery}/3`, w.status === 0 ? '待复习' : '已掌握',
        formatDateTime(w.lastWrongTime), formatDateTime(w.nextReviewTime),
      ]),
    )
    toast.success(`已导出 ${all.length} 道错题到 CSV`)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">错题本</h1>
        <p class="page-subtitle">答错的题目会自动收录，按间隔复习节奏巩固，连续答对 3 次自动标记为已掌握</p>
      </div>
      <div class="flex gap-8">
        <button class="btn btn-outline" :disabled="exporting" @click="exportWrongBook"><Download :size="16" /> {{ exporting ? '导出中…' : '导出错题 CSV' }}</button>
        <button class="btn btn-primary" @click="startReview"><RefreshCw :size="16" /> 开始错题重练</button>
      </div>
    </div>

    <div class="wb-toolbar card">
      <div class="wb-stats">
        <div class="wb-stat">
          <div class="wb-stat-icon amber"><NotebookPen :size="19" /></div>
          <div><span>待复习错题</span><b>{{ pendingCount }} <small>道</small></b></div>
        </div>
        <div class="wb-stat">
          <div class="wb-stat-icon indigo"><Star :size="19" /></div>
          <div><span>当前筛选结果</span><b>{{ total }} <small>道</small></b></div>
        </div>
      </div>
      <div class="wb-filters">
        <select v-model="filters.subjectId" class="select" style="width: 160px" @change="changeSubject">
          <option value="">全部科目</option>
          <option v-for="s in meta" :key="s.id" :value="s.id">{{ s.name }}</option>
        </select>
        <div class="seg-tabs">
          <button v-for="t in statusTabs" :key="String(t.value)" type="button" :class="{ active: filters.status === t.value }" @click="changeStatus(t.value)">
            {{ t.label }}
          </button>
        </div>
      </div>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载错题中…</div>

    <template v-else-if="list.length">
      <div v-for="item in list" :key="item.questionId" class="card wrong-card">
        <div class="wrong-head">
          <div class="wrong-tags">
            <span class="badge" :class="item.status === 0 ? 'badge-red' : 'badge-green'">{{ item.status === 0 ? '待复习' : '已掌握' }}</span>
            <span class="badge badge-amber">答错 {{ item.wrongCount }} 次</span>
            <span class="badge">掌握度 {{ item.mastery }} / 3</span>
          </div>
          <div class="wrong-times">
            <span>最近答错：{{ formatDateTime(item.lastWrongTime) }}</span>
            <span v-if="item.nextReviewTime">下次复习：{{ formatDateTime(item.nextReviewTime) }}</span>
          </div>
        </div>

        <QuestionPanel
          :question="{
            questionType: item.questionType,
            difficulty: item.difficulty,
            stem: item.stem,
            options: item.options,
            subjectName: item.subjectName,
            kpName: item.kpName,
            favorite: item.favorite,
          }"
          :model-value="''"
          submitted
          :correct-answer="item.answer"
          :analysis="item.analysis"
          :correct="null"
          show-favorite
          @toggle-favorite="toggleFavorite(item)"
        />

        <div class="wrong-actions">
          <button class="btn btn-sm btn-outline" @click="toggleFavorite(item)">
            <Star :size="14" :fill="item.favorite ? 'currentColor' : 'none'" /> {{ item.favorite ? '取消收藏' : '收藏本题' }}
          </button>
          <span class="spacer"></span>
          <button v-if="item.status === 0" class="btn btn-sm btn-success" @click="markMastered(item)">
            <CheckCheck :size="14" /> 标记已掌握
          </button>
          <button class="btn btn-sm btn-danger" @click="removeTarget = item"><Trash2 :size="14" /> 移出错题本</button>
        </div>
      </div>

      <div v-if="pages > 1" class="pagination">
        <span>共 {{ total }} 条 · 第 {{ page }} / {{ pages }} 页</span>
        <button class="btn btn-sm btn-outline" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
        <button class="btn btn-sm btn-outline" :disabled="page >= pages" @click="goPage(page + 1)">下一页</button>
      </div>
    </template>

    <div v-else class="card">
      <div class="empty">
        <div class="empty-icon"><NotebookPen :size="30" /></div>
        <strong>{{ hasFilter ? '当前筛选条件下没有错题' : '错题本还是空的' }}</strong>
        <span>{{ hasFilter ? '换一个科目或状态看看' : '去刷题检验一下自己吧，答错的题目会自动收录到这里' }}</span>
        <button class="btn btn-primary" style="margin-top: 6px" @click="router.push({ path: '/practice', query: { mode: 'smart', autostart: '1' } })">去智能刷题</button>
      </div>
    </div>

    <Modal :model-value="!!removeTarget" title="移出错题本？" width="420px" @update:model-value="removeTarget = null">
      <p class="muted">移出后该题不再参与错题复习计划，但历史答题记录仍会保留。确定要移出吗？</p>
      <template #footer>
        <button class="btn btn-ghost" @click="removeTarget = null">取消</button>
        <button class="btn btn-danger" @click="confirmRemove">确认移出</button>
      </template>
    </Modal>
  </div>
</template>

<style scoped>
.wb-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; padding: 16px 20px; }
.wb-stats { display: flex; gap: 26px; flex-wrap: wrap; }
.wb-stat { display: flex; align-items: center; gap: 11px; }
.wb-stat-icon { width: 40px; height: 40px; border-radius: 12px; display: flex; align-items: center; justify-content: center; }
.wb-stat-icon.amber { background: #fef6e7; color: #b45309; }
.wb-stat-icon.indigo { background: #eef5fb; color: #1b5e9e; }
.wb-stat span { display: block; font-size: 12px; color: var(--text-3); }
.wb-stat b { font-size: 19px; font-weight: 750; line-height: 1.3; }
.wb-stat small { font-size: 12px; font-weight: 400; color: var(--text-3); }
.wb-filters { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
.wrong-card { display: flex; flex-direction: column; gap: 14px; }
.wrong-head { display: flex; justify-content: space-between; gap: 10px; flex-wrap: wrap; align-items: center; padding-bottom: 12px; border-bottom: 1px dashed var(--border); }
.wrong-tags { display: flex; gap: 6px; flex-wrap: wrap; }
.wrong-times { display: flex; gap: 14px; font-size: 12px; color: var(--text-3); flex-wrap: wrap; }
.wrong-actions { display: flex; align-items: center; gap: 8px; padding-top: 12px; border-top: 1px dashed var(--border); flex-wrap: wrap; }
.empty-icon { width: 64px; height: 64px; border-radius: 18px; background: #f3f6fa; display: flex; align-items: center; justify-content: center; color: var(--text-3); margin-bottom: 4px; }
@media (max-width: 640px) {
  .wb-filters { width: 100%; }
  .wb-filters .select { flex: 1; }
}
</style>
