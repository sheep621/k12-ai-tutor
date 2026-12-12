/**
 * 用户模块 API: 注册 / 登录 / 切换学段 / 用户信息
 */
import request from './request'

/** 注册 {username,password,nickname,grade,textbook} → {userId} */
export const register = (data) => request.post('/user/register', data)

/** 登录 {username,password} → {userId,username,nickname,stage,grade,textbook,token} */
export const login = (data) => request.post('/user/login', data)

/** 切换学段 {userId,stage} → true */
export const updateStage = (data) => request.put('/user/stage', data)

/** 更新年级，后端会同步重新计算所属学段。 */
export const updateGrade = (data) => request.put('/user/grade', data)

/** 更新个人年级和教材版本。 */
export const updatePersonalInfo = (data) => request.put('/user/profile', data)

/** 用户信息 → {userId,username,nickname,stage,avatar,points,level} */
export const getUserInfo = (userId) => request.get('/user/info', { params: { userId } })

/** 初中首页积分排名；keyword 用于按用户名检索可添加用户。 */
export const getPointsRanking = (userId, keyword = '') =>
  request.get('/user/points-ranking', { params: { userId, keyword: keyword || undefined } })
