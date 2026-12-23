<script setup lang="ts">
import { computed } from 'vue'
import { Check, X, Star, Lightbulb } from 'lucide-vue-next'
import type { OptionItem } from '@/api/types'
import { answerDisplay, difficultyClass, difficultyLabel, toggleMulti, typeBadgeClass, typeLabel } from '@/utils/format'

export interface PanelQuestion {
  id?: string
  questionType: number
  difficulty: number
  stem: string
  options: OptionItem[]
  subjectName?: string
  kpName?: string
  tags?: string[]
  source?: string | null
  favorite?: boolean
}

const props = withDefaults(
  defineProps<{
    question: PanelQuestion
    modelValue: string
    submitted?: boolean
    correctAnswer?: string | null
    analysis?: string | null
    correct?: boolean | null
    showFavorite?: boolean
    disabled?: boolean
  }>(),
  { submitted: false, correctAnswer: null, analysis: null, correct: null, showFavorite: false, disabled: false },
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
  'toggle-favorite': []
}>()

const q = computed(() => props.question)

function isSelected(key: string): boolean {
  if (q.value.questionType === 2) return props.modelValue.includes(key)
  return props.modelValue === key
}

function choose(key: string) {
  if (props.submitted || props.disabled) return
  if (q.value.questionType === 2) {
    emit('update:modelValue', toggleMulti(props.modelValue, key))
  } else {
    emit('update:modelValue', key)
  }
}

function onFill(e: Event) {
  if (props.submitted || props.disabled) return
  emit('update:modelValue', (e.target as HTMLInputElement).value)
}

function optionClass(key: string) {
  const classes = ['option']
  const selected = isSelected(key)
  if (selected) classes.push('selected')
  const submitted = props.submitted
  if (submitted && props.correctAnswer) {
    const standard = props.correctAnswer.toUpperCase()
    const chosenCorrect = q.value.questionType === 2 ? standard.includes(key) : standard === key
    if (chosenCorrect) classes.push('is-correct')
    else if (selected) classes.push('is-wrong')
  }
  if (props.submitted || props.disabled) classes.push('locked')
  return classes
}

function optionIcon(key: string): 'correct' | 'wrong' | 'selected' | null {
  if (props.submitted && props.correctAnswer) {
    const standard = props.correctAnswer.toUpperCase()
    const chosenCorrect = q.value.questionType === 2 ? standard.includes(key) : standard === key
    if (chosenCorrect) return 'correct'
    if (isSelected(key)) return 'wrong'
    return null
  }
  return isSelected(key) ? 'selected' : null
}

const correctText = computed(() =>
  props.correctAnswer ? answerDisplay(q.value.questionType, props.correctAnswer) : '',
)
</script>

<template>
  <div class="qp">
    <div class="qp-meta">
      <span class="badge" :class="typeBadgeClass(q.questionType)">{{ typeLabel(q.questionType) }}</span>
      <span class="badge" :class="difficultyClass(q.difficulty)">{{ difficultyLabel(q.difficulty) }}</span>
      <span v-if="q.subjectName" class="badge">{{ q.subjectName }}</span>
      <span v-if="q.kpName" class="badge badge-primary">{{ q.kpName }}</span>
      <span v-for="tag in q.tags || []" :key="tag" class="badge">{{ tag }}</span>
      <span class="spacer"></span>
      <button
        v-if="showFavorite"
        type="button"
        class="fav-btn"
        :class="{ active: q.favorite }"
        :title="q.favorite ? '取消收藏' : '收藏本题'"
        @click="emit('toggle-favorite')"
      >
        <Star :size="17" :fill="q.favorite ? 'currentColor' : 'none'" />
        {{ q.favorite ? '已收藏' : '收藏' }}
      </button>
    </div>

    <div class="qp-stem">{{ q.stem }}</div>

    <div v-if="q.questionType === 4" class="fill-wrap">
      <input
        class="input fill-input"
        :value="modelValue"
        :disabled="submitted || disabled"
        placeholder="请输入你的答案"
        @input="onFill"
      />
      <div v-if="submitted && correctAnswer" class="fill-answer">
        参考答案：<strong>{{ correctText }}</strong>
      </div>
    </div>

    <div v-else class="options" :class="{ multi: q.questionType === 2 }">
      <button
        v-for="opt in q.options"
        :key="opt.key"
        type="button"
        :class="optionClass(opt.key)"
        :disabled="submitted || disabled"
        @click="choose(opt.key)"
      >
        <span class="opt-key">{{ opt.key }}</span>
        <span class="opt-text">{{ opt.text }}</span>
        <span class="opt-mark">
          <Check v-if="optionIcon(opt.key) === 'correct'" :size="17" />
          <X v-else-if="optionIcon(opt.key) === 'wrong'" :size="17" />
        </span>
      </button>
      <p v-if="q.questionType === 2 && !submitted" class="multi-tip">多选题：可选择多个选项，再次点击可取消</p>
    </div>

    <div v-if="submitted && (correct !== null || correctAnswer)" class="qp-feedback">
      <div v-if="correct !== null" class="fb-banner" :class="correct ? 'ok' : 'bad'">
        <span class="fb-icon">
          <Check v-if="correct" :size="16" />
          <X v-else :size="16" />
        </span>
        <strong>{{ correct ? '回答正确' : '回答错误' }}</strong>
        <span v-if="correctAnswer" class="fb-answer">
          正确答案：<b>{{ correctText }}</b>
          <template v-if="q.questionType !== 4 && modelValue">
            ｜你的答案：<b>{{ answerDisplay(q.questionType, modelValue) }}</b>
          </template>
        </span>
      </div>
      <div class="fb-analysis">
        <div class="fb-title"><Lightbulb :size="15" /> 题目解析</div>
        <p>{{ analysis || '暂无解析' }}</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.qp { display: flex; flex-direction: column; gap: 16px; }
