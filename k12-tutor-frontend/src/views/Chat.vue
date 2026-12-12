<!--
  智能对话页 (四学段通用, 样式随主题切换)
  - 会话列表: stage3/4 显示侧栏, stage1/2 隐藏(自动使用/创建默认会话)
  - 发送消息 /api/chat/send, markdown 渲染回复
  - suggestions 渲染为快捷按钮(点击即发送)
  - actions 渲染为动作按钮: storybook→绘本 / animation→动画 / quiz→测验 / code→编程
  - 语音: webkitSpeechRecognition 识别(能力检测, 不可用降级文本输入并提示),
          识别文本先 /api/voice/clean 清洗再发送 cleanText
  - 朗读: stage1/2 assistant 回复自动 speechSynthesis 朗读; stage3/4 提供🔊按钮
  - stage4 支持 ?mode=专题学习|错题复盘|考前冲刺 (作为首条消息前缀)
  - ?ask=xxx 进入后自动提问; ?voice=1 进入后展开语音面板
-->
<template>
  <div class="chat-page" :class="{ kids: userStore.isKids }">
    <!-- 侧栏会话列表(仅 stage3/4) -->
    <aside v-if="!userStore.isKids" class="conv-side k-card">
      <el-button type="primary" style="width:100%" @click="newConversation">＋ 新会话</el-button>
      <div class="conv-list">
        <div v-for="c in conversations" :key="c.conversationId" class="conv-item"
          :class="{ active: c.conversationId === conversationId }" @click="switchConversation(c)">
          <div class="conv-title">{{ c.title || '未命名会话' }}</div>
          <div class="conv-time k-sub">{{ (c.updatedAt || '').slice(0, 16) }}</div>
        </div>
      </div>
    </aside>

    <!-- 对话主体 -->
    <div class="chat-main k-card">
      <div class="chat-head">
        <span class="chat-title">{{ userStore.isKids ? '🤖 AI 小伙伴' : '💬 AI 智能辅导' }}</span>
        <!-- 当前学科徽标: emoji + 名称, 底色用学科色 -->
        <span class="subject-chip" :style="{ background: subjectMeta.color }">
          {{ subjectMeta.emoji }} {{ userStore.currentSubject }}
        </span>
        <el-tag v-if="mode" type="warning" effect="dark">{{ mode }}模式</el-tag>
      </div>

      <!-- 消息区 -->
      <div ref="msgBoxRef" class="msg-box">
        <div v-if="!messages.length" class="msg-empty">
          <div class="empty-emoji">{{ userStore.isKids ? '🤗' : '🧠' }}</div>
          <!-- 欢迎语带当前学科, 如"我是你的数学陪学伙伴" -->
          <div>{{ userStore.isKids
            ? `你好呀! 我是你的${userStore.currentSubject}陪学伙伴, 按住下面的大话筒和我说话, 或者打字问我~`
            : `我是你的${userStore.currentSubject}陪学伙伴, 输入问题开始 AI 辅导, 支持语音提问` }}</div>
        </div>
        <div v-for="(m, i) in messages" :key="i" class="msg-row" :class="m.role">
          <div class="avatar">{{ m.role === 'user' ? '🧑' : '🤖' }}</div>
          <div class="bubble">
            <div class="md-body" v-html="renderMd(m.content)" />
            <!-- 朗读按钮(stage3/4 的 assistant 消息) -->
            <button v-if="m.role === 'assistant' && !userStore.isKids && tts.supported"
              class="tts-btn" title="朗读" @click="tts.speak(m.content)">🔊</button>
          </div>
        </div>
        <div v-if="sending && !streamingReply" class="msg-row assistant">
          <div class="avatar">🤖</div>
          <div class="bubble typing">思考中<span class="dots">...</span></div>
        </div>
      </div>

      <!-- 建议与动作按钮 -->
      <div v-if="suggestions.length || actions.length" class="quick-bar">
        <button v-for="(s, i) in suggestions" :key="'s' + i" class="sugg-btn" @click="send(s)">💡 {{ s }}</button>
        <button v-for="(a, i) in actions" :key="'a' + i" class="act-btn" @click="doAction(a)">
          {{ actionIcon(a.type) }} {{ a.label }}
        </button>
      </div>

      <!-- 输入区 -->
      <div class="input-bar">
        <!-- 语音大按钮(stage1/2 突出显示; 3/4 小按钮) -->
        <button class="voice-btn" :class="{ big: userStore.isKids, 'k-pulse': asr.listening.value }"
          :title="asr.supported ? '语音输入' : '当前浏览器不支持语音识别'" @click="toggleVoice">
          {{ asr.listening.value ? '🔴' : '🎤' }}
        </button>
        <el-input v-model="inputText" :placeholder="inputPlaceholder" size="large"
          @keyup.enter="send()" :disabled="sending" class="chat-input" />
        <el-button type="primary" size="large" :loading="sending" @click="send()">发送</el-button>
      </div>
      <div v-if="asr.listening.value" class="listening-tip">🎧 正在聆听, 请说话...</div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, nextTick, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { getSubjectMeta } from '@/config/subjects'
