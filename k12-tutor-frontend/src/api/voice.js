/**
 * 语音语义清洗 API
 */
import request from './request'

/** 语音识别文本清洗 {userId,rawText} → {cleanText,intent,promptHint} */
export const cleanVoice = (data) => request.post('/voice/clean', data)
