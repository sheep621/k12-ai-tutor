/**
 * 学习路径 API: 生成 / 当前路径 / 更新进度
 */
import request from './request'

/** 生成学习路径 {userId,stage,subject,goal} → {pathId,goal,subject,nodes}(subject 可选学科) */
export const generatePath = (data) => request.post('/path/generate', data)

/** 当前学习路径 → {pathId,goal,subject,nodes} | null */
export const getCurrentPath = (userId, subject, stage) => request.get('/path/current', { params: { userId, subject, stage } })

/** 更新节点进度 {userId,nodeId,status} status: pending|doing|done */
export const updatePathProgress = (data) => request.put('/path/progress', data)
