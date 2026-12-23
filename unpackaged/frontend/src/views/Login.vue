<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowRight,
  CalendarDays,
  CheckCircle2,
  GraduationCap,
  Lock,
  UserRound,
} from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { useCatalogStore } from '@/stores/catalog'
import { useToast } from '@/composables/useToast'
import { roleHome } from '@/utils/role'
import { defaultExamYears, examDateOfYear } from '@/utils/examCalendar'

const router = useRouter()
const auth = useAuthStore()
const catalog = useCatalogStore()
const toast = useToast()

const tab = ref<'login' | 'register'>('login')
const loading = ref(false)

const loginForm = reactive({ username: '', password: '' })
const yearOptions = defaultExamYears()
const registerForm = reactive({
  username: '',
  password: '',
  confirm: '',
  nickname: '',
  targetMajor: '',
  examYear: yearOptions[0] as number,
})

const selectedCategory = computed(() => catalog.categories.find((c) => c.category === registerForm.targetMajor) || null)
const examDateInfo = computed(() => (registerForm.examYear ? examDateOfYear(registerForm.examYear) : null))
const catalogFailed = ref(false)

onMounted(async () => {
  try {
    await catalog.ensure()
  } catch {
    catalogFailed.value = true
  }
})

const facts = [
  { num: '23', label: '考试科目' },
  { num: '1,327', label: '精选题库' },
  { num: '69', label: '全真模拟卷' },
  { num: '42', label: '专业方向' },
]

const points = [
  '按 2026 河北专升本考纲组织的章节练习与模拟套卷',
  '错题按遗忘曲线自动排程，每天告诉你该复习什么',
  '教师布置作业、批阅统计，班级学情一屏掌握',
]

