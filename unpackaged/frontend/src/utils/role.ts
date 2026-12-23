export type Role = 'student' | 'teacher' | 'admin'

export function roleHome(role?: string | null): string {
  if (role === 'teacher') return '/teacher'
  if (role === 'admin') return '/admin'
  return '/'
}

export function roleLabel(role?: string | null): string {
  if (role === 'teacher') return '教师'
  if (role === 'admin') return '管理员'
  return '学生'
}

export function roleHomeLabel(role?: string | null): string {
  if (role === 'teacher') return '教师端'
  if (role === 'admin') return '管理员端'
  return '学生端'
}
