<template>
  <div class="agent-chat">
    <header v-if="!hideHeader" class="agent-head">
      <div>
        <div class="agent-title">{{ title }}</div>
        <div class="agent-sub">{{ subjectLabel }} · {{ agentLabel }}</div>
      </div>
      <span class="agent-badge" :class="{ thinking: sending }">
        {{ sending ? '分析中' : '在线' }}
      </span>
    </header>

    <div ref="msgBoxRef" class="agent-msg-box">
      <div v-if="starter && !messages.length" class="agent-starter">
        <div v-if="starterLogoConfig" class="starter-logo-row">
          <div class="starter-icon-wrap">
            <div class="starter-ring"></div>
            <div class="starter-ring ring-2"></div>
            <el-icon class="starter-icon">
              <component :is="starterLogoConfig.icon" />
            </el-icon>
          </div>
          <div>
            <h3>{{ starterLogoConfig.title }}</h3>
            <p v-if="agentType !== 'profile-analysis'">{{ starterLogoConfig.desc }}</p>
          </div>
        </div>
        <div class="md-body" v-html="renderMd(starter)" />
        <template v-if="agentType === 'profile-analysis'">
          <div class="profile-dimension-grid" aria-label="学习画像需要提供的维度">
            <div v-for="item in profileDimensions" :key="item.name" class="profile-dimension-item">
              <strong>{{ item.name }}</strong>
              <span>{{ item.example }}</span>
            </div>
          </div>
          <button class="profile-template-btn" type="button" @click="fillProfileTemplate">一键填入画像模板</button>
        </template>
      </div>

      <div v-for="(m, i) in messages" :key="i" class="agent-msg-row" :class="m.role">
        <div class="agent-avatar">{{ m.role === 'user' ? '我' : 'AI' }}</div>
        <div class="agent-bubble">
          <div class="md-body" v-html="renderMd(m.content)" />
          <button
            v-if="m.role === 'assistant' && tts.supported"
            class="tts-btn"
            type="button"
            title="朗读回复"
            @click="tts.speak(m.content)"
          >
            朗读
          </button>
        </div>
      </div>

      <div v-if="sending && !streamingReply" class="agent-msg-row assistant">
        <div class="agent-avatar">AI</div>
        <div class="agent-bubble typing">
          正在分析<span class="dot">.</span><span class="dot">.</span><span class="dot">.</span>
        </div>
      </div>
    </div>

    <div v-if="suggestions.length || actions.length" class="quick-bar">
      <button
        v-for="(s, i) in suggestions"
        :key="`s-${i}`"
        class="quick-btn"
        type="button"
        @click="send(s)"
      >
        {{ s }}
      </button>
      <button
        v-for="(a, i) in actions"
        :key="`a-${i}`"
        class="quick-btn action"
        type="button"
        @click="doAction(a)"
      >
        {{ a.label || actionLabel(a.type) }}
      </button>
    </div>

    <footer
      v-if="!hideInput"
      class="agent-input-bar"
      :class="{
        'without-voice': hideVoice,
        'profile-input-bar': agentType === 'profile-analysis'
      }"
    >
      <button
        v-if="!hideVoice"
        class="voice-btn"
        :class="{ listening: asr.listening.value }"
        type="button"
        :title="asr.supported ? '语音提问' : '当前浏览器不支持语音识别'"
        @click="toggleVoice"
      >
        {{ asr.listening.value ? '停止' : '语音' }}
      </button>
      <el-input
        v-model="inputText"
        :type="agentType === 'profile-analysis' ? 'textarea' : 'text'"
        :rows="agentType === 'profile-analysis' ? 3 : undefined"
        :placeholder="placeholder"
        size="large"
        @keydown.enter="handleInputEnter"
        :disabled="sending"
      />
      <el-button type="primary" size="large" :loading="sending" @click="send()">发送</el-button>
    </footer>
    <div v-if="asr.listening.value" class="listening-tip">正在听，请直接说出你的问题。</div>
  </div>
</template>

<script setup>
import { computed, ref, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ChatDotRound, DataAnalysis, Reading } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { CHAT_UNAVAILABLE_REPLY, createConversation, normalizeChatReply, sendMessageStream } from '@/api/chat'
import { cleanVoice } from '@/api/voice'
import { renderMd } from '@/composables/useMarkdown'
import { useSpeechRecognition, useSpeechSynthesis } from '@/composables/useSpeech'

