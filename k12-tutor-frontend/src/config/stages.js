/**
 * 学段常量配置(全局统一)
 */
export const STAGES = [
  { value: 1, label: '小学低年级', emoji: '🧸', desc: '1-3年级 · 听故事玩游戏学AI' },
  { value: 2, label: '小学高年级', emoji: '🎒', desc: '4-6年级 · 闯关探索AI世界' },
  { value: 3, label: '初中', emoji: '📚', desc: '概念拆解 · 分步引导' },
  { value: 4, label: '高中', emoji: '🎓', desc: '专题学习 · 错题复盘 · 冲刺' }
]

/** 模块名(学习时长埋点用) */
export const MODULES = {
  chat: '智能对话',
  storybook: '互动绘本',
  animation: '动画讲解',
  quiz: '游戏测验',
  code: '在线编程',
  resource: '资源中心'
}
