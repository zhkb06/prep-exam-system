<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import {
  Activity,
  Award,
  BookOpenCheck,
  CheckCircle2,
  Clock,
  Download,
  Eye,
  FileText,
  NotebookPen,
  RefreshCw,
  Search,
  Users,
} from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { metaApi, teacherApi } from '@/api'
import type { StudentDetail, StudentLearn, SubjectVO, TeacherExam } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { formatDateTime, formatDuration } from '@/utils/format'
import { exportCsv } from '@/utils/exportCsv'

const route = useRoute()
const toast = useToast()

const tab = ref<'students' | 'exams'>(route.query.tab === 'exams' ? 'exams' : 'students')
const meta = ref<SubjectVO[]>([])
const loading = ref(false)

const studentList = ref<StudentLearn[]>([])
const studentPage = ref(1)
const studentSize = 8
const studentPages = ref(1)
const studentTotal = ref(0)
const studentKeyword = ref('')

const examList = ref<TeacherExam[]>([])
const examPage = ref(1)
const examSize = 8
const examPages = ref(1)
const examTotal = ref(0)
const examFilters = reactive({ subjectId: '', keyword: '' })

const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<StudentDetail | null>(null)
const exporting = ref(false)

async function exportStudents() {
  exporting.value = true
  try {
    const all: StudentLearn[] = []
    let p = 1
    while (true) {
      const res = await teacherApi.students({ page: p, size: 100, keyword: studentKeyword.value.trim() || undefined })
      all.push(...res.records)
      if (p >= res.pages || res.records.length === 0) break
      p += 1
    }
    exportCsv(
      '学生学情.csv',
      ['用户名', '昵称', '状态', '报考专业', '考试日期', '累计答题', '答对', '正确率(%)', '模考次数', '模考均分', '待复习错题', '最近学习'],
      all.map((s) => [s.username, s.nickname, s.status === 1 ? '正常' : '已禁用', s.targetMajor || '', s.examDate || '',
        s.totalAnswered, s.totalCorrect, s.accuracy, s.examCount, s.avgExamScore, s.wrongPending, formatDateTime(s.lastStudyTime)]),
    )
    toast.success(`已导出 ${all.length} 名学生的学情数据`)
  } catch (e) { toast.error((e as Error).message) } finally { exporting.value = false }
}

async function exportExams() {
  exporting.value = true
  try {
    const all: TeacherExam[] = []
    let p = 1
    while (true) {
      const res = await teacherApi.exams({
        page: p, size: 100,
        subjectId: examFilters.subjectId || undefined,
        keyword: examFilters.keyword.trim() || undefined,
      })
      all.push(...res.records)
      if (p >= res.pages || res.records.length === 0) break
      p += 1
    }
    exportCsv(
      '模考记录.csv',
      ['学生', '用户名', '试卷', '科目', '得分', '满分', '答对', '总题数', '用时(秒)', '开始时间', '交卷时间'],
      all.map((e) => [e.studentName, e.username, e.title, e.subjectName, e.score, e.totalScore, e.correctCount,
        e.totalCount, e.usedSec || 0, formatDateTime(e.startTime), formatDateTime(e.submitTime)]),
    )
    toast.success(`已导出 ${all.length} 条模考记录`)
  } catch (e) { toast.error((e as Error).message) } finally { exporting.value = false }
}

async function loadStudents() {
  loading.value = true
  try {
    const res = await teacherApi.students({ page: studentPage.value, size: studentSize, keyword: studentKeyword.value.trim() || undefined })
    studentList.value = res.records
    studentTotal.value = res.total
    studentPages.value = Math.max(1, res.pages)
  } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}

async function loadExams() {
  loading.value = true
  try {
    const res = await teacherApi.exams({
      page: examPage.value, size: examSize,
      subjectId: examFilters.subjectId || undefined,
      keyword: examFilters.keyword.trim() || undefined,
    })
    examList.value = res.records
    examTotal.value = res.total
    examPages.value = Math.max(1, res.pages)
  } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}

function switchTab(value: 'students' | 'exams') {
  tab.value = value
  if (value === 'students') loadStudents()
  else loadExams()
}