const props = defineProps({
  title: { type: String, required: true },
  agentType: { type: String, required: true },
  placeholder: { type: String, default: '请输入你的问题' },
  starter: { type: String, default: '' },
  hideInput: { type: Boolean, default: false },
  hideVoice: { type: Boolean, default: false },
  hideHeader: { type: Boolean, default: false }
})

const emit = defineEmits(['agent-finished'])

const router = useRouter()
const userStore = useUserStore()
const messages = ref([])
const inputText = ref('')
const sending = ref(false)
const streamingReply = ref(false)
const conversationId = ref(null)
const suggestions = ref([])
const actions = ref([])
const msgBoxRef = ref(null)
const asr = useSpeechRecognition()
const tts = useSpeechSynthesis()

const profileDimensions = [
  { name: '知识掌握', example: '已掌握与仍不理解的概念、方法、题型' },
  { name: '学习投入', example: '近期学习频率、时长和专注情况' },
  { name: '学习兴趣', example: '感兴趣的主题，以及最愿意学习的内容' },
  { name: '纠错反思', example: '错题是否复盘，能否说清错误原因' },
  { name: '实践应用', example: '能否将所学知识用于解决真实问题' },
  { name: '学习习惯', example: '预习、复习、计划执行和自主学习情况' }
]

const subjectLabel = computed(() => userStore.currentSubject || '全学科')
const agentLabel = computed(() => {
  const map = {
    'profile-analysis': '画像分析智能体',
    evaluation: '效果评估智能体',
    tutor: '智能辅导智能体',
    'topic-study': '专题学习智能体'
  }
  return map[props.agentType] || '学习引导智能体'
})

const starterLogoConfig = computed(() => {
  const map = {
    evaluation: {
      icon: DataAnalysis,
      title: 'Hi! 我是效果评估智能体',
      desc: '选择评估类型，我会给出可执行的学习诊断。'
    },
    tutor: {
      icon: Reading,
      title: 'Hi! 我是智能辅导智能体',
      desc: '你可以直接提问课程知识、解题思路、错题原因或复习计划。'
    },
    'profile-analysis': {
      icon: ChatDotRound,
      title: 'Hi! 我是学习画像智能体',
      desc: '请告诉我你的学习情况，我会帮助分析画像并规划路径。'
    }
  }
  return map[props.agentType] || null
})

async function scrollBottom() {
  await nextTick()
  if (msgBoxRef.value) msgBoxRef.value.scrollTop = msgBoxRef.value.scrollHeight
}

async function ensureConversation() {
  if (conversationId.value) return conversationId.value
  const c = await createConversation({
    userId: userStore.userId,
    title: `${agentLabel.value}-${new Date().toLocaleDateString()}`
  })
  conversationId.value = c.conversationId
  return conversationId.value
}

async function send(text, inputType = 'text') {
  const raw = text != null ? String(text) : inputText.value
  const content = raw.trim()
  if (!content || sending.value) return

  messages.value.push({ role: 'user', content })
  inputText.value = ''
  suggestions.value = []
  actions.value = []
  sending.value = true
  scrollBottom()

  let assistantMessage = null
  try {
    const cid = await ensureConversation()
    const data = await sendMessageStream({
      userId: userStore.userId,
      conversationId: cid,
      subject: userStore.currentSubject,
      stage: userStore.stage,
      agentType: props.agentType,
      inputType,
      content: `[${props.agentType}] ${content}`
    }, {
      onDelta(chunk) {
        if (!assistantMessage) {
          assistantMessage = { role: 'assistant', content: '', generation: null }
          messages.value.push(assistantMessage)
          streamingReply.value = true
        }
        assistantMessage.content += chunk
        scrollBottom()
      }
    })
    const reply = normalizeChatReply(data?.reply, assistantMessage?.content)
    if (!assistantMessage) {
      assistantMessage = {
        role: 'assistant',
        content: reply,
        generation: data.generation
      }
      messages.value.push(assistantMessage)
    } else {
      assistantMessage.content = reply
      assistantMessage.generation = data.generation
    }
    suggestions.value = data.suggestions || []
    actions.value = data.actions || []
    emit('agent-finished', data)
  } catch (e) {
    if (assistantMessage) assistantMessage.content = CHAT_UNAVAILABLE_REPLY
    else messages.value.push({ role: 'assistant', content: CHAT_UNAVAILABLE_REPLY, generation: null })
  } finally {
    sending.value = false
    streamingReply.value = false
    scrollBottom()
  }
}

