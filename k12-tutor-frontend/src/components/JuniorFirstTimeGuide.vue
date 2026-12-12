<template>
  <teleport to="body">
    <transition name="junior-guide-fade">
      <div v-if="visible" class="junior-guide-overlay">
        <div
          class="junior-guide-glass"
          @click.stop
          @pointerdown.stop
          @wheel.prevent.stop
          @touchmove.prevent.stop
        />
        <div
          class="junior-guide-shell"
          :class="{ entered, leaving, 'senior-guide': isSenior }"
        >
          <section class="junior-guide-dialog">
            <header class="guide-header">
              <span class="guide-dot" aria-hidden="true">◆</span>
              <span class="guide-heading">
                <small v-if="!isSenior">xue xi xiao zhu shou</small>
                <strong>学习小助手</strong>
              </span>
              <span class="guide-status">
                <small v-if="!isSenior">{{ statusPinyin }}</small>
                <b>{{ statusText }}</b>
              </span>
            </header>

            <div class="guide-progress" aria-hidden="true">
              <span :style="{ width: `${progress}%` }" />
            </div>

            <div ref="messageBox" class="guide-messages" aria-live="polite">
              <div
                v-for="(message, i) in messages"
                :key="i"
                class="guide-message"
                :class="message.role"
              >
                <div class="message-bubble">
                  <small v-if="message.pinyin && !isSenior" class="message-pinyin">{{ message.pinyin }}</small>
                  <span>{{ message.text }}</span>
                </div>
              </div>
            </div>

            <div v-if="phase === 'asking'" class="guide-input-area">
              <div class="input-hint">
                <small v-if="!isSenior">{{ currentHint.pinyin }}</small>
                <span>{{ currentHint.text }}</span>
              </div>
              <div class="guide-input-row">
                <input
                  v-model="input"
                  autofocus
                  placeholder="在这里输入回答 / zai zhe li shu ru hui da"
                  :disabled="cleaningVoice"
                  @keyup.enter="submitAnswer"
                />
                <button
                  class="voice-button"
                  type="button"
                  :class="{ listening, cleaning: cleaningVoice }"
                  :disabled="cleaningVoice"
                  title="yu yin shu ru"
                  @click="toggleVoice"
                >
                  <el-icon><Microphone /></el-icon>
                  <span>
                    <small v-if="!isSenior">{{ voiceButtonPinyin }}</small>
                    <b>{{ voiceButtonText }}</b>
                  </span>
                </button>
                <button
                  class="send-button"
                  type="button"
                  :disabled="!input.trim() || cleaningVoice"
                  @click="submitAnswer"
                >
                  <small v-if="!isSenior">fa song</small>
                  <b>发送</b>
                </button>
              </div>
            </div>

            <div v-else-if="phase === 'failed'" class="guide-retry-row">
              <button class="send-button" type="button" @click="restart">
                <small>chong xin zhun bei</small>
                <b>重新开始引导</b>
              </button>
            </div>

            <div v-else-if="phase === 'generating'" class="guide-generation-actions">
              <span>后台会继续生成学习资源，离开引导页不会中断。</span>
              <button class="enter-system-button" type="button" @click="enterSystem">进入系统</button>
            </div>
          </section>

          <aside class="junior-guide-character" aria-hidden="true">
            <div class="character-flight">
              <div class="character-float">
                <img :src="guideImage" alt="" />
              </div>
            </div>
          </aside>
        </div>
      </div>
    </transition>
  </teleport>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { Microphone } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { pinyin } from 'pinyin-pro'
import { useUserStore } from '@/stores/user'
import { getJuniorState, restartFailedJuniorOnboarding, submitJuniorOnboarding } from '@/api/junior'
import { cleanVoice } from '@/api/voice'
import { cancelTtsPlayback, speakWithTts } from '@/composables/ttsPlayer'
import { createProfileGuideQuestions } from '@/config/profileGuideQuestions'
import lowGuideImage from '@/assets/images/23-guide-transparent.png'
import seniorGuideImage from '@/assets/images/stage2-ai-guide.png'