import {
  CHAT_UNAVAILABLE_REPLY,
  createConversation,
  getConversations,
  getMessages,
  normalizeChatReply,
  sendMessageStream
} from '@/api/chat'
import { cleanVoice } from '@/api/voice'
import { renderMd } from '@/composables/useMarkdown'
import { useSpeechRecognition, useSpeechSynthesis } from '@/composables/useSpeech'
import { useStudyTimer } from '@/composables/useStudyTimer'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
useStudyTimer('chat') // 学习时长埋点

const conversations = ref([])
const conversationId = ref(null)
const messages = ref([])
const suggestions = ref([])
const actions = ref([])
const inputText = ref('')
const sending = ref(false)
const streamingReply = ref(false)
const msgBoxRef = ref(null)
const mode = ref(route.query.mode || '') // stage4 模式: 专题学习/错题复盘/考前冲刺
let modeUsed = false

const asr = useSpeechRecognition()
const tts = useSpeechSynthesis()

const inputPlaceholder = computed(() =>
  userStore.isKids ? '也可以打字问我哦~' : '输入你的问题, Enter 发送')

// 当前学科元信息(顶部徽标 emoji + 学科色)
const subjectMeta = computed(() => getSubjectMeta(userStore.currentSubject))

/** 滚动到底部 */
async function scrollBottom() {
  await nextTick()
  if (msgBoxRef.value) msgBoxRef.value.scrollTop = msgBoxRef.value.scrollHeight
}

/** 加载会话列表(stage3/4), 并选中最近会话 */
async function loadConversations() {
  try {
    conversations.value = (await getConversations(userStore.userId)) || []
  } catch (e) { conversations.value = [] }
}

/** 确保存在当前会话, 没有则创建 */
async function ensureConversation() {
  if (conversationId.value) return conversationId.value
  const title = mode.value ? `${mode.value} · ${new Date().toLocaleDateString()}` : '新的学习对话'
  const data = await createConversation({ userId: userStore.userId, title })
  conversationId.value = data.conversationId
  loadConversations()
  return conversationId.value
}

/** 切换会话并加载历史消息 */
async function switchConversation(c) {
  conversationId.value = c.conversationId
  suggestions.value = []
  actions.value = []
  try {
    const list = (await getMessages(c.conversationId)) || []
    messages.value = list.map(m => ({ role: m.role, content: m.content, generation: m.generation }))
    scrollBottom()
  } catch (e) { /* 拦截器已提示 */ }
}

/** 新建会话 */
async function newConversation() {
  conversationId.value = null
  messages.value = []
  suggestions.value = []
  actions.value = []
  await ensureConversation()
}