async function handleLogin() {
  if (!loginForm.username.trim() || !loginForm.password) {
    toast.error('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const user = await auth.login(loginForm.username.trim(), loginForm.password)
    toast.success(`欢迎回来，${user.nickname || user.username}`)
    router.push(roleHome(user.role))
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  if (registerForm.username.trim().length < 3) {
    toast.error('用户名至少 3 位')
    return
  }
  if (registerForm.password.length < 6) {
    toast.error('密码至少 6 位')
    return
  }
  if (registerForm.password !== registerForm.confirm) {
    toast.error('两次输入的密码不一致')
    return
  }
  if (!registerForm.targetMajor) {
    toast.error('请选择报考大类')
    return
  }
  if (!registerForm.examYear) {
    toast.error('请选择考试年份')
    return
  }
  loading.value = true
  try {
    const user = await auth.register({
      username: registerForm.username.trim(),
      password: registerForm.password,
      nickname: registerForm.nickname.trim() || undefined,
      targetMajor: registerForm.targetMajor,
      // 只提交考试年份，考试日期由系统按年份自动换算
      examYear: registerForm.examYear,
    })
    toast.success(`注册成功，欢迎 ${user.nickname || user.username}`)
    router.push(roleHome(user.role))
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    loading.value = false
  }
}

function fillDemo(username: string, password: string) {
  tab.value = 'login'
  loginForm.username = username
  loginForm.password = password
}
</script>

<template>
  <div class="login-page">
    <section class="brand-panel">
      <div class="brand-top">
        <div class="brand-mark"><GraduationCap :size="22" /></div>
        <div>
          <div class="brand-name">专升本智备考</div>
          <div class="brand-sub">2026 河北专升本 · 智能备考系统</div>
        </div>
      </div>

      <div class="brand-copy">
        <h1>把每一天的练习，<br />变成考场上的分数。</h1>
        <p>依据河北省 2026 年专升本考试说明与专业对照表构建，覆盖公共文化课与专业考核科目。</p>
      </div>

      <ul class="brand-points">
        <li v-for="p in points" :key="p"><CheckCircle2 :size="17" /> <span>{{ p }}</span></li>
      </ul>

      <div class="brand-facts">
        <div v-for="f in facts" :key="f.label" class="fact">
          <div class="fact-num">{{ f.num }}</div>
          <div class="fact-label">{{ f.label }}</div>
        </div>
      </div>

      <div class="brand-foot">学生学 · 教师教 · 管理员管</div>
    </section>

    <section class="panel">
      <div class="auth-card">
        <div class="auth-head">
          <h2>{{ tab === 'login' ? '登录' : '创建账号' }}</h2>
          <p>{{ tab === 'login' ? '继续你的备考进度' : '填写基本信息，开启备考' }}</p>
        </div>

        <div class="auth-tabs" role="tablist">
          <button type="button" role="tab" :aria-selected="tab === 'login'" :class="{ active: tab === 'login' }" @click="tab = 'login'">登录</button>
          <button type="button" role="tab" :aria-selected="tab === 'register'" :class="{ active: tab === 'register' }" @click="tab = 'register'">注册</button>
        </div>

        <form v-if="tab === 'login'" class="auth-form" @submit.prevent="handleLogin">
          <div class="field">
            <label for="login-username">用户名</label>
            <div class="input-icon">
              <UserRound :size="16" />
              <input id="login-username" v-model="loginForm.username" class="input" autocomplete="username" placeholder="请输入用户名" />
            </div>
          </div>
          <div class="field">
            <label for="login-password">密码</label>
            <div class="input-icon">
              <Lock :size="16" />
              <input id="login-password" v-model="loginForm.password" type="password" class="input" autocomplete="current-password" placeholder="请输入密码" @keyup.enter="handleLogin" />
            </div>
          </div>
          <button class="btn btn-primary btn-lg btn-block" type="submit" :disabled="loading">
            <span v-if="loading" class="spinner light"></span>
            {{ loading ? '登录中…' : '登录系统' }}
            <ArrowRight v-if="!loading" :size="16" />
          </button>

          <div class="demo-box">
            <div class="demo-title">演示账号 · 点击填入</div>
            <div class="demo-row">
              <button type="button" class="demo-btn" @click="fillDemo('student', '123456')"><b>学生</b> student</button>
              <button type="button" class="demo-btn" @click="fillDemo('teacher', '123456')"><b>教师</b> teacher</button>
              <button type="button" class="demo-btn" @click="fillDemo('admin', '123456')"><b>管理员</b> admin</button>
            </div>
            <div class="demo-hint">演示账号默认密码统一为 123456</div>
          </div>
        </form>

        <form v-else class="auth-form" @submit.prevent="handleRegister">
          <div class="two-col">
            <div class="field">
              <label for="reg-username">用户名</label>
              <div class="input-icon">
                <UserRound :size="16" />
                <input id="reg-username" v-model="registerForm.username" class="input" placeholder="3~20 位" />
              </div>
            </div>
            <div class="field">
              <label for="reg-nickname">昵称</label>
              <input id="reg-nickname" v-model="registerForm.nickname" class="input" placeholder="选填" />
            </div>
          </div>
          <div class="two-col">
            <div class="field">
              <label for="reg-pwd">密码</label>
              <div class="input-icon">
                <Lock :size="16" />
                <input id="reg-pwd" v-model="registerForm.password" type="password" class="input" placeholder="至少 6 位" />
              </div>
            </div>
            <div class="field">
              <label for="reg-confirm">确认密码</label>
              <input id="reg-confirm" v-model="registerForm.confirm" type="password" class="input" placeholder="再次输入" />
            </div>
          </div>
          <div class="two-col">
            <div class="field">
              <label for="reg-major">报考大类</label>
              <select id="reg-major" v-model="registerForm.targetMajor" class="select" :disabled="catalogFailed">
                <option value="" disabled>{{ catalogFailed ? '大类目录加载失败，请刷新重试' : '请选择报考大类（10 个考试大类）' }}</option>
                <option v-for="c in catalog.categories" :key="c.category" :value="c.category">
                  {{ c.category }}（{{ c.majorCount }} 个专业）
                </option>
              </select>
            </div>
            <div class="field">
              <label for="reg-year">考试年份</label>
              <div class="input-icon">
                <CalendarDays :size="15" />
                <select id="reg-year" v-model.number="registerForm.examYear" class="select">
                  <option v-for="y in yearOptions" :key="y" :value="y">{{ y }} 年</option>
                </select>
              </div>
            </div>
          </div>
          <div v-if="selectedCategory || examDateInfo" class="reg-hints">
            <p v-if="selectedCategory" class="reg-hint">
              <b>{{ selectedCategory.category }}</b> 考试科目：{{ selectedCategory.subjects.map((s) => s.name).join('、') }}
              <span class="muted">（进入系统后只展示本大类内容）</span>
            </p>
            <p v-if="examDateInfo" class="reg-hint" :class="{ estimated: !examDateInfo.official }">
              系统自动判定 {{ examDateInfo.year }} 年考试时间：<b>{{ examDateInfo.date }}</b>
              <span class="muted">{{ examDateInfo.official ? '（官方公告日期）' : '（按往年 4 月第 3 个周六推算，以省考试院公告为准）' }}</span>
            </p>
          </div>
          <button class="btn btn-primary btn-lg btn-block" type="submit" :disabled="loading">
            <span v-if="loading" class="spinner light"></span>
            {{ loading ? '注册中…' : '注册并开始备考' }}
          </button>
        </form>
      </div>
      <div class="copyright">© 2026 专升本智能备考系统 · Spring Boot 4 · MyBatis-Plus · Oracle 11g · Redis · Sa-Token</div>
    </section>
  </div>
</template>

<style scoped>
.login-page { display: flex; min-height: 100vh; background: var(--surface); }

.brand-panel {
  width: 46%;
  background: linear-gradient(165deg, #113a61 0%, #154b7d 55%, #1b5e9e 100%);
  color: #fff;
  display: flex; flex-direction: column;
  padding: 48px 56px 40px;
  position: relative;
}
.brand-panel::after {
  content: ''; position: absolute; inset: 0; pointer-events: none;
  background-image: radial-gradient(rgba(255,255,255,0.07) 1px, transparent 1px);
  background-size: 22px 22px;
  opacity: 0.5;
}
.brand-panel > * { position: relative; z-index: 1; }
.brand-top { display: flex; align-items: center; gap: 11px; }
.brand-mark { width: 40px; height: 40px; border-radius: 10px; background: rgba(255,255,255,0.12); border: 1px solid rgba(255,255,255,0.18); display: flex; align-items: center; justify-content: center; }
.brand-name { font-size: 16px; font-weight: 700; letter-spacing: 0.02em; }
.brand-sub { font-size: 11.5px; color: #b8d8f0; margin-top: 1px; }
.brand-copy { margin-top: 56px; }
.brand-copy h1 { font-size: 34px; line-height: 1.35; font-weight: 700; letter-spacing: -0.01em; }
.brand-copy p { margin-top: 14px; color: #c6ddf1; font-size: 14px; line-height: 1.8; max-width: 400px; }
.brand-points { margin-top: 28px; display: flex; flex-direction: column; gap: 10px; font-size: 13.5px; color: #e3f0fa; }
.brand-points li { display: flex; align-items: flex-start; gap: 8px; line-height: 1.6; }
.brand-points svg { color: #8ec5ec; flex-shrink: 0; margin-top: 2px; }
.brand-facts { margin-top: auto; display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; border-top: 1px solid rgba(255,255,255,0.14); padding-top: 20px; }
.fact-num { font-size: 22px; font-weight: 700; font-variant-numeric: tabular-nums; letter-spacing: -0.01em; }
.fact-label { font-size: 11.5px; color: #a9c9e3; margin-top: 2px; }
.brand-foot { margin-top: 14px; font-size: 11.5px; color: #86b2d4; letter-spacing: 0.06em; }

.panel { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 36px 28px 20px; background: var(--surface); }
.auth-card { width: 100%; max-width: 396px; }
.auth-head h2 { font-size: 24px; font-weight: 700; color: var(--text-1); letter-spacing: -0.01em; }
.auth-head p { margin-top: 4px; color: var(--text-2); font-size: 13px; }
.auth-tabs { display: flex; background: var(--surface-3); border-radius: var(--radius-md); padding: 3px; gap: 2px; margin: 22px 0 20px; }
.auth-tabs button { flex: 1; border: none; background: transparent; padding: 8px; border-radius: var(--radius-sm); font-size: 13.5px; font-weight: 600; color: var(--text-2); cursor: pointer; transition: all 0.15s; }
.auth-tabs button.active { background: var(--surface); color: var(--brand-700); box-shadow: var(--shadow-xs); }
.auth-form { display: flex; flex-direction: column; gap: 14px; }
.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.demo-box { margin-top: 4px; padding: 12px; border-radius: var(--radius-md); background: var(--surface-2); border: 1px solid var(--border); }
.demo-title { font-size: 12px; color: var(--text-3); margin-bottom: 8px; }
.demo-row { display: grid; grid-template-columns: repeat(3, 1fr); gap: 6px; }
.demo-btn { border: 1px solid var(--border); background: var(--surface); border-radius: var(--radius-sm); padding: 7px 4px; font-size: 12px; color: var(--text-2); cursor: pointer; display: flex; flex-direction: column; align-items: center; gap: 2px; transition: all 0.14s; }
.demo-btn b { font-size: 12px; color: var(--brand-700); font-weight: 600; }
.demo-btn:hover { border-color: var(--brand-300); background: var(--brand-50); }
.demo-hint { margin-top: 8px; font-size: 11.5px; color: var(--text-3); text-align: center; }
.copyright { margin-top: 26px; font-size: 11.5px; color: var(--text-3); text-align: center; line-height: 1.6; }

@media (max-width: 960px) {
  .login-page { flex-direction: column; }
  .brand-panel { width: 100%; padding: 28px 22px 24px; }
  .brand-copy { margin-top: 26px; }
  .brand-copy h1 { font-size: 24px; }
  .brand-points, .brand-facts { display: none; }
  .brand-foot { margin-top: 16px; }
  .panel { padding: 26px 18px 20px; }
}

.reg-hints { display: flex; flex-direction: column; gap: 4px; margin: -4px 0 12px; padding: 9px 12px; border-radius: 8px; background: rgba(27, 94, 158, 0.05); border: 1px solid rgba(27, 94, 158, 0.12); }
.reg-hint { margin: 0; font-size: 12px; line-height: 1.6; color: var(--text-2); }
.reg-hint b { color: var(--brand-700); font-weight: 650; }
.reg-hint.estimated b { color: var(--accent-600, #b45309); }
.reg-hint .muted { color: var(--text-3); }
</style>
