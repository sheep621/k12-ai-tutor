/**
 * Axios 请求统一封装
 * - baseURL=/api (vite 代理到 8080)
 * - 响应拦截器解包后端统一格式 R{code,msg,data}: code=0 返回 data, 否则 ElMessage 报错
 * - 请求拦截器自动附带 token
 * - 超时放宽到 3 分钟(智能体生成类接口较慢)
 */
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { isWorkflowSubjectAvailable } from '@/config/subjects'

const request = axios.create({
  baseURL: '/api',
  timeout: 3 * 60 * 1000,
  headers: { 'Content-Type': 'application/json;charset=utf-8' }
})

let logoutInProgress = false
let authenticatedRequestController = new AbortController()

if (typeof window !== 'undefined') {
  window.addEventListener('k12-logout-start', () => {
    logoutInProgress = true
    authenticatedRequestController.abort()
    authenticatedRequestController = new AbortController()
  })
  window.addEventListener('k12-login-complete', () => {
    logoutInProgress = false
  })
}

function isPublicAuthRequest(url) {
  const value = String(url || '')
  return value.includes('/user/login') || value.includes('/user/register')
}

function silentLogoutCancel(config) {
  const error = new axios.CanceledError('退出登录中')
  error.silent = true
  error.config = config
  return error
}

// 退出时页面很快会卸载，让被取消的轮询停在请求层，避免进入业务 catch 或产生未处理异常。
function stopLogoutRequest() {
  return new Promise(() => {})
}

// 切换到未开放科目后，旧科目的异步审核请求可能才返回 503。
// 这类过期响应不应覆盖当前页面，也不应再次弹出内容审核服务提示。
function shouldSuppressUnavailableSafetyMessage(message) {
  if (!String(message || '').includes('内容审核服务暂不可用')) return false
  try {
    const user = JSON.parse(sessionStorage.getItem('k12_user') || '{}')
    return [3, 4].includes(Number(user.stage)) && !isWorkflowSubjectAvailable(user.stage, user.currentSubject)
  } catch (e) {
    return false
  }
}

// 请求拦截器: 附加 token
request.interceptors.request.use((config) => {
  let user = null
  try {
    const raw = sessionStorage.getItem('k12_user')
    if (raw) {
      user = JSON.parse(raw)
      if (user.token) config.headers['Authorization'] = `Bearer ${user.token}`
    }
  } catch (e) { /* 忽略 */ }
  if (!isPublicAuthRequest(config.url)) {
    if (logoutInProgress || !user?.userId) return Promise.reject(silentLogoutCancel(config))
    if (!config.signal) config.signal = authenticatedRequestController.signal
  }
  return config
}, (error) => Promise.reject(error))

// 响应拦截器: 解包 {code,msg,data}
request.interceptors.response.use((response) => {
  const res = response.data
  if (res && typeof res === 'object' && 'code' in res) {
    if (res.code === 0) return res.data
    if (!shouldSuppressUnavailableSafetyMessage(res.msg)) ElMessage.error(res.msg || '请求失败')
    return Promise.reject(new Error(res.msg || '请求失败'))
  }
  // 非标准包装(如文件流)直接返回
  return res
}, (error) => {
  if ((axios.isCancel(error) || error?.silent) && logoutInProgress) return stopLogoutRequest()
  if (axios.isCancel(error) || error?.silent) return Promise.reject(error)
  let msg = '网络异常, 请稍后再试'
  if (error.response) msg = `请求失败 (${error.response.status})`
  else if (error.code === 'ECONNABORTED') msg = '请求超时, 请稍后重试'
  ElMessage.error(msg)
  return Promise.reject(error)
})

export default request