/**
 * 发送消息
 * @param {string} text 指定文本(建议按钮), 不传则取输入框
 * @param {string} inputType text|voice
 */
async function send(text, inputType = 'text') {
  let content = (text != null ? text : inputText.value).trim()
  if (!content || sending.value) return
  // stage4 模式: 首条消息附加模式前缀
  if (mode.value && !modeUsed) {
    content = `【${mode.value}模式】${content}`
    modeUsed = true
  }
  inputText.value = ''
  messages.value.push({ role: 'user', content })
  suggestions.value = []
  actions.value = []
  sending.value = true
  scrollBottom()
  let assistantMessage = null
  try {
    const cid = await ensureConversation()
    // 携带当前学科, 让后端按学科上下文答疑
    const data = await sendMessageStream(
      { userId: userStore.userId, conversationId: cid, content, inputType, subject: userStore.currentSubject },
      {
        onDelta(chunk) {
          if (!assistantMessage) {
            assistantMessage = { role: 'assistant', content: '', generation: null }
            messages.value.push(assistantMessage)
            streamingReply.value = true
          }
          assistantMessage.content += chunk
          scrollBottom()
        }
      }
    )
    const reply = normalizeChatReply(data?.reply, assistantMessage?.content)
    if (!assistantMessage) {
      assistantMessage = { role: 'assistant', content: reply, generation: data.generation }
      messages.value.push(assistantMessage)
    } else {
      assistantMessage.content = reply
      assistantMessage.generation = data.generation
    }
    suggestions.value = data.suggestions || []
    actions.value = data.actions || []
    // 低学段自动朗读回复
    if (userStore.isKids && tts.supported) tts.speak(reply)
  } catch (e) {
    if (assistantMessage) assistantMessage.content = CHAT_UNAVAILABLE_REPLY
    else messages.value.push({ role: 'assistant', content: CHAT_UNAVAILABLE_REPLY, generation: null })
  } finally {
    sending.value = false
    streamingReply.value = false
    scrollBottom()
  }
}

/** 语音按钮: 开始/停止识别; 不支持时提示降级 */
function toggleVoice() {
  if (!asr.supported) {
    ElMessage.warning('当前浏览器不支持语音识别, 请使用 Chrome/Edge, 或直接打字提问')
    return
  }
  if (asr.listening.value) {
    asr.stop()
    return
  }
  tts.cancel() // 停止朗读避免自问自答
  asr.start(async (rawText) => {
    if (!rawText) return
    // 识别结果先经语义清洗, 再发送 cleanText
    try {
      const data = await cleanVoice({ userId: userStore.userId, rawText })
      send(data.cleanText || rawText, 'voice')
    } catch (e) {
      // 清洗接口失败时直接发送原文, 保证流程不中断
      send(rawText, 'voice')
    }
  }, () => {
    ElMessage.info('没有听清, 再试一次吧~')
  })
}

/** 动作按钮图标 */
function actionIcon(type) {
  return { storybook: '📖', animation: '🎬', quiz: '🎮', code: '💻', doc: '📄' }[type] || '✨'
}

/** 动作按钮: 跳对应生成器页面 */
function doAction(a) {
  const topic = a.topic || ''
  const map = {
    storybook: { path: '/storybook', query: { topic, auto: 1 } },
    animation: { path: '/animation', query: { topic, auto: 1 } },
    quiz: { path: '/quiz', query: { topic, auto: 1 } },
    code: { path: '/codelab', query: { topic } },
    doc: { path: '/resources', query: { topic, type: 'doc' } }
  }
  const target = map[a.type]
  if (target) router.push(target)
}

onMounted(async () => {
  if (!userStore.isKids) await loadConversations()
  // ?ask=xxx 自动提问
  if (route.query.ask) {
    send(String(route.query.ask))
  } else if (mode.value) {
    // 模式进入时给出引导语
    messages.value.push({
      role: 'assistant',
      content: `已进入**${mode.value}**模式, 请告诉我你想学习的主题或题目, 我会按${mode.value}的方式引导你。`
    })
  }
  // ?voice=1 自动开启语音(需要用户手势, 部分浏览器可能拒绝, 静默失败)
  if (route.query.voice && asr.supported) {
    setTimeout(() => toggleVoice(), 400)
  }
})
</script>

