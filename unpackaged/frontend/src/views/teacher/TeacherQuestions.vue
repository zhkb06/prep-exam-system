<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { CircleAlert, FileText, LibraryBig, Plus, Search, SquarePen, Trash2, Upload } from 'lucide-vue-next'
import Modal from '@/components/Modal.vue'
import { metaApi, teacherApi } from '@/api'
import type { AdminQuestion, ImportResult, OptionItem, QuestionUpsertPayload, SubjectVO } from '@/api/types'
import { useToast } from '@/composables/useToast'
import { difficultyClass, difficultyLabel, formatDateTime, typeBadgeClass, typeLabel } from '@/utils/format'

const toast = useToast()
const route = useRoute()

const meta = ref<SubjectVO[]>([])
const list = ref<AdminQuestion[]>([])
const loading = ref(true)
const page = ref(1)
const size = 8
const total = ref(0)
const pages = ref(1)

const filters = reactive({
  subjectId: '',
  questionType: undefined as number | undefined,
  difficulty: undefined as number | undefined,
  status: undefined as number | undefined,
  keyword: '',
})

const dialogOpen = ref(false)
const editingId = ref<string | null>(null)
const saving = ref(false)

const defaultOptions = (): OptionItem[] => ['A', 'B', 'C', 'D'].map((key) => ({ key, text: '' }))
const form = reactive({
  subjectId: '',
  chapterId: '',
  kpId: '',
  questionType: 1,
  difficulty: 3,
  stem: '',
  options: defaultOptions() as OptionItem[],
  answer: '',
  analysis: '',
  tagsText: '',
  source: '',
  status: 1,
})

const formChapters = computed(() => meta.value.find((s) => s.id === form.subjectId)?.chapters || [])
const formKps = computed(() => formChapters.value.find((c) => c.id === form.chapterId)?.knowledgePoints || [])
const isChoice = computed(() => form.questionType === 1 || form.questionType === 2)
const isJudge = computed(() => form.questionType === 3)

const importOpen = ref(false)
const importText = ref('')
const importing = ref(false)
const importResult = ref<ImportResult | null>(null)
const offlineTarget = ref<AdminQuestion | null>(null)

const sampleJson = JSON.stringify([
  {
    subjectId: '1', chapterId: '101', kpId: '1101', questionType: 1, difficulty: 2,
    stem: '示例：She ______ to school by bike every day.',
    options: [{ key: 'A', text: 'go' }, { key: 'B', text: 'goes' }, { key: 'C', text: 'going' }, { key: 'D', text: 'went' }],
    answer: 'B', analysis: '第三人称单数。', tags: ['一般现在时'], source: '批量导入示例', status: 1,
  },
], null, 2)

async function loadMeta() {
  try { meta.value = await metaApi.subjects() } catch (e) { toast.error((e as Error).message) }
}

async function load() {
  loading.value = true
  try {
    const res = await teacherApi.questions({
      page: page.value, size,
      subjectId: filters.subjectId || undefined,
      questionType: filters.questionType,
      difficulty: filters.difficulty,
      status: filters.status,
      keyword: filters.keyword.trim() || undefined,
    })
    list.value = res.records
    total.value = res.total
    pages.value = Math.max(1, res.pages)
  } catch (e) { toast.error((e as Error).message) } finally { loading.value = false }
}

onMounted(async () => {
  const fromQuery = route.query.subjectId
  if (typeof fromQuery === 'string' && fromQuery) filters.subjectId = fromQuery
  await loadMeta()
  await load()
})

function search() { page.value = 1; load() }
function resetFilters() {
  filters.subjectId = ''; filters.questionType = undefined; filters.difficulty = undefined
  filters.status = undefined; filters.keyword = ''; search()
}
function goPage(p: number) { if (p >= 1 && p <= pages.value) { page.value = p; load() } }

