/**
 * 用户全局状态 (Pinia store)
 * - 保存 {userId,nickname,stage,grade,textbook,points,level,token,currentSubject}
 * - sessionStorage 保存登录会话, 刷新页面不丢失, 关闭浏览器后要求重新登录
 * - setStage 切换学段后立即影响全局主题与首页路由
 * - setSubject 切换当前学科(全学科陪学), 全局生效并持久化到当前会话
 */
import { defineStore } from 'pinia'
import { STAGE_SUBJECTS, DEFAULT_SUBJECT, normalizeSubjectName } from '@/config/subjects'

const STORAGE_KEY = 'k12_user'

/** 从当前浏览器标签页的会话存储读取用户信息。 */
function loadUser() {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (raw) {
      const u = JSON.parse(raw)
      // 兼容旧数据: 无 currentSubject 时补默认学科
      if (!u.currentSubject) u.currentSubject = DEFAULT_SUBJECT
      else u.currentSubject = normalizeSubjectName(u.currentSubject)
      const stageSubjects = STAGE_SUBJECTS[Number(u.stage)] || []
      if (!stageSubjects.includes(u.currentSubject)) u.currentSubject = DEFAULT_SUBJECT
      if (!u.textbook) u.textbook = '人教版教材'
      if (!u.grade) u.grade = u.stage === 1 ? 1 : u.stage === 2 ? 4 : u.stage === 4 ? 10 : 7
      return u
    }
  } catch (e) { /* 解析失败则忽略, 视为未登录 */ }
  // 清理旧版本留下的 localStorage 登录态，避免浏览器恢复旧页面时重新登录失效。
  try { localStorage.removeItem(STORAGE_KEY) } catch (e) { /* 忽略 */ }
  return { userId: null, username: '', nickname: '', stage: 1, grade: 1, textbook: '人教版教材', points: 0, level: 1, token: '', currentSubject: DEFAULT_SUBJECT }
}

export const useUserStore = defineStore('user', {
  state: () => loadUser(),
  getters: {
    /** 是否已登录 */
    isLogin: (s) => !!s.userId,
    /** 是否低学段(小学, 使用儿童布局) */
    isKids: (s) => s.stage === 1 || s.stage === 2
  },
  actions: {
    /** 保存到当前标签页会话；业务学习数据仍由后端数据库保存。 */
    persist() {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify({
        userId: this.userId, username: this.username, nickname: this.nickname,
        stage: this.stage, grade: this.grade, textbook: this.textbook,
        points: this.points, level: this.level, token: this.token,
        currentSubject: this.currentSubject
      }))
    },
    /** 登录成功后写入用户信息 */
    setUser(info) {
      if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('k12-login-complete'))
      Object.assign(this, info)
      const requestedSubject = normalizeSubjectName(info?.currentSubject)
      this.currentSubject = requestedSubject && (STAGE_SUBJECTS[this.stage] || []).includes(requestedSubject)
        ? requestedSubject
        : DEFAULT_SUBJECT
      this.persist()
    },
    /** 切换学段(触发主题与布局切换); 若当前学科在新学段不开设则回退默认学科 */
    setStage(stage) {
      this.stage = Number(stage)
      this.grade = this.stage === 1 ? 1 : this.stage === 2 ? 4 : this.stage === 4 ? 10 : 7
      const list = STAGE_SUBJECTS[this.stage] || []
      if (!list.includes(this.currentSubject)) this.currentSubject = DEFAULT_SUBJECT
      this.persist()
    },
    /** 根据个人信息页保存的年级同步登录会话。 */
    setGrade(grade, stage) {
      this.grade = Number(grade)
      this.stage = Number(stage || (this.grade <= 3 ? 1 : this.grade <= 6 ? 2 : this.grade <= 9 ? 3 : 4))
      const list = STAGE_SUBJECTS[this.stage] || []
      if (!list.includes(this.currentSubject)) this.currentSubject = DEFAULT_SUBJECT
      this.persist()
    },
    /** 切换当前学科(全局生效, 各生成/请求页读取此值作为 subject 参数) */
    setSubject(subject) {
      this.currentSubject = normalizeSubjectName(subject) || DEFAULT_SUBJECT
      this.persist()
    },
    /** 更新积分等级 */
    setPoints(points, level) {
      if (points != null) this.points = points
      if (level != null) this.level = level
      this.persist()
    },
    /** 退出登录 */
    logout() {
      // 先通知请求层终止页面轮询，避免清空 userId 后旧页面继续请求受保护接口。
      if (typeof window !== 'undefined') window.dispatchEvent(new CustomEvent('k12-logout-start'))
      this.$patch({ userId: null, username: '', nickname: '', stage: 1, grade: 1, textbook: '人教版教材', points: 0, level: 1, token: '', currentSubject: DEFAULT_SUBJECT })
      sessionStorage.removeItem(STORAGE_KEY)
      // 同时清理旧版本可能留下的长期登录缓存。
      localStorage.removeItem(STORAGE_KEY)
    }
  }
})