function handleInputEnter(event) {
  if (props.agentType === 'profile-analysis' && !event.ctrlKey && !event.metaKey) return
  event.preventDefault()
  send()
}

function toggleVoice() {
  if (!asr.supported) {
    ElMessage.warning('当前浏览器不支持语音识别，请使用 Chrome 或 Edge。')
    return
  }
  if (asr.listening.value) {
    asr.stop()
    return
  }
  tts.cancel()
  asr.start(async (rawText) => {
    if (!rawText) return
    try {
      const data = await cleanVoice({ userId: userStore.userId, rawText })
      send(data.cleanText || rawText, 'voice')
    } catch {
      send(rawText, 'voice')
    }
  }, () => {
    ElMessage.info('没有听清，请再说一次。')
  })
}

function actionLabel(type) {
  return {
    quiz: '生成练习',
    code: '编程练习',
    doc: '生成资料',
    resource: '查看资源',
    path: '生成路径',
    evaluation: '学习评估'
  }[type] || '执行操作'
}

function fillProfileTemplate() {
  inputText.value = profileDimensions.map(item => `${item.name}：`).join('；')
}

function doAction(a) {
  const topic = a.topic || ''
  const map = {
    quiz: { path: '/quiz', query: { topic, auto: 1 } },
    code: { path: '/quiz', query: { tab: 'code-template', topic } },
    doc: { path: '/resources', query: { topic, type: 'doc' } },
    resource: { path: '/resources', query: { topic } },
    path: { path: '/path', query: { goal: topic } },
    evaluation: { path: '/evaluation', query: { mode: a.mode || 'overall' } }
  }
  const target = map[a.type]
  if (target) router.push(target)
}

function appendExternalMessage(role, content, generation = null) {
  if (!content) return
  messages.value.push({ role: role === 'user' ? 'user' : 'assistant', content: String(content), generation })
  scrollBottom()
}

function setExternalSending(value) {
  sending.value = Boolean(value)
  scrollBottom()
}

function clearMessages() {
  messages.value = []
  suggestions.value = []
  actions.value = []
  sending.value = false
  streamingReply.value = false
}

defineExpose({ send, appendExternalMessage, setExternalSending, clearMessages })
</script>

<style scoped lang="scss">
.agent-chat {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.agent-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--senior-border-soft);
  flex-shrink: 0;
}

.agent-title {
  font-weight: 800;
  font-size: 17px;
  color: var(--senior-text-main);
}

.agent-sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--senior-text-sub);
}

.agent-badge {
  padding: 4px 12px;
  border-radius: 999px;
  color: #fff;
  background: var(--senior-gradient-primary);
  font-size: 12px;
  font-weight: 800;
  box-shadow: 0 0 14px rgba(22, 137, 255, 0.25);
}

.agent-badge.thinking {
  animation: agentPulse 1.2s ease-in-out infinite;
}

.agent-msg-box {
  flex: 1;
  min-height: 80px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 2px 4px 8px 0;
}

.agent-starter {
  background: rgba(255, 255, 255, 0.30);
  border: 1px solid rgba(22, 137, 255, 0.18);
  border-radius: 12px;
  padding: 12px 14px;
  color: var(--senior-text-main);
  font-size: 13px;
}

.starter-logo-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
}

.starter-logo-row h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 900;
  background: var(--senior-gradient-text);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.starter-logo-row p {
  margin: 4px 0 0;
  color: var(--senior-text-sub);
  font-size: 12px;
}

.starter-icon-wrap {
  position: relative;
  width: 46px;
  height: 46px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.profile-dimension-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
  margin-top: 10px;
}

.profile-dimension-item {
  min-width: 0;
  padding: 7px 8px;
  border: 1px solid rgba(22,137,255,.15);
  border-radius: 6px;
  background: rgba(236,247,255,.46);
}

.profile-dimension-item strong,
.profile-dimension-item span {
  display: block;
  letter-spacing: 0;
}

.profile-dimension-item strong {
  color: #247fc5;
  font-size: 11px;
}

.profile-dimension-item span {
  margin-top: 2px;
  color: var(--senior-text-sub);
  font-size: 10px;
  line-height: 1.35;
}

.profile-template-btn {
  width: 100%;
  margin-top: 9px;
  padding: 7px 10px;
  border: 1px solid rgba(22,137,255,.25);
  border-radius: 6px;
  color: #247fc5;
  background: rgba(255,255,255,.48);
  font-size: 11px;
  font-weight: 800;
  cursor: pointer;
}

