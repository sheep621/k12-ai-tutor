/**
 * 动画讲解 API
 */
import request from './request'

/** 生成动画脚本 {userId,topic,stage,subject} → {resourceId,title,concept,builtinKey,steps}(subject 可选学科) */
export const generateAnimation = (data) => request.post('/animation/generate', data)
