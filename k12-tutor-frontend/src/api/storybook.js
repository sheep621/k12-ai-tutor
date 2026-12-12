/**
 * 绘本生成 API
 */
import request from './request'

/** 生成绘本 {userId,topic,stage,subject} → {resourceId,title,pages:[{pageNo,text,emoji,sceneDesc,bgColor}]}(subject 可选学科) */
export const generateStorybook = (data) => request.post('/storybook/generate', data)
