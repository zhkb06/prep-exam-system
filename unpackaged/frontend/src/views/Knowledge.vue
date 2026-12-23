<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { BookOpen, BookOpenCheck, ChevronRight, Search } from 'lucide-vue-next'
import { metaApi } from '@/api'
import type { SubjectVO } from '@/api/types'
import { useToast } from '@/composables/useToast'

const router = useRouter()
const toast = useToast()

const loading = ref(true)
const subjects = ref<SubjectVO[]>([])
const activeSubjectId = ref('')
const keyword = ref('')

const activeSubject = computed(() => subjects.value.find((s) => s.id === activeSubjectId.value) || null)

const chapters = computed(() => {
  const s = activeSubject.value
  if (!s) return []
  const kw = keyword.value.trim()
  return s.chapters
    .map((c) => ({
      ...c,
      knowledgePoints: c.knowledgePoints.filter((k) => !kw || k.name.includes(kw) || (k.description || '').includes(kw)),
    }))
    .filter((c) => c.knowledgePoints.length > 0)
})

const totalKp = computed(() => chapters.value.reduce((n, c) => n + c.knowledgePoints.length, 0))

async function load() {
  loading.value = true
  try {
    const list = await metaApi.subjects()
    subjects.value = list
    if (list.length && !activeSubjectId.value) activeSubjectId.value = list[0]!.id
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function goPractice(kpId: string, subjectId: string, chapterId: string) {
  router.push({ path: '/practice', query: { mode: 'chapter', subjectId, chapterId, kpId } })
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">知识点</h1>
        <p class="page-subtitle">按科目与章节浏览考点速记，点「练本节」直接做对应题目</p>
      </div>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 正在加载知识点…</div>

    <div v-else-if="!subjects.length" class="card empty">
      <BookOpenCheck :size="28" />
      <div>暂无知识点数据</div>
    </div>

    <div v-else class="kn-layout">
      <aside class="card kn-side">
        <div class="section-label">考试科目</div>
        <button
          v-for="s in subjects"
          :key="s.id"
          type="button"
          class="kn-subject"
          :class="{ active: s.id === activeSubjectId }"
          @click="activeSubjectId = s.id"
        >
          <span class="kn-dot" :style="{ background: s.color || 'var(--brand-500)' }"></span>
          <span class="kn-subject-name">{{ s.name }}</span>
          <span class="kn-subject-count">{{ s.chapters.reduce((n, c) => n + c.knowledgePoints.length, 0) }}</span>
        </button>
      </aside>

      <section class="kn-main">
        <div class="card kn-toolbar">
          <div class="input-icon kn-search">
            <Search :size="15" />
            <input v-model="keyword" class="input" placeholder="搜索知识点名称或要点" />
          </div>
          <span class="muted kn-stat">共 {{ totalKp }} 个知识点</span>
        </div>

        <div v-if="!chapters.length" class="card empty">
          <BookOpen :size="24" />
          <div>没有匹配「{{ keyword }}」的知识点</div>
        </div>

        <div v-for="c in chapters" :key="c.id" class="card kn-chapter">
          <div class="card-head">
            <div class="card-title"><BookOpenCheck :size="16" /> {{ c.name }}</div>
            <span class="badge badge-primary">{{ c.knowledgePoints.length }} 个知识点</span>
          </div>
          <div class="kn-grid">
            <div v-for="k in c.knowledgePoints" :key="k.id" class="kn-item">
              <div class="kn-item-name">{{ k.name }}</div>
              <p class="kn-item-desc">{{ k.description || '暂无考点描述' }}</p>
              <button class="btn btn-sm btn-ghost kn-link" type="button" @click="goPractice(k.id, activeSubjectId, c.id)">
                练本节 <ChevronRight :size="13" />
              </button>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.kn-layout { display: grid; grid-template-columns: 230px minmax(0, 1fr); gap: 16px; align-items: start; }
.kn-side { padding: 14px 10px; display: flex; flex-direction: column; gap: 2px; position: sticky; top: 76px; max-height: calc(100vh - 110px); overflow-y: auto; }
.kn-side .section-label { padding: 2px 8px 8px; }
.kn-subject { display: flex; align-items: center; gap: 8px; width: 100%; height: 36px; padding: 0 8px; border: none; background: transparent; border-radius: var(--radius-md); cursor: pointer; color: var(--text-2); font-size: 13px; text-align: left; }
.kn-subject:hover { background: var(--surface-3); color: var(--text-1); }
.kn-subject.active { background: var(--brand-50); color: var(--brand-700); font-weight: 600; }
.kn-dot { width: 7px; height: 7px; border-radius: 50%; flex-shrink: 0; }
.kn-subject-name { flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.kn-subject-count { font-size: 11.5px; color: var(--text-3); font-variant-numeric: tabular-nums; }

.kn-main { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
.kn-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 14px; flex-wrap: wrap; }
.kn-search { flex: 1; min-width: 200px; max-width: 320px; }
.kn-stat { font-size: 12.5px; }
.kn-chapter { padding: 16px 18px; }
.kn-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(250px, 1fr)); gap: 10px; }
.kn-item { border: 1px solid var(--border); border-radius: var(--radius-md); padding: 12px 13px; background: var(--surface-2); display: flex; flex-direction: column; gap: 6px; }
.kn-item-name { font-size: 13.5px; font-weight: 600; color: var(--text-1); }
.kn-item-desc { font-size: 12.5px; color: var(--text-2); line-height: 1.65; flex: 1; }
.kn-link { align-self: flex-start; padding: 0 !important; height: auto; color: var(--brand-600); font-size: 12.5px; }

@media (max-width: 900px) {
  .kn-layout { grid-template-columns: 1fr; }
  .kn-side { position: static; max-height: none; flex-direction: row; flex-wrap: wrap; }
  .kn-side .section-label { width: 100%; }
  .kn-subject { width: auto; }
  .kn-subject-count { display: none; }
}
</style>
