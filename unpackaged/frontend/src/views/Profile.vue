<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { CalendarDays, KeyRound, Save, ShieldCheck, UserRound } from 'lucide-vue-next'
import { authApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { useCatalogStore } from '@/stores/catalog'
import { useToast } from '@/composables/useToast'
import { formatDateTime } from '@/utils/format'
import { roleLabel } from '@/utils/role'
import { defaultExamYears, examDateOfYear, examYearOf } from '@/utils/examCalendar'

const router = useRouter()
const auth = useAuthStore()
const catalog = useCatalogStore()
const toast = useToast()

const yearOptions = defaultExamYears()
const profileForm = reactive({
  nickname: '',
  category: '',
  specificMajor: '',
  examYear: null as number | null,
  dailyGoal: 20,
})
const pwdForm = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const savingProfile = ref(false)
const role = computed(() => auth.user?.role || 'student')
const isStudent = computed(() => role.value === 'student')
const savingPwd = ref(false)

const currentCategory = computed(() => catalog.categories.find((c) => c.category === profileForm.category) || null)
const majorOptions = computed(() => currentCategory.value?.majors || [])
const examSubjectNames = computed(() => (currentCategory.value ? currentCategory.value.subjects.map((s) => s.name) : []))
const examDateInfo = computed(() => (profileForm.examYear ? examDateOfYear(profileForm.examYear) : null))
const yearSelectOptions = computed(() => {
  const set = new Set<number>(yearOptions)
  if (profileForm.examYear) set.add(profileForm.examYear)
  return Array.from(set).sort((a, b) => a - b)
})

function onCategoryChange() {
  // 换了大类后，已选的具体专业若不属于新大类则清空
  if (profileForm.specificMajor && !majorOptions.value.includes(profileForm.specificMajor)) {
    profileForm.specificMajor = ''
  }
}

function fillForm() {
  profileForm.nickname = auth.user?.nickname || ''
  profileForm.dailyGoal = auth.user?.dailyGoal || 20
  if (!isStudent.value) return
  const cat = catalog.categoryOf(auth.user?.targetMajor) || catalog.categories.find((c) => c.category === auth.user?.examCategory)
  profileForm.category = cat?.category || ''
  const tm = (auth.user?.targetMajor || '').trim()
  profileForm.specificMajor = cat && tm !== cat.category && cat.majors.includes(tm) ? tm : ''
  const year = examYearOf(auth.user?.examDate, auth.user?.examYear)
  profileForm.examYear = year || yearOptions[0] || null
}

onMounted(async () => {
  try {
    await auth.fetchMe()
  } catch {
    // 忽略，使用本地缓存
  }
  try {
    await catalog.ensure()
  } catch {
    // 大类目录加载失败不影响资料编辑
  }
  fillForm()
})

async function saveProfile() {
  if (profileForm.dailyGoal < 1 || profileForm.dailyGoal > 200) {
    toast.error('每日目标需在 1~200 题之间')
    return
  }
  if (isStudent.value && !profileForm.category) {
    toast.error('请选择报考大类')
    return
  }
  savingProfile.value = true
  try {
    const user = await authApi.updateProfile(isStudent.value
      ? {
          nickname: profileForm.nickname.trim() || undefined,
          targetMajor: (profileForm.specificMajor || profileForm.category).trim(),
          examYear: profileForm.examYear,
          dailyGoal: profileForm.dailyGoal,
        }
      : { nickname: profileForm.nickname.trim() || undefined })
    auth.updateUser(user)
    fillForm()
    toast.success('个人资料已保存')
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    savingProfile.value = false
  }
}

async function savePassword() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    toast.error('请填写原密码与新密码')
    return
  }
  if (pwdForm.newPassword.length < 6) {
    toast.error('新密码至少 6 位')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirm) {
    toast.error('两次输入的新密码不一致')
    return
  }
  savingPwd.value = true
  try {
    await authApi.changePassword({ oldPassword: pwdForm.oldPassword, newPassword: pwdForm.newPassword })
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirm = ''
    toast.success('密码修改成功，请使用新密码重新登录')
    // 改密后强制退出：清除本地登录态并回到登录页，旧 token 由后端 kickout 失效
    await auth.logout()
    router.replace('/login')
  } catch (e) {
    toast.error((e as Error).message)
  } finally {
    savingPwd.value = false
  }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">个人设置</h1>
        <p class="page-subtitle">维护你的备考档案与账号安全信息</p>
      </div>
    </div>

    <div class="profile-grid">
      <div class="card">
        <div class="card-head"><div class="card-title"><UserRound :size="18" /> 基本资料</div></div>
        <div class="form-grid">
          <div class="field">
            <label>用户名</label>
            <input class="input" :value="auth.user?.username" disabled />
          </div>
          <div class="field">
            <label>角色</label>
            <input class="input" :value="roleLabel(role)" disabled />
          </div>
          <div class="field">
            <label>昵称</label>
            <input v-model="profileForm.nickname" class="input" maxlength="30" placeholder="请输入昵称" />
          </div>
          <div class="field span-2" v-if="isStudent">
            <label>报考大类与目标专业（依据 2026 河北专升本专业对照表；只需先选大类，具体专业可选填）</label>
            <div class="major-pick">
              <select v-model="profileForm.category" class="select" @change="onCategoryChange">
                <option value="" disabled>请选择报考大类</option>
                <option v-for="c in catalog.categories" :key="c.category" :value="c.category">
                  {{ c.category }}（{{ c.majorCount }} 个专业）
                </option>
              </select>
              <select v-model="profileForm.specificMajor" class="select" :disabled="!majorOptions.length">
                <option value="">不细分具体专业（按大类备考）</option>
                <option v-for="o in majorOptions" :key="o" :value="o">{{ o }}</option>
              </select>
            </div>
            <span v-if="currentCategory" class="muted" style="font-size: 12px">
              {{ currentCategory.category }} 考试科目：{{ examSubjectNames.join('、') }}；进入系统后只展示本大类相关内容
            </span>
          </div>
          <div class="field" v-if="isStudent">
            <label>考试年份（系统自动判定当年考试时间）</label>
            <div class="input-icon">
              <CalendarDays :size="16" />
              <select v-model.number="profileForm.examYear" class="select">
                <option v-for="y in yearSelectOptions" :key="y" :value="y">{{ y }} 年</option>
              </select>
            </div>
            <span v-if="examDateInfo" class="muted" style="font-size: 12px">
              预计考试日期：{{ examDateInfo.date }}{{ examDateInfo.official ? '（官方公告）' : '（按往年规律推算，以省考试院公告为准）' }}
            </span>
          </div>
          <div class="field" v-if="isStudent">
            <label>每日刷题目标（题）</label>
            <input v-model.number="profileForm.dailyGoal" type="number" min="1" max="200" class="input" />
          </div>
        </div>
        <div class="form-foot">
          <span class="muted">注册时间：{{ formatDateTime(auth.user?.createTime) }}</span>
          <button class="btn btn-primary" :disabled="savingProfile" @click="saveProfile">
            <span v-if="savingProfile" class="spinner light"></span>
            <Save v-else :size="16" />
            {{ savingProfile ? '保存中…' : '保存资料' }}
          </button>
        </div>
      </div>

      <div class="side-col">
        <div class="card security-card">
          <div class="card-head"><div class="card-title"><ShieldCheck :size="18" /> 账号概览</div></div>
          <div class="info-row"><span>登录账号</span><b>{{ auth.user?.username }}</b></div>
          <div class="info-row"><span>账号角色</span><b>{{ roleLabel(role) }}</b></div>
          <div v-if="isStudent" class="info-row"><span>报考大类</span><b>{{ currentCategory?.category || auth.user?.examCategory || '未设置' }}</b></div>
          <div v-if="isStudent" class="info-row"><span>目标专业</span><b>{{ profileForm.specificMajor || '未细分（按大类备考）' }}</b></div>
          <div v-if="isStudent && currentCategory" class="info-row"><span>考试科目</span><b>{{ examSubjectNames.join(' / ') }}</b></div>
          <div v-if="isStudent" class="info-row">
            <span>考试时间</span>
            <b>{{ examDateInfo ? `${examDateInfo.year} 年 · ${examDateInfo.date}` : '未设置' }}</b>
          </div>
          <div v-if="isStudent" class="info-row"><span>每日目标</span><b>{{ auth.user?.dailyGoal || 20 }} 题</b></div>
        </div>

        <div class="card">
          <div class="card-head"><div class="card-title"><KeyRound :size="18" /> 修改密码</div></div>
          <div class="pwd-form">
            <div class="field">
              <label>原密码</label>
              <input v-model="pwdForm.oldPassword" type="password" class="input" autocomplete="current-password" placeholder="请输入原密码" />
            </div>
            <div class="field">
              <label>新密码</label>
              <input v-model="pwdForm.newPassword" type="password" class="input" autocomplete="new-password" placeholder="至少 6 位" />
            </div>
            <div class="field">
              <label>确认新密码</label>
              <input v-model="pwdForm.confirm" type="password" class="input" autocomplete="new-password" placeholder="再次输入新密码" />
            </div>
            <button class="btn btn-outline btn-block" :disabled="savingPwd" @click="savePassword">
              <span v-if="savingPwd" class="spinner"></span>
              {{ savingPwd ? '提交中…' : '确认修改密码' }}
            </button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.profile-grid { display: grid; grid-template-columns: 1.55fr 1fr; gap: 18px; align-items: start; }
.side-col { display: flex; flex-direction: column; gap: 18px; }
.input-icon { position: relative; }
.input-icon > svg { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--text-3); pointer-events: none; }
.input-icon .input { padding-left: 38px; }
.form-foot { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-top: 20px; padding-top: 16px; border-top: 1px dashed var(--border); flex-wrap: wrap; font-size: 12.5px; }
.info-row { display: flex; justify-content: space-between; gap: 10px; padding: 9px 0; border-bottom: 1px dashed #edf2f7; font-size: 13.5px; }
.info-row:last-child { border-bottom: none; }
.info-row span { color: var(--text-3); }
.info-row b { font-weight: 600; }
.pwd-form { display: flex; flex-direction: column; gap: 13px; }
.spinner.light { border-color: rgba(255, 255, 255, 0.4); border-top-color: #fff; width: 15px; height: 15px; }
@media (max-width: 1000px) { .profile-grid { grid-template-columns: 1fr; } }

.major-pick { display: flex; gap: 8px; flex-wrap: wrap; }
.major-pick .select { flex: 1; min-width: 180px; }
</style>
