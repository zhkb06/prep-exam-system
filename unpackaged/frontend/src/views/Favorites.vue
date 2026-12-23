<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Star, Trash2 } from 'lucide-vue-next'
import QuestionPanel from '@/components/QuestionPanel.vue'
import { favoriteApi } from '@/api'
import type { FavoriteVO } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'

const router = useRouter()
const toast = useToast()

const list = ref<FavoriteVO[]>([])
const loading = ref(true)
const total = ref(0)
const pages = ref(1)
const page = ref(1)
const size = 5

async function load() {
  loading.value = true
  try {
    const res = await favoriteApi.list({ page: page.value, size })
    list.value = res.records
    total.value = res.total
    pages.value = Math.max(1, res.pages)
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

onMounted(load)

function goPage(p: number) {
  if (p < 1 || p > pages.value) return
  page.value = p
  load()
}

async function removeFavorite(item: FavoriteVO) {
  try {
    await favoriteApi.remove(item.questionId)
    toast.success('已取消收藏')
    if (list.value.length === 1 && page.value > 1) page.value -= 1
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
        <h1 class="page-title">我的收藏</h1>
        <p class="page-subtitle">收藏的典型题目、易错知识点和重点题型，复习时可快速回顾</p>
      </div>
      <span class="badge badge-primary" style="padding: 6px 14px; font-size: 13px">共收藏 {{ total }} 题</span>
    </div>

    <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载收藏中…</div>

    <template v-else-if="list.length">
      <div v-for="item in list" :key="item.questionId" class="card fav-card">
        <div class="fav-head">
          <div class="fav-tags">
            <span class="badge badge-violet"><Star :size="12" fill="currentColor" /> 已收藏</span>
            <span v-if="item.source" class="badge">{{ item.source }}</span>
          </div>
          <div class="fav-time">收藏于 {{ formatDateTime(item.createTime) }}</div>
        </div>
        <QuestionPanel
          :question="{
            questionType: item.questionType,
            difficulty: item.difficulty,
            stem: item.stem,
            options: item.options,
            subjectName: item.subjectName,
            kpName: item.kpName,
          }"
          :model-value="''"
          submitted
          :correct-answer="item.answer"
          :analysis="item.analysis"
          :correct="null"
        />
        <div class="fav-actions">
          <span class="muted">提示：收藏题解析已直接展示，可结合错题本与智能练习巩固同类题。</span>
          <button class="btn btn-sm btn-danger" @click="removeFavorite(item)"><Trash2 :size="14" /> 取消收藏</button>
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
        <div class="empty-icon"><Star :size="30" /></div>
        <strong>还没有收藏题目</strong>
        <span>刷题时点击右上角「收藏」，就能把重点题目保存到这里反复查看</span>
        <button class="btn btn-primary" style="margin-top: 6px" @click="router.push({ path: '/practice', query: { mode: 'random' } })">去刷题</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.fav-card { display: flex; flex-direction: column; gap: 14px; }
.fav-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; padding-bottom: 12px; border-bottom: 1px dashed var(--border); }
.fav-tags { display: flex; gap: 6px; flex-wrap: wrap; }
.fav-time { font-size: 12px; color: var(--text-3); }
.fav-actions { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; padding-top: 12px; border-top: 1px dashed var(--border); font-size: 12.5px; }
.empty-icon { width: 64px; height: 64px; border-radius: 18px; background: #f3f6fa; display: flex; align-items: center; justify-content: center; color: var(--text-3); margin-bottom: 4px; }
</style>