const userStore = useUserStore()
const isSenior = computed(() => userStore.stage === 2)
const guideImage = computed(() => isSenior.value ? seniorGuideImage : lowGuideImage)
const visible = ref(false)
const entered = ref(false)
const leaving = ref(false)
const phase = ref('checking')
const index = ref(0)
const input = ref('')
const messages = ref([])
const messageBox = ref(null)
const listening = ref(false)
const cleaningVoice = ref(false)
let recognition = null
let pollTimer = null
let introSpeechTimer = null
let closeTimer = null
let lastGuideContext = ''

const activeQuestions = computed(() => createProfileGuideQuestions(userStore.stage, userStore.currentSubject))

const subjectPinyinMap = {
  人工智能通识: 'ren gong zhi neng tong shi',
  语文: 'yu wen', 数学: 'shu xue', 英语: 'ying yu', 科学: 'ke xue',
  信息科技: 'xin xi ke ji', 道德与法治: 'dao de yu fa zhi',
  艺术: 'yi shu', 劳动: 'lao dong', 体育: 'ti yu'
}

const progress = computed(() => phase.value === 'generating' ? 100 : Math.round((index.value / activeQuestions.value.length) * 100))
const statusText = computed(() => {
  if (phase.value === 'asking') return `第 ${index.value + 1} / ${activeQuestions.value.length} 题`
  return { checking: '准备中', generating: '智能体工作中', failed: '需要重试' }[phase.value] || '初次见面'
})
const statusPinyin = computed(() => {
  if (phase.value === 'asking') return `di ${index.value + 1} / ${activeQuestions.value.length} ti`
  return { checking: 'zhun bei zhong', generating: 'zhi neng ti gong zuo zhong', failed: 'xu yao chong shi' }[phase.value] || 'chu ci jian mian'
})
const currentHint = computed(() => {
  const question = activeQuestions.value[index.value]
  const hint = question?.hint || '请结合刚才的问题，说说你的真实情况。'
  return {
    text: hint,
    pinyin: isSenior.value ? '' : toPinyin(hint)
  }
})
const voiceButtonText = computed(() => listening.value ? '正在听' : cleaningVoice.value ? '正在整理' : '语音输入')
const voiceButtonPinyin = computed(() => listening.value ? 'zheng zai ting' : cleaningVoice.value ? 'zheng zai zheng li' : 'yu yin shu ru')

function scrollMessages() {
  nextTick(() => {
    if (messageBox.value) messageBox.value.scrollTop = messageBox.value.scrollHeight
  })
}

function toPinyin(text) {
  return pinyin(String(text || ''), {
    toneType: 'none',
    nonZh: 'consecutive'
  }).trim()
}

function add(role, text, pinyin = '') {
  messages.value.push({ role, text, pinyin: pinyin || toPinyin(text) })
  scrollMessages()
}

function addAssistant(text, pinyin, options = {}) {
  add('assistant', text, pinyin)
  if (options.speak !== false) speakAssistantText(text, { interrupt: options.interrupt })
}

function clearPoll() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function cancelSpeech() {
  cancelTtsPlayback()
}

function speakAssistantText(text, options = {}) {
  const content = String(text || '').trim()
  if (!content) {
    options.onend?.()
    return false
  }
  const spoken = speakWithTts(content, {
    interrupt: options.interrupt,
    rate: 0.9,
    pitch: 1.08,
    volume: 1,
    scene: 'profile_onboarding',
    onend: options.onend,
    onerror: options.onerror
  })
  if (!spoken) options.onend?.()
  return spoken
}

function beginEntranceSpeech() {
  if (introSpeechTimer) clearTimeout(introSpeechTimer)
  introSpeechTimer = setTimeout(() => {
    if (!visible.value || leaving.value) return
    const subject = userStore.currentSubject || '语文'
    speakAssistantText(`你好呀！这是我们第一次一起学习本年级的这门课。我是${subject}学习小助手。回答几个小问题，我就能为你准备专属的学习路线啦！`, { interrupt: true })
    speakAssistantText(activeQuestions.value[0].text)
  }, 950)
}

async function showGuide() {
  visible.value = true
  entered.value = false
  leaving.value = false
  await nextTick()
  // Some embedded browsers throttle requestAnimationFrame while a modal is opening;
  // use a timer so the dialog cannot remain transparent if a frame is skipped.
  const activate = () => {
    if (visible.value && !leaving.value) entered.value = true
  }
  if (typeof window !== 'undefined' && typeof window.requestAnimationFrame === 'function') {
    window.requestAnimationFrame(() => window.requestAnimationFrame(activate))
  }
  window.setTimeout(activate, 80)
}

