/**
 * 知识库 API
 */
import request from './request'

/** 章节列表按学段、学科、注册教材和年级精确筛选。 */
export const getChapters = (stage, subject, textbook, grade) => request.get('/knowledge/chapters', {
  params: { stage, subject, textbook, grade }
})
