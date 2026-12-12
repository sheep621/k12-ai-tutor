/**
 * 学生画像 API
 */
import request from './request'

/** 获取画像 → {userId,dimensions:[{name,score,comment}],summary,interests,updatedAt} */
export const getProfile = (userId, subject) => request.get('/profile/get', { params: { userId, subject } })

/** 重算画像 {userId} → 同上 */
export const refreshProfile = (data) => request.post('/profile/refresh', data)
