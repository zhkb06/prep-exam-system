<script setup lang="ts">
import { CircleCheck, CircleAlert, Info, X } from 'lucide-vue-next'
import { useToast } from '@/composables/useToast'

const { toasts, remove } = useToast()
</script>

<template>
  <Teleport to="body">
    <div class="toast-host">
      <TransitionGroup name="toast">
        <div v-for="t in toasts" :key="t.id" class="toast" :class="`toast-${t.type}`">
          <CircleCheck v-if="t.type === 'success'" :size="18" />
          <CircleAlert v-else-if="t.type === 'error'" :size="18" />
          <Info v-else :size="18" />
          <span class="toast-text">{{ t.message }}</span>
          <button class="toast-close" type="button" @click="remove(t.id)">
            <X :size="14" />
          </button>
        </div>
      </TransitionGroup>
    </div>
  </Teleport>
</template>

<style scoped>
.toast-host {
  position: fixed;
  top: 20px;
  left: 50%;
  transform: translateX(-50%);
  z-index: 2000;
  display: flex;
  flex-direction: column;
  gap: 10px;
  align-items: center;
  pointer-events: none;
}
.toast {
  pointer-events: auto;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 11px 14px;
  border-radius: 12px;
  background: #fff;
  border: 1px solid var(--border);
  box-shadow: 0 12px 32px rgba(15, 23, 42, 0.14);
  font-size: 14px;
  color: var(--text-1);
  max-width: 480px;
}
.toast-success { border-color: #d8f1e6; background: #f0fdf4; color: #166534; }
.toast-error { border-color: #f5c9c2; background: #fdf0ee; color: #991b1b; }
.toast-info { border-color: #b8d8f0; background: #eef5fb; color: #3730a3; }
.toast-text { line-height: 1.4; }
.toast-close {
  background: transparent;
  border: none;
  color: inherit;
  opacity: 0.6;
  cursor: pointer;
  display: inline-flex;
  padding: 2px;
}
.toast-close:hover { opacity: 1; }
.toast-enter-active, .toast-leave-active { transition: all 0.25s ease; }
.toast-enter-from, .toast-leave-to { opacity: 0; transform: translateY(-10px); }
</style>
