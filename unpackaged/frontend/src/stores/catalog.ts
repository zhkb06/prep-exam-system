import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { metaApi } from '@/api'
import type { MajorCategory } from '@/api/types'
import { useAuthStore } from '@/stores/auth'

/**
 * 报考大类目录（10 个考试大类 → 对应科目 / 可报专业）。
 * 注册、个人中心、首页「我的考试科目」、备考资料过滤共用这一份数据。
 */
export const useCatalogStore = defineStore('catalog', () => {
  const categories = ref<MajorCategory[]>([])
  const loaded = ref(false)
  let pending: Promise<void> | null = null

  async function ensure(): Promise<void> {
    if (loaded.value) return
    if (!pending) {
      pending = metaApi
        .categories()
        .then((list) => {
          categories.value = list
          loaded.value = true
        })
        .finally(() => {
          pending = null
        })
    }
    await pending
  }

  /** 根据「具体专业或大类名称」找到所属大类 */
  function categoryOf(targetMajor: string | null | undefined): MajorCategory | null {
    const tm = (targetMajor || '').trim()
    if (!tm) return null
    return categories.value.find((c) => c.category === tm) || categories.value.find((c) => c.majors.includes(tm)) || null
  }

  const auth = useAuthStore()
  /** 当前登录学生的大类（未填写或不在对照表中时为 null） */
  const myCategory = computed<MajorCategory | null>(() => {
    if (auth.user?.role && auth.user.role !== 'student') return null
    return categoryOf(auth.user?.targetMajor) || categories.value.find((c) => c.category === auth.user?.examCategory) || null
  })

  /** 当前学生选的具体专业（未细分专业时为空串） */
  const mySpecificMajor = computed(() => {
    const tm = (auth.user?.targetMajor || '').trim()
    const c = myCategory.value
    if (!c || tm === c.category) return ''
    return c.majors.includes(tm) ? tm : ''
  })

  return { categories, loaded, ensure, categoryOf, myCategory, mySpecificMajor }
})