<style scoped lang="scss">
.chat-page {
  display: flex; gap: 16px; height: calc(100vh - 110px);
  &.kids { height: 100vh; padding: 76px 16px 16px; max-width: 900px; margin: 0 auto; }
}
.conv-side {
  width: 230px; flex-shrink: 0; display: flex; flex-direction: column; gap: 10px;
  overflow: hidden;
}
.conv-list { overflow-y: auto; flex: 1; display: flex; flex-direction: column; gap: 6px; }
.conv-item {
  padding: 10px 12px; border-radius: var(--radius-sm); cursor: pointer;
  background: var(--bg-soft);
  &:hover { outline: 2px solid var(--primary-light); }
  &.active { background: var(--primary); .conv-title, .conv-time { color: #fff !important; } }
}
.conv-title { font-weight: 700; font-size: 14px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.conv-time { font-size: 12px; }

.chat-main { flex: 1; display: flex; flex-direction: column; overflow: hidden; }
.chat-head {
  display: flex; align-items: center; gap: 10px; padding-bottom: 10px;
  border-bottom: 1px solid var(--border-color);
}
.chat-title { font-weight: 800; font-size: calc(var(--font-base) + 3px); }
/* 当前学科徽标(底色=学科色) */
.subject-chip {
  border-radius: 999px; padding: 3px 12px; color: #fff;
  font-size: 13px; font-weight: 700; white-space: nowrap;
}

.msg-box { flex: 1; overflow-y: auto; padding: 14px 4px; display: flex; flex-direction: column; gap: 14px; }
.msg-empty { text-align: center; color: var(--text-sub); margin-top: 60px; font-weight: 600; }
.empty-emoji { font-size: 56px; margin-bottom: 8px; }
.msg-row {
  display: flex; gap: 10px; align-items: flex-start;
  &.user { flex-direction: row-reverse; .bubble { background: var(--primary); color: #fff; } }
}
.avatar { font-size: 30px; flex-shrink: 0; }
.bubble {
  background: var(--bg-soft); border-radius: var(--radius-sm); padding: 10px 14px;
  max-width: 78%; position: relative; font-size: var(--font-base);
}
.typing { color: var(--text-sub); }
.tts-btn {
  position: absolute; right: -34px; top: 4px; border: none; background: transparent;
  cursor: pointer; font-size: 18px; opacity: 0.7;
  &:hover { opacity: 1; }
}

.quick-bar { display: flex; flex-wrap: wrap; gap: 8px; padding: 8px 0; }
.sugg-btn, .act-btn {
  border: 2px solid var(--primary-light); background: var(--bg-card); color: var(--text-main);
  border-radius: 999px; padding: 6px 14px; cursor: pointer; font-weight: 600;
  font-size: calc(var(--font-base) - 1px); transition: all 0.15s;
  &:hover { background: var(--primary); color: #fff; }
}
.act-btn { border-color: var(--accent); background: var(--accent); color: #fff;
  &:hover { transform: scale(1.05); background: var(--accent); }
}

.input-bar { display: flex; gap: 10px; align-items: center; padding-top: 10px; border-top: 1px solid var(--border-color); }
.voice-btn {
  width: 46px; height: 46px; border-radius: 50%; border: none; cursor: pointer;
  font-size: 20px; background: var(--accent); box-shadow: var(--shadow); flex-shrink: 0;
  &.big { width: 72px; height: 72px; font-size: 34px; }
}
.chat-input { flex: 1; }
.listening-tip { text-align: center; color: var(--accent); font-weight: 700; padding-top: 6px; }
</style>
