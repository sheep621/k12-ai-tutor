export const PROFILE_DIMENSION_ORDER = [
  { name: '知识掌握', aliases: ['知识掌握', '知识掌握度', '学科基础'] },
  { name: '学习投入', aliases: ['学习投入', '学习专注', '专注度'] },
  { name: '学习兴趣', aliases: ['学习兴趣', '探索兴趣', '兴趣'] },
  { name: '纠错反思', aliases: ['纠错反思', '反思能力', '复盘能力'] },
  { name: '实践应用', aliases: ['实践应用', '动手实践', '应用能力'] },
  { name: '学习习惯', aliases: ['学习习惯', '自主学习', '计划执行'] }
]

export function normalizeProfileDimensions(dimensions = []) {
  const source = Array.isArray(dimensions) ? dimensions : []
  return PROFILE_DIMENSION_ORDER.map(dimension => {
    const item = source.find(candidate => dimension.aliases.includes(candidate?.name))
    return {
      name: dimension.name,
      score: item ? Math.max(0, Math.min(100, Number(item.score) || 0)) : 0,
      comment: item?.comment || '待下一次画像评估补充。'
    }
  })
}
