/**
 * 学习记录与统计 API
 */
import request from './request'

/** 上报学习时长 {userId,module,seconds} → true */
export const recordStudy = (data) => request.post('/study/record', data)

/** 学习统计 → {totalSeconds,todaySeconds,daily,moduleStats,quizStats,points,level} */
export const getStudySummary = (userId, subject) => request.get('/study/summary', { params: { userId, subject } })
