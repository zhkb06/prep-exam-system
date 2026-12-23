import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { authApi } from '@/api'
import { TOKEN_KEY, USER_KEY } from '@/api/http'
import type { UserInfo } from '@/api/types'

function readUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(localStorage.getItem(TOKEN_KEY) || '')
  const user = ref<UserInfo | null>(readUser())

  const isLogin = computed(() => !!token.value)
  const isTeacher = computed(() => user.value?.role === 'teacher')
  const isAdmin = computed(() => user.value?.role === 'admin')

  function persist(t: string, u: UserInfo) {
    token.value = t
    user.value = u
    localStorage.setItem(TOKEN_KEY, t)
    localStorage.setItem(USER_KEY, JSON.stringify(u))
  }

  function updateUser(u: UserInfo) {
    user.value = u
    localStorage.setItem(USER_KEY, JSON.stringify(u))
  }

  async function login(username: string, password: string) {
    const res = await authApi.login({ username, password })
    persist(res.token, res.user)
    return res.user
  }

  async function register(payload: {
    username: string
    password: string
    nickname?: string
    examDate?: string | null
    targetMajor?: string
    examYear?: number | null
  }) {
    const res = await authApi.register(payload)
    persist(res.token, res.user)
    return res.user
  }

  async function fetchMe() {
    const u = await authApi.me()
    updateUser(u)
    return u
  }

  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // 忽略登出接口异常
    }
    token.value = ''
    user.value = null
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  }

  return { token, user, isLogin, isTeacher, isAdmin, login, register, fetchMe, logout, updateUser }
})
