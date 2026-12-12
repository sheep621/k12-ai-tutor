/**
 * 效果评估 API
 */
import request from './request'

/** 运行评估 {userId} → {evaluationId,report,suggestions,createdAt} */
export const runEvaluation = (data) => request.post('/evaluation/run', data)

/** 临时评估 {userId,mode,subject} → {evaluationId:null,report,suggestions,createdAt}; 不落库、不更新画像 */
export const previewEvaluation = (data) => request.post('/evaluation/preview', data)

/** 错题分析后独立调用习题智能体生成新练习。 */
export const generateWrongPractice = (data) => request.post('/evaluation/wrong-practice', data)

/** 评估历史 → [{evaluationId,report,createdAt}] */
export const listEvaluations = (userId, subject) => request.get('/evaluation/list', { params: { userId, subject } })
