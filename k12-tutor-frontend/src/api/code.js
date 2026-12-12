/**
 * 在线编程 API
 */
import request from './request'

/** 运行代码 {language,code,stdin} → {stdout,stderr,exitCode,timeMs} */
export const runCode = (data) => request.post('/code/run', data)

/** 批量运行同一份代码的测试用例；后端只执行一次内容安全审核。 */
export const runCodeTests = (data) => request.post('/code/run-tests', data)

/** 代码模板列表(params 可含 subject 学科, 主要服务信息科技/数学/跨学科) → [{templateId,title,language,code,desc}] */
export const getCodeTemplates = (params) => request.get('/code/templates', { params })
