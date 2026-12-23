import { reactive } from 'vue'

export interface ToastItem {
  id: number
  type: 'success' | 'error' | 'info'
  message: string
}

const toasts = reactive<ToastItem[]>([])
let seed = 0

function push(type: ToastItem['type'], message: string) {
  const id = ++seed
  toasts.push({ id, type, message })
  window.setTimeout(() => {
    const index = toasts.findIndex((t) => t.id === id)
    if (index >= 0) toasts.splice(index, 1)
  }, 3200)
}

export function useToast() {
  return {
    toasts,
    success: (message: string) => push('success', message),
    error: (message: string) => push('error', message),
    info: (message: string) => push('info', message),
    remove: (id: number) => {
      const index = toasts.findIndex((t) => t.id === id)
      if (index >= 0) toasts.splice(index, 1)
    },
  }
}