function closeGuide() {
  if (!visible.value || leaving.value) return
  clearPoll()
  cancelSpeech()
  leaving.value = true
  entered.value = false
  if (closeTimer) clearTimeout(closeTimer)
  closeTimer = setTimeout(() => {
    visible.value = false
    leaving.value = false
  }, 900)
}

function notifyWorkflowState(status) {
  if (typeof window === 'undefined') return
  window.dispatchEvent(new CustomEvent('junior-workflow-state', {
    detail: {
      userId: userStore.userId,
      subject: userStore.currentSubject,
      status
    }
  }))
}

async function checkState() {
  if (!userStore.userId || ![1, 2].includes(userStore.stage)) {
    visible.value = false
    return
  }
  const guideContext = `${userStore.stage}:${userStore.currentSubject}`
  if (guideContext !== lastGuideContext) {
    lastGuideContext = guideContext
    messages.value = []
    index.value = 0
    input.value = ''
    Object.keys(answers).forEach(key => delete answers[key])
  }
  phase.value = 'checking'
  try {
    let state = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: userStore.stage })
    if (state?.workflowStage === 'FAILED') {
      state = await restartFailedJuniorOnboarding({
        userId: userStore.userId,
        subject: userStore.currentSubject,
        stage: userStore.stage
      })
      messages.value = []
      index.value = 0
      input.value = ''
      Object.keys(answers).forEach(key => delete answers[key])
    }
    if (state?.onboardingCompleted && state.workflowStage !== 'FAILED') {
      visible.value = false
      return
    }
    phase.value = 'asking'
    if (!messages.value.length) {
      const subject = userStore.currentSubject || '语文'
      const subjectPinyin = subjectPinyinMap[subject] || 'xue ke'
      add('assistant', `你好呀！这是我们第一次一起学习本年级的这门课。我是${subject}学习小助手。回答几个小问题，我就能为你准备专属的学习路线啦！`, `ni hao ya! zhe shi wo men di yi ci yi qi xue xi ben nian ji de zhe men ke. wo shi ${subjectPinyin} xue xi xiao zhu shou. hui da ji ge xiao wen ti, wo jiu neng wei ni zhun bei zhuan shu de xue xi lu xian la!`)
      add('assistant', activeQuestions.value[0].text, activeQuestions.value[0].pinyin)
    }
    await showGuide()
    beginEntranceSpeech()
  } catch {
    visible.value = false
  }
}

async function submitAnswer() {
  const value = input.value.trim()
  if (!value || phase.value !== 'asking' || cleaningVoice.value) return
  add('user', value)
  answers[activeQuestions.value[index.value].key] = value
  input.value = ''
  if (index.value < activeQuestions.value.length - 1) {
    index.value += 1
    addAssistant(activeQuestions.value[index.value].text, activeQuestions.value[index.value].pinyin, { interrupt: true })
    return
  }

  phase.value = 'generating'
  const generatedResourceText = isSenior.value ? '教学视频和配套练习' : '绘本和练习小游戏'
  addAssistant(
    `回答收到了！我正在为你准备专属的学习路线和${generatedResourceText}。`,
    `hui da shou dao le! wo zheng zai wei ni zhun bei zhuan shu de xue xi lu xian he ${isSenior.value ? 'jiao xue shi pin he pei tao lian xi' : 'hui ben he lian xi xiao you xi'}.`,
    { interrupt: true }
  )
  addAssistant('学习资源生成时间较长，大概要十分钟以上，请耐心等待。')
  addAssistant('您可以现在进入系统，等十分钟左右刷新页面或重新登录，查看学习资源情况，或者耐心等待学习资源生成完成后进入系统。')
  try {
    await submitJuniorOnboarding({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      textbook: userStore.textbook || '人教版教材',
      answers
    })
    notifyWorkflowState('started')
    pollTimer = setInterval(pollState, 2000)
    await pollState()
  } catch {
    phase.value = 'failed'
    addAssistant(
      '暂时没有连上智能体，请点击重试。',
      'zan shi mei you lian shang zhi neng ti, qing dian ji chong shi.',
      { interrupt: true }
    )
  }
}