.qp-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 7px; }
.fav-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  border: 1px solid var(--border);
  background: #fff;
  color: var(--text-2);
  font-size: 13px;
  padding: 5px 11px;
  border-radius: 999px;
  cursor: pointer;
  transition: all 0.16s;
}
.fav-btn:hover { border-color: #e8a33d; color: #b45309; }
.fav-btn.active { background: #fef6e7; border-color: #fcd34d; color: #b45309; }
.qp-stem {
  font-size: 17px;
  font-weight: 600;
  line-height: 1.75;
  white-space: pre-wrap;
  color: var(--text-1);
}
.options { display: flex; flex-direction: column; gap: 10px; }
.option {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  text-align: left;
  padding: 13px 15px;
  border: 1.5px solid var(--border);
  background: #fff;
  border-radius: 13px;
  cursor: pointer;
  transition: all 0.16s;
  font-size: 14.5px;
  color: var(--text-1);
}
.option:hover:not(.locked) { border-color: var(--brand-400); background: #fafaff; }
.option .opt-key {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: #f1f5f9;
  color: var(--text-2);
  font-weight: 650;
  font-size: 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: all 0.16s;
}
.option .opt-text { flex: 1; line-height: 1.55; }
.option .opt-mark { display: inline-flex; width: 22px; justify-content: center; flex-shrink: 0; }
.option.selected { border-color: var(--brand-500); background: #f5f6ff; box-shadow: 0 0 0 3px rgba(39, 119, 181, 0.1); }
.option.selected .opt-key { background: var(--brand-600); color: #fff; }
.option.multi .opt-key { border-radius: 7px; }
.option.is-correct { border-color: #3cb98f; background: #e9f7f1; box-shadow: none; }
.option.is-correct .opt-key { background: #149a72; color: #fff; }
.option.is-correct .opt-mark { color: #0f7b5a; }
.option.is-wrong { border-color: #e07a6e; background: #fdf0ee; box-shadow: none; }
.option.is-wrong .opt-key { background: #d14335; color: #fff; }
.option.is-wrong .opt-mark { color: #c2372c; }
.option.locked { cursor: default; }
.multi-tip { font-size: 12px; color: var(--text-3); padding-left: 2px; }
.fill-wrap { display: flex; flex-direction: column; gap: 10px; }
.fill-input { font-size: 15px; padding: 12px 14px; }
.fill-answer { font-size: 14px; color: #0c634a; }
.qp-feedback { display: flex; flex-direction: column; gap: 12px; }
.fb-banner {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-wrap: wrap;
  padding: 12px 14px;
  border-radius: 12px;
  font-size: 14px;
}
.fb-banner.ok { background: #e9f7f1; color: #065f46; border: 1px solid #b9e6d4; }
.fb-banner.bad { background: #fdf0ee; color: #991b1b; border: 1px solid #f5c9c2; }
.fb-icon { display: inline-flex; }
.fb-answer { font-weight: 400; opacity: 0.9; margin-left: 4px; }
.fb-analysis {
  background: #f7fafd;
  border: 1px solid #e8eaf6;
  border-radius: 13px;
  padding: 14px 16px;
}
.fb-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  font-size: 13.5px;
  color: var(--brand-700);
  margin-bottom: 6px;
}
.fb-analysis p { font-size: 14px; color: var(--text-2); line-height: 1.75; white-space: pre-wrap; }
</style>