async function openReport(student: StudentLearn) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = null
  try { detail.value = await teacherApi.studentReport(student.id) } catch (e) { toast.error((e as Error).message) } finally { detailLoading.value = false }
}

onMounted(async () => {
  try { meta.value = await metaApi.subjects() } catch { /* 忽略 */ }
  if (tab.value === 'exams') await loadExams()
  else await loadStudents()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">学生学情</h1>
        <p class="page-subtitle">教师端只读查看学生学习数据与模拟考试成绩，不修改学生个人数据</p>
      </div>
      <button class="btn btn-outline" :disabled="loading" @click="tab === 'students' ? loadStudents() : loadExams()"><RefreshCw :size="15" /> 刷新</button>
    </div>

    <div class="seg-tabs tabs">
      <button type="button" :class="{ active: tab === 'students' }" @click="switchTab('students')"><Users :size="14" /> 学生学情</button>
      <button type="button" :class="{ active: tab === 'exams' }" @click="switchTab('exams')"><FileText :size="14" /> 模考记录</button>
    </div>

    <!-- 学生学情 -->
    <template v-if="tab === 'students'">
      <div class="card">
        <div class="card-head">
          <div class="card-title"><Users :size="18" /> 学生列表</div>
          <div class="flex gap-8">
            <div class="search-box"><Search :size="15" /><input v-model="studentKeyword" class="input" placeholder="搜索用户名 / 昵称" @keyup.enter="studentPage = 1; loadStudents()" /></div>
            <button class="btn btn-sm btn-primary" @click="studentPage = 1; loadStudents()">查询</button>
            <button class="btn btn-sm btn-outline" :disabled="exporting" @click="exportStudents"><Download :size="13" /> 导出学情</button>
          </div>
        </div>
        <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载学生数据…</div>
        <template v-else-if="studentList.length">
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>学生</th><th>状态</th><th>报考信息</th><th>答题</th><th>正确率</th><th>模考</th><th>待复习错题</th><th>最近学习</th><th style="text-align: right">操作</th></tr></thead>
              <tbody>
                <tr v-for="s in studentList" :key="s.id">
                  <td>
                    <div class="user-cell">
                      <div class="u-avatar">{{ (s.nickname || s.username).slice(0, 1) }}</div>
                      <div><div class="u-name">{{ s.nickname || s.username }}</div><div class="u-id">@{{ s.username }}</div></div>
                    </div>
                  </td>
                  <td><span class="badge" :class="s.status === 1 ? 'badge-green' : 'badge-red'">{{ s.status === 1 ? '正常' : '已禁用' }}</span></td>
                  <td><div class="info-cell"><span>{{ s.targetMajor || '未填写专业' }}</span><small class="muted">{{ s.examDate || '未设置考试日期' }}</small></div></td>
                  <td>{{ s.totalAnswered }} 题</td>
                  <td><span :style="{ color: s.accuracy >= 80 ? '#0f7b5a' : s.accuracy >= 60 ? '#b45309' : '#c2372c', fontWeight: 600 }">{{ s.accuracy }}%</span></td>
                  <td><div class="info-cell"><span>{{ s.examCount }} 次</span><small class="muted">均分 {{ s.avgExamScore }}</small></div></td>
                  <td><span class="badge badge-amber">{{ s.wrongPending }} 道</span></td>
                  <td class="muted">{{ formatDateTime(s.lastStudyTime) }}</td>
                  <td><div class="row-actions"><button class="btn btn-sm btn-outline" @click="openReport(s)"><Eye :size="13" /> 查看学情</button></div></td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-if="studentPages > 1" class="pagination">
            <span>共 {{ studentTotal }} 人 · 第 {{ studentPage }} / {{ studentPages }} 页</span>
            <button class="btn btn-sm btn-outline" :disabled="studentPage <= 1" @click="studentPage--; loadStudents()">上一页</button>
            <button class="btn btn-sm btn-outline" :disabled="studentPage >= studentPages" @click="studentPage++; loadStudents()">下一页</button>
          </div>
        </template>
        <div v-else class="empty"><Users :size="32" /><strong>暂无学生数据</strong><span>注册学生后这里会展示学习统计</span></div>
      </div>
    </template>

    <!-- 模考记录 -->
    <template v-else>
      <div class="card">
        <div class="card-head">
          <div class="card-title"><FileText :size="18" /> 全平台模拟考试记录</div>
          <div class="flex gap-8 wrap">
            <select v-model="examFilters.subjectId" class="select" style="width: 150px" @change="examPage = 1; loadExams()">
              <option value="">全部科目</option>
              <option v-for="s in meta" :key="s.id" :value="s.id">{{ s.name }}</option>
            </select>
            <div class="search-box"><Search :size="15" /><input v-model="examFilters.keyword" class="input" placeholder="搜索学生" @keyup.enter="examPage = 1; loadExams()" /></div>
            <button class="btn btn-sm btn-primary" @click="examPage = 1; loadExams()">查询</button>
            <button class="btn btn-sm btn-outline" :disabled="exporting" @click="exportExams"><Download :size="13" /> 导出成绩</button>
          </div>
        </div>
        <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载考试记录…</div>
        <template v-else-if="examList.length">
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>学生</th><th>试卷</th><th>科目</th><th>得分</th><th>答对</th><th>用时</th><th>交卷时间</th></tr></thead>
              <tbody>
                <tr v-for="e in examList" :key="e.id">
                  <td><b>{{ e.studentName }}</b><div class="muted u-id">@{{ e.username }}</div></td>
                  <td>{{ e.title }}</td><td>{{ e.subjectName }}</td>
                  <td><b style="color: var(--brand-700)">{{ e.score }}</b><small class="muted"> / {{ e.totalScore }}</small></td>
                  <td>{{ e.correctCount }} / {{ e.totalCount }}</td>
                  <td>{{ formatDuration(e.usedSec || 0) }}</td>
                  <td class="muted">{{ formatDateTime(e.submitTime || e.startTime) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <div v-if="examPages > 1" class="pagination">
            <span>共 {{ examTotal }} 条 · 第 {{ examPage }} / {{ examPages }} 页</span>
            <button class="btn btn-sm btn-outline" :disabled="examPage <= 1" @click="examPage--; loadExams()">上一页</button>
            <button class="btn btn-sm btn-outline" :disabled="examPage >= examPages" @click="examPage++; loadExams()">下一页</button>
          </div>
        </template>
        <div v-else class="empty"><FileText :size="32" /><strong>暂无模考记录</strong><span>学生完成模拟考试后，成绩会显示在这里</span></div>
      </div>
    </template>

    <!-- 学生学情详情 -->
    <Modal v-model="detailOpen" title="学生学情详情（教师只读）" width="760px">
      <div v-if="detailLoading" class="loading-box"><span class="spinner"></span> 加载学情报告…</div>
      <template v-else-if="detail">
        <div class="detail-head">
          <div class="u-avatar big">{{ (detail.student.nickname || detail.student.username).slice(0, 1) }}</div>
          <div>
            <h3>{{ detail.student.nickname || detail.student.username }} <span class="muted">@{{ detail.student.username }}</span></h3>
            <p class="muted">{{ detail.student.targetMajor || '未填写专业' }} · {{ detail.student.examDate || '未设置考试日期' }}</p>
          </div>
        </div>
        <div class="mini-stats">
          <div class="mini-stat"><Activity :size="17" /><span>累计答题</span><b>{{ detail.report.overview.totalAnswered }}</b></div>
          <div class="mini-stat"><CheckCircle2 :size="17" /><span>正确率</span><b>{{ detail.report.overview.accuracy }}%</b></div>
          <div class="mini-stat"><Award :size="17" /><span>模考均分</span><b>{{ detail.report.overview.avgExamScore }}</b></div>
          <div class="mini-stat"><NotebookPen :size="17" /><span>待复习错题</span><b>{{ detail.report.overview.wrongPending }}</b></div>
        </div>
        <div class="detail-block">
          <div class="block-title"><BookOpenCheck :size="16" /> 薄弱知识点</div>
          <div v-if="detail.report.weakPoints.length" class="weak-list">
            <div v-for="w in detail.report.weakPoints" :key="w.kpId" class="weak-item">
              <div class="weak-top"><b>{{ w.kpName }}</b><span>{{ w.accuracy }}%</span></div>
              <div class="progress red"><span :style="{ width: Math.max(4, Number(w.accuracy)) + '%' }"></span></div>
              <div class="muted weak-sub">{{ w.subjectName }} · 已练 {{ w.totalCount }} 题 · 掌握分 {{ w.masteryScore }}</div>
            </div>
          </div>
          <p v-else class="muted">该学生暂无明显薄弱知识点，或尚未形成学情画像。</p>
        </div>
        <div class="detail-block">
          <div class="block-title"><Clock :size="16" /> 智能建议</div>
          <ul class="suggest-list"><li v-for="(s, i) in detail.report.suggestions" :key="i"><span>{{ i + 1 }}</span>{{ s }}</li></ul>
        </div>
        <div class="detail-block">
          <div class="block-title"><BookOpenCheck :size="16" /> 知识点掌握度（前 8 项）</div>
          <div class="table-wrap">
            <table class="table">
              <thead><tr><th>知识点</th><th>科目</th><th>练习</th><th>正确率</th><th>掌握分</th></tr></thead>
              <tbody>
                <tr v-for="k in detail.report.knowledgeStats.slice(0, 8)" :key="k.kpId">
                  <td>{{ k.kpName }}</td><td class="muted">{{ k.subjectName }}</td><td>{{ k.totalCount }}</td><td>{{ k.accuracy }}%</td><td>{{ k.masteryScore }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-if="!detail.report.knowledgeStats.length" class="muted">暂无知识点统计数据。</p>
        </div>
      </template>
      <div v-else class="empty"><Users :size="30" /><span>未获取到学情数据</span></div>
    </Modal>
  </div>
</template>

<style scoped>
.tabs { width: fit-content; }
.tabs button { display: inline-flex; align-items: center; gap: 5px; }
.search-box { position: relative; width: 220px; }
.search-box > svg { position: absolute; left: 10px; top: 50%; transform: translateY(-50%); color: var(--text-3); }
.search-box .input { padding-left: 32px; }
.user-cell { display: flex; align-items: center; gap: 9px; }
.u-avatar { width: 34px; height: 34px; border-radius: 50%; background: linear-gradient(135deg, #2777b5, #2c6fa8); color: #fff; display: flex; align-items: center; justify-content: center; font-weight: 650; flex-shrink: 0; }
.u-avatar.big { width: 48px; height: 48px; font-size: 18px; }
.u-name { font-size: 13.5px; font-weight: 600; }
.u-id { font-size: 11.5px; color: var(--text-3); }
.info-cell { display: flex; flex-direction: column; font-size: 12.5px; }
.row-actions { display: flex; justify-content: flex-end; }
.detail-head { display: flex; align-items: center; gap: 12px; padding-bottom: 14px; border-bottom: 1px dashed var(--border); }
.detail-head h3 { font-size: 17px; }
.mini-stats { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin: 16px 0; }
.mini-stat { display: flex; flex-direction: column; gap: 3px; padding: 12px; border-radius: 11px; background: #f7fafd; border: 1px solid #edf3f9; color: var(--brand-600); }
.mini-stat span { font-size: 12px; color: var(--text-2); }
.mini-stat b { font-size: 19px; color: var(--text-1); }
.detail-block { margin-top: 18px; }
.block-title { display: flex; align-items: center; gap: 6px; font-weight: 650; font-size: 14px; margin-bottom: 10px; color: var(--brand-700); }
.weak-list { display: flex; flex-direction: column; gap: 10px; }
.weak-top { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 5px; }
.weak-top span { color: #c2372c; font-weight: 650; }
.weak-sub { font-size: 11.5px; margin-top: 4px; }
.suggest-list { display: flex; flex-direction: column; gap: 7px; }
.suggest-list li { display: flex; gap: 8px; font-size: 13px; color: var(--text-2); line-height: 1.6; }
.suggest-list li span { width: 19px; height: 19px; border-radius: 6px; background: var(--brand-50); color: var(--brand-700); font-size: 11px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex-shrink: 0; margin-top: 1px; }
@media (max-width: 720px) { .mini-stats { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
</style>
