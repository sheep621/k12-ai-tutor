/**
 * 对话模块 API: 会话管理 / 发送消息 / 主动引导
 */
import request from './request'

export const CHAT_UNAVAILABLE_REPLY = '当前问题未能给出答案，请补充更具体的问题，或者稍后重试。'

export function normalizeChatReply(...candidates) {
  const reply = candidates
    .map(value => String(value || '').trim())
    .find(Boolean)
  return reply || CHAT_UNAVAILABLE_REPLY
}

/** 新建会话 {userId,title} → {conversationId} */
export const createConversation = (data) => request.post('/chat/conversation', data)

/** 会话列表 → [{conversationId,title,updatedAt}] */
export const getConversations = (userId) => request.get('/chat/conversations', { params: { userId } })

/** 消息记录 → [{messageId,role,content,contentType,createdAt}] */
export const getMessages = (conversationId) => request.get('/chat/messages', { params: { conversationId } })

/** 发送消息 {userId,conversationId,content,inputType,subject} → {reply,suggestions,actions}(subject 可选, 当前学科上下文) */
export const sendMessage = (data) => request.post('/chat/send', data)

/**
 * 流式发送消息。服务端使用 NDJSON：start -> delta* -> done，错误则返回 error。
 * handlers: { onStart(), onDelta(text) }
 */
export async function sendMessageStream(data, handlers = {}) {
  const headers = { 'Content-Type': 'application/json;charset=utf-8' }
  try {
    const user = JSON.parse(sessionStorage.getItem('k12_user') || '{}')
    if (user.token) headers.Authorization = `Bearer ${user.token}`
  } catch (e) { /* 保持匿名请求 */ }

  const response = await fetch('/api/chat/send/stream', {
    method: 'POST',
    headers,
    body: JSON.stringify(data),
    signal: handlers.signal
  })
  if (!response.ok || !response.body) {
    throw new Error(`智能体流式请求失败 (${response.status})`)
  }
  const contentType = String(response.headers.get('content-type') || '').toLowerCase()
  if (!contentType.includes('application/x-ndjson')) {
    const bodyText = await response.text()
    try {
      const payload = JSON.parse(bodyText)
      throw new Error(payload?.message || payload?.msg || payload?.error || '智能体流式接口返回格式错误')
    } catch (error) {
      if (error instanceof SyntaxError) throw new Error('智能体流式接口返回格式错误')
      throw error
    }
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  let result = null

  const handleLine = (line) => {
    const text = line.trim()
    if (!text) return
    const event = JSON.parse(text)
    if (event.type === 'start') handlers.onStart?.()
    else if (event.type === 'delta') handlers.onDelta?.(String(event.content || ''))
    else if (event.type === 'done') result = event.data || {}
    else if (event.type === 'error') throw new Error(event.message || '智能体回复失败，请稍后重试')
  }

  while (true) {
    const { value, done } = await reader.read()
    buffer += decoder.decode(value || new Uint8Array(), { stream: !done })
    const lines = buffer.split('\n')
    buffer = lines.pop() || ''
    for (const line of lines) handleLine(line)
    if (done) break
  }
  if (buffer.trim()) handleLine(buffer)
  if (!result) throw new Error('智能体连接提前结束，请重新发送')
  return result
}

/** 智能体主动发起章节引导 {userId,chapterId} → 同 send */
export const proactiveChat = (data) => request.post('/chat/proactive', data)
