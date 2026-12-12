/**
 * 学科常量配置(全局统一, 与 docs/API接口契约.md 0.1 节保持一致)
 * - SUBJECT_META: 每个学科的 emoji 与低龄友好色
 * - STAGE_SUBJECTS: 按学段的学科清单
 * - getSubjects(stage): 取指定学段的学科对象数组 [{name,emoji,color}]
 * - getSubjectMeta(name): 取单个学科的元信息(未知学科给通用兜底)
 * - SUBJECT_TOPIC_EXAMPLES: 各学科的主题示例(生成页 placeholder 用)
 */

/** 学科元信息: emoji 徽标 + 低龄友好色(用于圆形按钮/徽标底色) */
export const SUBJECT_META = {
  '人工智能通识': { emoji: '🤖', color: '#26a69a' },
  '语文': { emoji: '📖', color: '#ef6c5b' },
  '数学': { emoji: '🔢', color: '#43a047' },
  '英语': { emoji: '🔤', color: '#8e5cc7' },
  '信息科技': { emoji: '💻', color: '#536dba' }
}

/** 按学段的学科清单(stage1/2 小学, stage3 初中, stage4 高中) */
export const STAGE_SUBJECTS = {
  1: ['人工智能通识', '信息科技', '语文', '数学', '英语'],
  2: ['人工智能通识', '信息科技', '语文', '数学', '英语'],
  3: ['人工智能通识', '信息科技', '语文', '数学', '英语'],
  4: ['人工智能通识', '信息科技', '语文', '数学', '英语']
}

/** 已建设完整学习工作流的学科。 */
export const STAGE4_AVAILABLE_SUBJECTS = [...STAGE_SUBJECTS[4]]
export const STAGE3_AVAILABLE_SUBJECTS = [...STAGE_SUBJECTS[3]]

/**
 * 将旧会话和历史数据中的学科别名统一为前端、后端共同使用的名称。
 * 例如早期数据中的“信息技术”仍应进入“信息科技”工作流。
 */
export function normalizeSubjectName(subject) {
  const name = String(subject || '').trim()
  if (name === '信息技术') return '信息科技'
  return name
}

/** 判断该学段、该学科是否已经开放完整的画像与资源生成工作流。 */
export function isWorkflowSubjectAvailable(stage, subject) {
  const name = normalizeSubjectName(subject)
  if (Number(stage) === 3) return STAGE3_AVAILABLE_SUBJECTS.includes(name)
  if (Number(stage) === 4) return STAGE4_AVAILABLE_SUBJECTS.includes(name)
  return true
}

/** 默认学科(与后端缺省值一致, 保证旧数据兼容) */
export const DEFAULT_SUBJECT = '人工智能通识'

/**
 * 取指定学段的学科对象数组
 * @param {number} stage 学段 1-4
 * @returns {Array<{name:string,emoji:string,color:string}>}
 */
export function getSubjects(stage) {
  const names = STAGE_SUBJECTS[Number(stage)] || STAGE_SUBJECTS[1]
  return names.map(name => ({
    name,
    ...SUBJECT_META[name],
    available: isWorkflowSubjectAvailable(stage, name)
  }))
}

/**
 * 取单个学科的元信息, 未知学科返回通用兜底
 * @param {string} name 学科名
 */
export function getSubjectMeta(name) {
  return SUBJECT_META[name] || { emoji: '📚', color: '#90a4ae' }
}

/** 各学科主题示例(Quiz/Storybook/Animation 输入框 placeholder 用, 缺省用通用文案) */
export const SUBJECT_TOPIC_EXAMPLES = {
  '人工智能通识': '生活中的人工智能',
  '语文': '静夜思',
  '数学': '分数比大小',
  '英语': '现在进行时',
  '信息科技': '算法与程序设计'
}

/**
 * 生成带学科示例的 placeholder 文案
 * @param {string} subject 学科名
 * @param {string} fallback 无示例时的通用文案
 */
export function topicPlaceholder(subject, fallback = '输入你想学的主题') {
  const ex = SUBJECT_TOPIC_EXAMPLES[subject]
  return ex ? `如：${ex}` : fallback
}