function resetForm() {
  form.subjectId = ''; form.chapterId = ''; form.kpId = ''
  form.questionType = 1; form.difficulty = 3; form.stem = ''
  form.options = defaultOptions(); form.answer = ''; form.analysis = ''
  form.tagsText = ''; form.source = ''; form.status = 1
}
function openCreate() { resetForm(); editingId.value = null; dialogOpen.value = true }
function openEdit(row: AdminQuestion) {
  editingId.value = row.id
  form.subjectId = row.subjectId; form.chapterId = row.chapterId; form.kpId = row.kpId
  form.questionType = row.questionType; form.difficulty = row.difficulty; form.stem = row.stem
  form.options = row.options?.length ? row.options.map((o) => ({ key: o.key, text: o.text })) : defaultOptions()
  form.answer = row.answer; form.analysis = row.analysis || ''
  form.tagsText = (row.tags || []).join('，'); form.source = row.source || ''; form.status = row.status
  dialogOpen.value = true
}
function onSubjectChange() { form.chapterId = ''; form.kpId = '' }
function onChapterChange() { form.kpId = '' }
function onTypeChange() {
  if (isChoice.value && form.options.length < 2) form.options = defaultOptions()
  if (isJudge.value) form.answer = form.answer === 'B' ? 'B' : 'A'
  else if (form.questionType === 4) form.answer = ''
  else if (form.answer.length > 1) form.answer = ''
}
function addOption() {
  if (form.options.length >= 8) { toast.info('最多支持 8 个选项'); return }
  form.options.push({ key: String.fromCharCode(65 + form.options.length), text: '' })
}
function removeOption(index: number) {
  if (form.options.length <= 2) { toast.info('选择题至少保留 2 个选项'); return }
  form.options.splice(index, 1)
  form.options.forEach((o, i) => (o.key = String.fromCharCode(65 + i)))
  form.answer = ''
}
function buildPayload(): QuestionUpsertPayload {
  return {
    subjectId: form.subjectId || null, chapterId: form.chapterId || null, kpId: form.kpId || null,
    questionType: form.questionType, difficulty: form.difficulty, stem: form.stem.trim(),
    options: isChoice.value ? form.options.map((o) => ({ key: o.key, text: o.text.trim() })) : [],
    answer: form.answer.trim(), analysis: form.analysis.trim(),
    tags: form.tagsText.split(/[,，]/).map((t) => t.trim()).filter(Boolean),
    source: form.source.trim(), status: form.status,
  }
}
async function saveQuestion() {
  const payload = buildPayload()
  if (!payload.subjectId || !payload.chapterId || !payload.kpId) { toast.info('请完整选择科目、章节与知识点'); return }
  if (!payload.stem) { toast.info('请填写题干'); return }
  if (isChoice.value && (payload.options.some((o) => !o.text) || !payload.answer)) { toast.info('请填写完整选项与正确答案'); return }
  if (!payload.answer) { toast.info('请填写参考答案'); return }
  saving.value = true
  try {
    if (editingId.value) { await teacherApi.updateQuestion(editingId.value, payload); toast.success('题目已更新') }
    else { await teacherApi.createQuestion(payload); toast.success('题目创建成功') }
    dialogOpen.value = false
    await Promise.all([load(), loadMeta()])
  } catch (e) { toast.error((e as Error).message) } finally { saving.value = false }
}
async function confirmOffline() {
  const row = offlineTarget.value; if (!row) return
  offlineTarget.value = null
  try { await teacherApi.offlineQuestion(row.id); toast.success('题目已下架'); await Promise.all([load(), loadMeta()]) }
  catch (e) { toast.error((e as Error).message) }
}
async function toggleOnline(row: AdminQuestion) {
  try {
    await teacherApi.updateQuestion(row.id, {
      subjectId: row.subjectId, chapterId: row.chapterId, kpId: row.kpId,
      questionType: row.questionType, difficulty: row.difficulty, stem: row.stem,
      options: row.questionType === 1 || row.questionType === 2 ? row.options : [],
      answer: row.answer, analysis: row.analysis || '', tags: row.tags || [], source: row.source || '',
      status: row.status === 1 ? 0 : 1,
    })
    toast.success(row.status === 1 ? '题目已下架' : '题目已重新上架')
    await Promise.all([load(), loadMeta()])
  } catch (e) { toast.error((e as Error).message) }
}
function openImport() { importText.value = ''; importResult.value = null; importOpen.value = true }
async function submitImport() {
  let parsed: unknown
  try { parsed = JSON.parse(importText.value) } catch { toast.error('JSON 解析失败'); return }
  if (!Array.isArray(parsed) || !parsed.length) { toast.error('请提供非空的题目数组'); return }
  importing.value = true
  try {
    const res = await teacherApi.importQuestions(parsed as QuestionUpsertPayload[])
    importResult.value = res
    if (res.imported > 0) { toast.success(`成功导入 ${res.imported} 道题目`); await Promise.all([load(), loadMeta()]) }
    else toast.error('没有题目导入成功，请查看错误说明')
  } catch (e) { toast.error((e as Error).message) } finally { importing.value = false }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">题库管理</h1>
        <p class="page-subtitle">教师端职责：维护各科目题目内容，下架不会删除历史答题记录</p>
      </div>
      <div class="flex gap-8">
        <button class="btn btn-outline" @click="openImport"><Upload :size="16" /> 批量导入</button>
        <button class="btn btn-primary" @click="openCreate"><Plus :size="16" /> 新增题目</button>
      </div>
    </div>

    <div class="card filter-card">
      <div class="filter-row">
        <select v-model="filters.subjectId" class="select" style="width: 150px" @change="search">
          <option value="">全部科目</option>
          <option v-for="s in meta" :key="s.id" :value="s.id">{{ s.name }}</option>
        </select>
        <select v-model="filters.questionType" class="select" style="width: 130px" @change="search">
          <option :value="undefined">全部题型</option>
          <option :value="1">单选题</option><option :value="2">多选题</option>
          <option :value="3">判断题</option><option :value="4">填空题</option>
        </select>
        <select v-model="filters.status" class="select" style="width: 130px" @change="search">
          <option :value="undefined">全部状态</option><option :value="1">已上架</option><option :value="0">已下架</option>
        </select>
        <div class="search-box">
          <Search :size="16" />
          <input v-model="filters.keyword" class="input" placeholder="搜索题干 / 标签" @keyup.enter="search" />
        </div>
        <button class="btn btn-primary" @click="search"><Search :size="15" /> 查询</button>
        <button class="btn btn-ghost" @click="resetFilters">重置</button>
      </div>
    </div>

    <div class="card">
      <div class="card-head">
        <div class="card-title"><LibraryBig :size="18" /> 题目列表</div>
        <span class="muted" style="font-size: 12.5px">共 {{ total }} 道题</span>
      </div>
      <div v-if="loading" class="loading-box"><span class="spinner"></span> 加载题库…</div>
      <template v-else-if="list.length">
        <div class="table-wrap">
          <table class="table">
            <thead>
              <tr><th style="width: 40%">题干</th><th>分类</th><th>题型 / 难度</th><th>状态</th><th>更新时间</th><th style="text-align: right">操作</th></tr>
            </thead>
            <tbody>
              <tr v-for="q in list" :key="q.id">
                <td>
                  <div class="stem-cell">{{ q.stem }}</div>
                  <div class="stem-sub">答案：<b>{{ q.answer }}</b><template v-if="q.source"> · {{ q.source }}</template></div>
                </td>
                <td><div class="cat-cell"><span class="badge badge-primary">{{ q.subjectName }}</span><div class="cat-sub">{{ q.chapterName }} / {{ q.kpName }}</div></div></td>
                <td><div class="flex gap-8 wrap"><span class="badge" :class="typeBadgeClass(q.questionType)">{{ typeLabel(q.questionType) }}</span><span class="badge" :class="difficultyClass(q.difficulty)">{{ difficultyLabel(q.difficulty) }}</span></div></td>
                <td><span class="badge" :class="q.status === 1 ? 'badge-green' : 'badge-red'">{{ q.status === 1 ? '已上架' : '已下架' }}</span></td>
                <td class="muted">{{ formatDateTime(q.updateTime) }}</td>
                <td>
                  <div class="row-actions">
                    <button class="btn btn-sm btn-outline" @click="openEdit(q)"><SquarePen :size="13" /> 编辑</button>
                    <button v-if="q.status === 1" class="btn btn-sm btn-danger" @click="offlineTarget = q"><Trash2 :size="13" /> 下架</button>
                    <button v-else class="btn btn-sm btn-success" @click="toggleOnline(q)">上架</button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-if="pages > 1" class="pagination">
          <span>第 {{ page }} / {{ pages }} 页</span>
          <button class="btn btn-sm btn-outline" :disabled="page <= 1" @click="goPage(page - 1)">上一页</button>
          <button class="btn btn-sm btn-outline" :disabled="page >= pages" @click="goPage(page + 1)">下一页</button>
        </div>
      </template>
      <div v-else class="empty"><LibraryBig :size="32" /><strong>没有符合条件的题目</strong><span>调整筛选条件，或点击右上角新增题目</span></div>
    </div>

    <Modal v-model="dialogOpen" :title="editingId ? '编辑题目' : '新增题目'" width="760px">
      <div class="edit-form">
        <div class="form-grid three">
          <div class="field"><label>科目</label><select v-model="form.subjectId" class="select" @change="onSubjectChange"><option value="">请选择科目</option><option v-for="s in meta" :key="s.id" :value="s.id">{{ s.name }}</option></select></div>
          <div class="field"><label>章节</label><select v-model="form.chapterId" class="select" :disabled="!form.subjectId" @change="onChapterChange"><option value="">请选择章节</option><option v-for="c in formChapters" :key="c.id" :value="c.id">{{ c.name }}</option></select></div>
          <div class="field"><label>知识点</label><select v-model="form.kpId" class="select" :disabled="!form.chapterId"><option value="">请选择知识点</option><option v-for="k in formKps" :key="k.id" :value="k.id">{{ k.name }}</option></select></div>
        </div>
        <div class="form-grid three">
          <div class="field"><label>题型</label><select v-model.number="form.questionType" class="select" @change="onTypeChange"><option :value="1">单选题</option><option :value="2">多选题</option><option :value="3">判断题</option><option :value="4">填空题</option></select></div>
          <div class="field"><label>难度</label><select v-model.number="form.difficulty" class="select"><option v-for="d in 5" :key="d" :value="d">{{ d }} 级</option></select></div>
          <div class="field"><label>状态</label><select v-model.number="form.status" class="select"><option :value="1">上架（可练习）</option><option :value="0">下架（仅后台可见）</option></select></div>
        </div>
        <div class="field"><label>题干</label><textarea v-model="form.stem" class="textarea" rows="3" maxlength="2000" placeholder="请输入题干内容，支持换行"></textarea></div>
        <div v-if="isChoice" class="field">
          <label>选项与正确答案</label>
          <div class="options-edit">
            <div v-for="(opt, i) in form.options" :key="i" class="opt-edit-row">
              <button type="button" class="opt-key-btn" :class="{ picked: form.answer.toUpperCase().includes(opt.key) }" @click="form.answer = form.questionType === 2 ? (form.answer.includes(opt.key) ? form.answer.replace(opt.key, '') : form.answer + opt.key) : opt.key">{{ opt.key }}</button>
              <input v-model="opt.text" class="input" :placeholder="`选项 ${opt.key} 内容`" />
              <button type="button" class="btn btn-sm btn-ghost" @click="removeOption(i)"><Trash2 :size="14" /></button>
            </div>
          </div>
          <div class="opt-foot">
            <button type="button" class="btn btn-sm btn-outline" @click="addOption"><Plus :size="13" /> 添加选项</button>
            <div class="answer-line"><span>正确答案：</span><input v-model="form.answer" class="input" style="width: 120px" :maxlength="form.questionType === 2 ? 8 : 1" :placeholder="form.questionType === 2 ? '如 ABD' : '如 A'" @input="form.answer = form.answer.toUpperCase().replace(/[^A-H]/g, '')" /><span class="muted">{{ form.questionType === 2 ? '多选可点选多个字母' : '单选点击选项字母可快速设置' }}</span></div>
          </div>
        </div>
        <div v-else-if="isJudge" class="field">
          <label>正确答案</label>
          <div class="seg-tabs"><button type="button" :class="{ active: form.answer === 'A' }" @click="form.answer = 'A'">A · 正确</button><button type="button" :class="{ active: form.answer === 'B' }" @click="form.answer = 'B'">B · 错误</button></div>
        </div>
        <div class="field">
          <label>参考答案<template v-if="form.questionType === 4">（多个可接受答案用 | 分隔）</template></label>
          <input v-if="!isChoice && !isJudge" v-model="form.answer" class="input" placeholder="填空题答案，多个答案用 | 分隔" />
          <p v-else class="form-hint">正确答案已在选项区域设置：<b>{{ form.answer || '未设置' }}</b></p>
        </div>
        <div class="field"><label>题目解析</label><textarea v-model="form.analysis" class="textarea" rows="3" placeholder="解析将展示在答题反馈与错题本中"></textarea></div>
        <div class="form-grid">
          <div class="field"><label>标签（逗号分隔）</label><input v-model="form.tagsText" class="input" placeholder="如：时态，过去完成时" /></div>
          <div class="field"><label>题目来源</label><input v-model="form.source" class="input" maxlength="200" placeholder="如：2025 年专升本真题改编" /></div>
        </div>
      </div>
      <template #footer>
        <button class="btn btn-ghost" @click="dialogOpen = false">取消</button>
        <button class="btn btn-primary" :disabled="saving" @click="saveQuestion">{{ saving ? '保存中…' : editingId ? '保存修改' : '创建题目' }}</button>
      </template>
    </Modal>

    <Modal v-model="importOpen" title="批量导入题目（JSON）" width="720px">
      <div class="import-body">
        <div class="import-tip"><FileText :size="16" />请粘贴题目对象数组（JSON Array），字段与「新增题目」一致：subjectId、chapterId、kpId 需与系统内科目/章节/知识点 ID 对应。</div>
        <textarea v-model="importText" class="textarea code-area" rows="13" spellcheck="false" placeholder='[{"subjectId":"1","chapterId":"101","kpId":"1101","questionType":1,"difficulty":2,"stem":"...","options":[{"key":"A","text":"..."}],"answer":"A","analysis":"...","tags":[],"source":"...","status":1}]'></textarea>
        <div class="flex gap-8 wrap"><button type="button" class="btn btn-sm btn-outline" @click="importText = sampleJson"><FileText :size="13" /> 填入示例数据</button><span class="muted" style="font-size: 12px">题型 1单选 2多选 3判断 4填空；tags/source/status 可选</span></div>
        <div v-if="importResult" class="import-result">
          <div class="ir-head"><span class="badge badge-green">成功 {{ importResult.imported }} 条</span><span class="badge" :class="importResult.skipped ? 'badge-red' : ''">失败 {{ importResult.skipped }} 条</span></div>
          <div v-if="importResult.errors.length" class="ir-errors"><div v-for="(err, i) in importResult.errors" :key="i" class="ir-error"><CircleAlert :size="13" /> {{ err }}</div></div>
        </div>
      </div>
      <template #footer>
        <button class="btn btn-ghost" @click="importOpen = false">关闭</button>
        <button class="btn btn-primary" :disabled="importing" @click="submitImport">{{ importing ? '导入中…' : '开始导入' }}</button>
      </template>
    </Modal>

    <Modal :model-value="!!offlineTarget" title="下架题目？" width="420px" @update:model-value="offlineTarget = null">
      <p class="muted">下架后该题不再出现在练习与组卷中，历史答题记录保留，可随时重新上架。</p>
      <template #footer><button class="btn btn-ghost" @click="offlineTarget = null">取消</button><button class="btn btn-danger" @click="confirmOffline">确认下架</button></template>
    </Modal>
  </div>
</template>

<style scoped>
.filter-card { padding: 16px 20px; }
.filter-row { display: flex; gap: 10px; flex-wrap: wrap; align-items: center; }
.search-box { position: relative; flex: 1; min-width: 200px; }
.search-box > svg { position: absolute; left: 11px; top: 50%; transform: translateY(-50%); color: var(--text-3); }
.search-box .input { padding-left: 34px; }
.stem-cell { font-size: 13.5px; line-height: 1.6; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.stem-sub { font-size: 12px; color: var(--text-3); margin-top: 4px; }
.cat-cell { display: flex; flex-direction: column; gap: 4px; align-items: flex-start; }
.cat-sub { font-size: 12px; color: var(--text-3); }
.row-actions { display: flex; gap: 6px; justify-content: flex-end; flex-wrap: wrap; }
.edit-form { display: flex; flex-direction: column; gap: 15px; }
.form-grid.three { grid-template-columns: repeat(3, minmax(0, 1fr)); }
.options-edit { display: flex; flex-direction: column; gap: 8px; }
.opt-edit-row { display: flex; gap: 8px; align-items: center; }
.opt-key-btn { width: 34px; height: 34px; border-radius: 9px; border: 1.5px solid var(--border); background: #fff; color: var(--text-2); font-weight: 700; cursor: pointer; flex-shrink: 0; }
.opt-key-btn.picked { background: var(--brand-600); border-color: var(--brand-600); color: #fff; }
.opt-foot { display: flex; justify-content: space-between; align-items: center; gap: 10px; flex-wrap: wrap; }
.answer-line { display: flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); flex-wrap: wrap; }
.form-hint { font-size: 13px; color: var(--text-2); background: #f7fafd; border: 1px dashed var(--border); border-radius: 9px; padding: 9px 12px; }
.import-body { display: flex; flex-direction: column; gap: 12px; }
.import-tip { display: flex; gap: 8px; background: #eef5fb; color: #5b21b6; font-size: 12.5px; padding: 10px 12px; border-radius: 10px; line-height: 1.6; }
.code-area { font-family: Consolas, 'Courier New', monospace; font-size: 12.5px; }
.import-result { border: 1px solid var(--border); border-radius: 11px; padding: 12px; background: #f8fbfd; display: flex; flex-direction: column; gap: 8px; }
.ir-head { display: flex; gap: 8px; }
.ir-errors { display: flex; flex-direction: column; gap: 5px; max-height: 140px; overflow-y: auto; }
.ir-error { display: flex; gap: 6px; font-size: 12.5px; color: #9e2a22; align-items: flex-start; }
@media (max-width: 720px) { .form-grid.three { grid-template-columns: 1fr; } }
</style>
