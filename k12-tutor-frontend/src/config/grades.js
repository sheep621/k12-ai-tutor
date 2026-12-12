/** Registration grade and textbook options shared by register/login flows. */
export const GRADE_OPTIONS = [
  { value: 1, label: '一年级' }, { value: 2, label: '二年级' }, { value: 3, label: '三年级' },
  { value: 4, label: '四年级' }, { value: 5, label: '五年级' }, { value: 6, label: '六年级' },
  { value: 7, label: '七年级' }, { value: 8, label: '八年级' }, { value: 9, label: '九年级' },
  { value: 10, label: '高一年级' }, { value: 11, label: '高二年级' }, { value: 12, label: '高三年级' }
]

export const TEXTBOOK_OPTIONS = [
  { value: '人教版教材', label: '人教版教材' },
  { value: '浙教版教材', label: '浙教版教材' },
  { value: '苏科版教材', label: '苏科版教材' }
]

export function stageFromGrade(grade) {
  const value = Number(grade)
  if (value <= 3) return 1
  if (value <= 6) return 2
  if (value <= 9) return 3
  return 4
}

export function gradeLabel(grade) {
  return GRADE_OPTIONS.find(item => item.value === Number(grade))?.label || '未设置年级'
}