const answers = {}

async function pollState() {
  const state = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: userStore.stage }).catch(() => null)
  if (!state) return
  if (state.workflowStage === 'READY') {
    clearPoll()
    notifyWorkflowState('ready')
    const text = '学习画像已经完成，学习路线和本章节的全部资源也已经准备好了。我们现在可以进入系统开始学习了！'
    add('assistant', text, 'xue xi lu xian he zi yuan zhun bei hao le! wo men kai shi xue xi ba!')
    const spoken = speakAssistantText(text, { interrupt: true, onend: closeGuide, onerror: closeGuide })
    if (!spoken) closeTimer = setTimeout(closeGuide, 500)
    ElMessage.success('学习路线和资源准备好了！')
    return
  }
  if (state.workflowStage === 'FAILED') {
    clearPoll()
    phase.value = 'failed'
    addAssistant(
      state.workflowMessage || '生成失败，请重试。',
      state.workflowMessage ? toPinyin(state.workflowMessage) : 'sheng cheng shi bai, qing chong shi.',
      { interrupt: true }
    )
  }
}

function enterSystem() {
  closeGuide()
  ElMessage.info('学习资源将在后台继续生成，稍后刷新页面或重新登录即可查看。')
}

async function restart() {
  cancelSpeech()
  messages.value = []
  index.value = 0
  Object.keys(answers).forEach(key => delete answers[key])
  phase.value = 'checking'
  try {
    await restartFailedJuniorOnboarding({
      userId: userStore.userId,
      subject: userStore.currentSubject,
      stage: userStore.stage
    })
    await checkState()
  } catch (error) {
    phase.value = 'failed'
    ElMessage.error(error?.message || '重新开始引导失败，请刷新页面后重试')
  }
}

function syncGuideBodyClass(open) {
  if (typeof document !== 'undefined') {
    const visible = Boolean(open)
    document.body.classList.toggle('junior-guide-open', visible)
    window.dispatchEvent(new CustomEvent('junior-guide-visibility', { detail: { visible } }))
  }
}

function toggleVoice() {
  if (listening.value && recognition) {
    recognition.stop()
    return
  }
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
  if (!SpeechRecognition) {
    ElMessage.warning('当前浏览器不支持语音输入，请直接打字')
    return
  }
  cancelSpeech()
  recognition = new SpeechRecognition()
  recognition.lang = 'zh-CN'
  recognition.continuous = false
  recognition.interimResults = false
  recognition.onstart = () => { listening.value = true }
  recognition.onresult = async event => {
    const rawText = event.results?.[0]?.[0]?.transcript || ''
    if (!rawText.trim()) return
    const questionIndex = index.value
    input.value = rawText
    cleaningVoice.value = true
    try {
      const result = await cleanVoice({
        userId: userStore.userId,
        rawText,
        scene: 'profile_onboarding',
        question: activeQuestions.value[index.value].text
      })
      input.value = result?.cleanText || rawText
    } catch {
      input.value = rawText
      ElMessage.warning('语音清洗暂时不可用，已保留识别原文')
    } finally {
      cleaningVoice.value = false
      if (input.value.trim() && phase.value === 'asking' && index.value === questionIndex) {
        await submitAnswer()
      }
    }
  }
  recognition.onerror = () => { ElMessage.warning('没有听清楚，请再试一次') }
  recognition.onend = () => {
    listening.value = false
    recognition = null
  }
  recognition.start()
}

watch(() => [userStore.userId, userStore.stage, userStore.currentSubject], checkState, { immediate: true })
watch(visible, syncGuideBodyClass, { immediate: true })

onBeforeUnmount(() => {
  clearPoll()
  if (introSpeechTimer) clearTimeout(introSpeechTimer)
  if (closeTimer) clearTimeout(closeTimer)
  if (recognition) recognition.stop()
  cancelSpeech()
  syncGuideBodyClass(false)
})
</script>

<style scoped>
.junior-guide-overlay {
  display: contents;
  font-family: "Microsoft YaHei", sans-serif;
  pointer-events: none;
}