.starter-icon {
  z-index: 1;
  font-size: 22px;
  color: var(--senior-primary);
  filter: drop-shadow(0 0 12px rgba(22,137,255,0.70));
}

.starter-ring {
  position: absolute;
  inset: 0;
  border: 2px solid rgba(22, 137, 255, 0.28);
  border-radius: 50%;
  animation: starter-ring-pulse 2.6s ease-in-out infinite;
  pointer-events: none;

  &.ring-2 {
    animation-delay: 1.3s;
  }
}

.agent-msg-row {
  display: flex;
  gap: 9px;
  align-items: flex-start;
}

.agent-msg-row.user {
  flex-direction: row-reverse;
}

.agent-avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: rgba(22, 137, 255, 0.12);
  color: var(--senior-primary);
  border: 1px solid rgba(22, 137, 255, 0.22);
  font-size: 11px;
  font-weight: 800;
}

.agent-msg-row.user .agent-avatar {
  background: var(--senior-gradient-primary);
  color: #fff;
}

.agent-bubble {
  position: relative;
  max-width: 86%;
  padding: 11px 13px;
  border-radius: 12px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
  color: var(--senior-text-main);
  line-height: 1.7;
}

.agent-msg-row.user .agent-bubble {
  color: #fff;
  background: linear-gradient(135deg, rgba(22,137,255,0.88), rgba(79,70,229,0.82));
}

.tts-btn {
  margin-top: 8px;
  border: 1px solid rgba(22,137,255,0.24);
  background: rgba(22,137,255,0.08);
  color: var(--senior-primary);
  border-radius: 999px;
  padding: 2px 9px;
  cursor: pointer;
  font-size: 12px;
}

.typing {
  color: var(--senior-text-sub);
}

.dot {
  animation: blink 1.2s infinite;
}

.dot:nth-child(2) { animation-delay: .15s; }
.dot:nth-child(3) { animation-delay: .3s; }

.quick-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 10px 0 4px;
  flex-shrink: 0;
}

.quick-btn {
  border: 1px solid rgba(22,137,255,0.28);
  background: rgba(255,255,255,0.30);
  color: var(--senior-text-main);
  border-radius: 999px;
  padding: 6px 12px;
  cursor: pointer;
  font-weight: 700;
  font-size: 12px;
  transition: all .18s ease;
}

.quick-btn:hover {
  transform: translateY(-1px);
  border-color: var(--senior-border-glow);
  box-shadow: 0 8px 18px rgba(22,137,255,0.15);
}

.quick-btn.action {
  color: #fff;
  background: var(--senior-gradient-primary);
}

.agent-input-bar {
  display: grid;
  grid-template-columns: auto 1fr auto;
  gap: 9px;
  align-items: center;
  padding-top: 12px;
  border-top: 1px solid var(--senior-border-soft);
  margin-top: 8px;
  flex-shrink: 0;
}

.agent-input-bar.without-voice {
  grid-template-columns: minmax(0, 1fr) 88px;
}

.agent-input-bar.without-voice .el-button {
  width: 88px;
  padding-right: 10px;
  padding-left: 10px;
}

.agent-input-bar.profile-input-bar :deep(.el-textarea__inner) {
  height: 72px;
  min-height: 72px !important;
  resize: none;
}

.voice-btn {
  height: 40px;
  min-width: 56px;
  border-radius: 8px;
  border: 1px solid rgba(22,137,255,0.26);
  color: var(--senior-primary);
  background: rgba(255,255,255,0.30);
  cursor: pointer;
  font-weight: 800;
}

.voice-btn.listening {
  color: #fff;
  background: var(--senior-danger);
  border-color: transparent;
  animation: agentPulse 1s ease-in-out infinite;
}

.listening-tip {
  text-align: center;
  color: var(--senior-primary);
  font-size: 12px;
  font-weight: 800;
  padding-top: 6px;
}

@keyframes agentPulse {
  0%, 100% { opacity: 1; transform: scale(1); }
  50% { opacity: .72; transform: scale(1.03); }
}

@keyframes blink {
  0%, 100% { opacity: .2; }
  50% { opacity: 1; }
}

@keyframes starter-ring-pulse {
  0%, 100% { transform: scale(0.85); opacity: 0.25; }
  50% { transform: scale(1.38); opacity: 0.65; }
}
</style>
