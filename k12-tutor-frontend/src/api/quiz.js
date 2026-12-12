/**
 * 游戏化测验 API: 出题 / 交卷 / 错题本
 */
import request from './request'

/** 生成测验 {userId,stage,subject,topic,count} → {quizId,title,questions}(subject 可选学科) */
export const generateQuiz = (data) => request.post('/quiz/generate', data)

/** 提交答案 {quizId,userId,answers} → {score,total,gainedPoints,results,encourage} */
export const submitQuiz = (data) => request.post('/quiz/submit', data)

/** 查询已生成测验，支持错题专项练习跳转后直接作答。 */
export const getQuiz = (quizId, userId) => request.get(`/quiz/${quizId}`, { params: { userId } })

/** 错题本 → [{questionId,question,rightAnswer,myAnswer,explain,topic,createdAt}] */
export const getWrongbook = (userId, subject) => request.get('/quiz/wrongbook', { params: { userId, subject } })