.junior-guide-glass {
  position: fixed;
  z-index: 10000;
  inset: 0;
  background: rgba(255, 245, 251, .16);
  backdrop-filter: blur(4px) saturate(1.08);
  -webkit-backdrop-filter: blur(4px) saturate(1.08);
  pointer-events: auto;
}

:global(body.junior-guide-open) {
  overflow: hidden;
}

.senior-guide .junior-guide-dialog {
  border-color: rgba(64, 156, 235, .78);
  background: rgba(231, 245, 255, .94);
  box-shadow: 0 24px 70px rgba(26, 86, 138, .2), inset 0 1px 0 rgba(255, 255, 255, .92);
}
.senior-guide .junior-guide-dialog::before { background: #2f9bea; }
.senior-guide .guide-header { color: #1b5f91; }
.senior-guide .guide-dot { color: #2f9bea; }
.senior-guide .guide-status,
.senior-guide .input-hint { color: #3276a8; }
.senior-guide .guide-progress { background: #c9e6f8; }
.senior-guide .guide-progress span { background: #2f9bea; }
.senior-guide .guide-message.assistant .message-bubble {
  color: #174f78;
  background: #d9effc;
}
.senior-guide .guide-message.user .message-bubble { background: #2f8fce; }
.senior-guide .guide-input-row input {
  border-color: #8fc6e9;
  color: #184f78;
}
.senior-guide .guide-input-row input:focus {
  border-color: #2f9bea;
  box-shadow: 0 0 0 3px rgba(47, 155, 234, .16);
}
.senior-guide .voice-button {
  background: #1689d8;
  box-shadow: 0 8px 22px rgba(22, 137, 216, .34);
}
.senior-guide .voice-button.listening { background: #0e6eaf; }
.senior-guide .voice-button.cleaning { background: #4386ad; }
.senior-guide .send-button {
  color: #175b88;
  background: #b9ddf3;
}
.senior-guide .guide-messages {
  scrollbar-color: #76b6df transparent;
}
.senior-guide .junior-guide-character { height: 500px; }
.senior-guide .character-flight { height: 470px; }
.senior-guide .character-float img { max-height: 460px; }

.junior-guide-shell {
  position: fixed;
  z-index: 10002;
  top: 50%;
  left: 50%;
  width: min(1120px, calc(100vw - 36px));
  height: 600px;
  min-height: 600px;
  display: grid;
  grid-template-columns: minmax(0, 760px) minmax(260px, 320px);
  align-items: center;
  gap: 38px;
  pointer-events: none;
  transform: translate(-50%, -50%);
}

.junior-guide-dialog {
  position: relative;
  box-sizing: border-box;
  height: 520px;
  min-height: 520px;
  max-height: 520px;
  padding: 28px 30px 24px;
  display: flex;
  flex-direction: column;
  border: 2px solid rgba(244, 139, 182, .76);
  border-radius: 24px;
  background: rgba(255, 239, 247, .96);
  box-shadow: 0 24px 70px rgba(149, 61, 101, .2), inset 0 1px 0 rgba(255, 255, 255, .9);
  opacity: 0;
  transform: translateX(-42px) scale(.97);
  transition: opacity .5s ease .34s, transform .6s cubic-bezier(.2, .75, .25, 1) .34s;
  overflow: hidden;
  pointer-events: auto;
}

.junior-guide-dialog::before {
  content: "";
  position: absolute;
  top: 0;
  left: 32px;
  right: 32px;
  height: 4px;
  background: #ef75aa;
  opacity: .72;
}

.entered .junior-guide-dialog {
  opacity: 1;
  transform: translateX(0) scale(1);
}

.leaving .junior-guide-dialog {
  opacity: 0;
  transform: translateX(-34px) scale(.96);
  transition-delay: 0s;
  transition-duration: .42s;
}

.guide-header {
  display: flex;
  align-items: center;
  gap: 10px;
  color: #a62f66;
}

.guide-dot { color: #ee6da5; font-size: 18px; }
.guide-heading, .guide-status, .voice-button span, .send-button {
  display: inline-flex;
  flex-direction: column;
}
.guide-heading small, .guide-status small, .voice-button small, .send-button small {
  letter-spacing: 0;
  line-height: 1.1;
  font-size: 10px;
  font-weight: 700;
}
.guide-heading strong { font-size: 22px; line-height: 1.25; }
.guide-status { margin-left: auto; align-items: flex-end; color: #b95a84; }
.guide-status b { margin-top: 2px; font-size: 14px; }

.guide-progress {
  height: 8px;
  margin: 20px 0 14px;
  border-radius: 8px;
  background: #f8cddd;
  overflow: hidden;
}
.guide-progress span {
  display: block;
  height: 100%;
  background: #ed6fa5;
  transition: width .28s ease;
}

.guide-messages {
  flex: 1 1 auto;
  min-height: 0;
  height: auto;
  padding: 8px 4px;
  overflow-x: hidden;
  overflow-y: scroll;
  scrollbar-color: #eba5c2 transparent;
  scrollbar-width: thin;
}
.guide-message { display: flex; margin: 14px 0; }
.guide-message.user { justify-content: flex-end; }
.message-bubble {
  max-width: 84%;
  padding: 11px 16px 13px;
  display: flex;
  flex-direction: column;
  border-radius: 16px;
  line-height: 1.5;
  font-size: 16px;
}
.message-pinyin {
  margin-bottom: 3px;
  color: #b15e82;
  font-size: 11px;
  line-height: 1.25;
  letter-spacing: 0;
}
.guide-message.assistant .message-bubble {
  color: #7f2852;
  background: #ffe1ed;
  border-top-left-radius: 5px;
}
.guide-message.user .message-bubble {
  color: #fff;
  background: #df6b9d;
  border-top-right-radius: 5px;
}
.guide-message.user .message-pinyin { color: rgba(255, 255, 255, .76); }

.guide-input-area { margin-top: 8px; }
.input-hint {
  min-height: 35px;
  margin: 0 2px 6px;
  display: flex;
  flex-direction: column;
  color: #9d476f;
}
.input-hint small { font-size: 10px; line-height: 1.2; }
.input-hint span { font-size: 13px; line-height: 1.4; }
.guide-input-row, .guide-retry-row {
  display: flex;
  gap: 10px;
  align-items: stretch;
}
.guide-input-row input {
  flex: 1;
  min-width: 0;
  height: 54px;
  padding: 0 15px;
  border: 1px solid #e5a0bd;
  border-radius: 12px;
  outline: none;
  color: #6e2849;
  background: rgba(255, 255, 255, .9);
  font-size: 15px;
}
.guide-input-row input:focus {
  border-color: #ed6fa5;
  box-shadow: 0 0 0 3px rgba(237, 111, 165, .15);
}
.voice-button, .send-button {
  height: 54px;
  border: 0;
  border-radius: 12px;
  cursor: pointer;
  font-weight: 800;
}
.voice-button {
  position: relative;
  min-width: 122px;
  padding: 0 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #fff;
  background: #e95092;
  box-shadow: 0 8px 22px rgba(222, 64, 135, .34);
  animation: voice-emphasis 2.2s ease-in-out infinite;
}
.voice-button .el-icon { font-size: 24px; }
.voice-button span { align-items: flex-start; }
.voice-button b { margin-top: 2px; font-size: 14px; }
.voice-button.listening {
  background: #d72f77;
  animation: voice-listening 1s ease-in-out infinite;
}
.voice-button.cleaning { background: #b95080; animation: none; }
.send-button {
  min-width: 92px;
  padding: 0 17px;
  align-items: center;
  justify-content: center;
  color: #8f315c;
  background: #f8bfd5;
}
.send-button b { margin-top: 2px; font-size: 14px; }
.voice-button:disabled, .send-button:disabled { opacity: .52; cursor: not-allowed; animation: none; }
.guide-retry-row { justify-content: flex-end; margin-top: 12px; }
.guide-generation-actions {
  margin-top: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  color: #914268;
  font-size: 13px;
}
.enter-system-button {
  flex: 0 0 auto;
  min-width: 112px;
  height: 42px;
  padding: 0 20px;
  border: 0;
  border-radius: 10px;
  color: #fff;
  background: #df6b9d;
  box-shadow: 0 7px 18px rgba(222, 64, 135, .25);
  cursor: pointer;
  font-weight: 800;
}
.senior-guide .guide-generation-actions { color: #3276a8; }
.senior-guide .enter-system-button { background: #1689d8; box-shadow: 0 7px 18px rgba(22, 137, 216, .25); }

@keyframes voice-emphasis {
  0%, 100% { box-shadow: 0 8px 22px rgba(222, 64, 135, .3), 0 0 0 0 rgba(233, 80, 146, .28); }
  50% { box-shadow: 0 10px 28px rgba(222, 64, 135, .42), 0 0 0 8px rgba(233, 80, 146, 0); }
}
@keyframes voice-listening {
  0%, 100% { transform: scale(1); box-shadow: 0 0 0 0 rgba(215, 47, 119, .32); }
  50% { transform: scale(1.035); box-shadow: 0 0 0 9px rgba(215, 47, 119, 0); }
}

.junior-guide-character {
  width: 100%;
  height: 470px;
  display: grid;
  place-items: center;
  align-self: center;
  pointer-events: none;
}
.character-flight {
  width: min(320px, 27vw);
  height: 440px;
  display: grid;
  place-items: center;
  opacity: 0;
  transform: translate(clamp(220px, 34vw, 540px), clamp(260px, 42vh, 460px)) scale(.12) rotate(18deg);
  transform-origin: 70% 100%;
}
.entered .character-flight {
  animation: cat-arc-in 1.05s cubic-bezier(.22, .82, .2, 1.15) forwards;
}
.leaving .character-flight {
  animation: cat-arc-out .86s cubic-bezier(.55, .02, .78, .35) forwards;
}
.character-float {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  animation: cat-float 3s ease-in-out 1.08s infinite;
}
.character-float img {
  width: 100%;
  max-height: 430px;
  object-fit: contain;
  filter: drop-shadow(0 18px 22px rgba(131, 60, 91, .24));
}

@keyframes cat-arc-in {
  0% { opacity: 0; transform: translate(clamp(220px, 34vw, 540px), clamp(260px, 42vh, 460px)) scale(.12) rotate(18deg); }
  52% { opacity: 1; transform: translate(-56px, -72px) scale(1.08) rotate(-5deg); }
  74% { transform: translate(18px, 14px) scale(.97) rotate(2deg); }
  88% { transform: translate(-7px, -9px) scale(1.02) rotate(-1deg); }
  100% { opacity: 1; transform: translate(0, 0) scale(1) rotate(0); }
}
@keyframes cat-arc-out {
  0% { opacity: 1; transform: translate(0, 0) scale(1) rotate(0); }
  28% { transform: translate(-48px, -68px) scale(.9) rotate(-5deg); }
  58% { opacity: .9; transform: translate(80px, 18px) scale(.66) rotate(7deg); }
  100% { opacity: 0; transform: translate(clamp(220px, 34vw, 540px), clamp(260px, 42vh, 460px)) scale(.1) rotate(18deg); }
}
@keyframes cat-float {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-11px); }
}

.junior-guide-fade-enter-active { transition: opacity .25s ease; }
.junior-guide-fade-leave-active { transition: opacity .2s ease; }
.junior-guide-fade-enter-from, .junior-guide-fade-leave-to { opacity: 0; }

@media (max-width: 820px) {
  .junior-guide-shell {
    width: min(700px, calc(100vw - 24px));
    height: 580px;
    min-height: 0;
    grid-template-columns: 1fr;
    gap: 0;
  }
  .junior-guide-dialog {
    height: 540px;
    min-height: 540px;
    max-height: 540px;
    padding: 22px 18px 18px;
  }
  .junior-guide-character {
    position: absolute;
    right: 8px;
    top: -88px;
    width: 130px;
    height: 170px;
    z-index: 2;
  }
  .character-flight { width: 130px; height: 170px; }
  .guide-header { padding-right: 94px; }
  .guide-messages { height: auto; }
  .guide-input-row { flex-wrap: wrap; }
  .guide-input-row input { flex-basis: 100%; }
  .voice-button, .send-button { flex: 1; }
}

@media (prefers-reduced-motion: reduce) {
  .entered .character-flight, .leaving .character-flight, .character-float, .voice-button {
    animation-duration: .01ms;
    animation-iteration-count: 1;
  }
}
</style>
