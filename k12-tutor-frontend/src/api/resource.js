/**
 * 多模态资源 API: 列表 / 生成 / 上传 / 详情
 */
import request from './request'

/** 资源列表(params 可含 subject 学科筛选, 空=全部) → [{resourceId,title,type,topic,stage,subject,source,url,coverEmoji,createdAt}] */
export const listResources = (params) => request.get('/resource/list', { params })

/** AI 生成资源 {userId,stage,subject,topic,type} → {resourceId,title,type,content} */
export const generateResource = (data) => request.post('/resource/generate', data)

/** 上传资源 (multipart: file,userId,title,type,topic,stage,subject) → {resourceId,url} */
export const uploadResource = (formData) => request.post('/resource/upload', formData, {
  headers: { 'Content-Type': 'multipart/form-data' }
})

/** 资源详情 → {resourceId,title,type,content,url,...} */
export const getResourceDetail = (resourceId) => request.get('/resource/detail', { params: { resourceId } })

/** 获取当前用户最新资源策划方案 */
export const getCurrentResourcePlan = () => request.get('/resource/plan/current')

/** 生成资源策划方案 */
export const generateResourcePlan = (data = {}) => request.post('/resource/plan/generate', data)

/** 确认资源策划方案，并触发资源生成 */
export const confirmResourcePlan = (planId) => request.post(`/resource/plan/${planId}/confirm`)
