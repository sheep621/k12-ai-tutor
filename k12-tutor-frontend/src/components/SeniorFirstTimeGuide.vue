<template>
  <teleport to="body">
    <transition name="senior-guide-fade">
      <div v-if="visible" class="senior-guide-overlay" :class="{ 'junior-guide': currentStage === 3 }">
        <div
          class="senior-guide-backdrop"
          @click.stop
          @pointerdown.stop
          @wheel.prevent.stop
          @touchmove.prevent.stop
        />
        <div class="senior-guide-shell" :class="{ entered, leaving }">
          <section class="senior-guide-dialog">
            <header class="guide-header">
              <div>
                <span class="guide-kicker">AI 学习画像</span>
                <h2>先认识一下你的学习情况</h2>
              </div>
              <span class="guide-status">{{ statusText }}</span>
            </header>

            <div class="guide-progress"><span :style="{ width: `${progress}%` }" /></div>

            <div ref="messageBox" class="guide-messages" aria-live="polite">
              <div v-for="(message, i) in messages" :key="i" class="guide-message" :class="message.role">
                <div class="message-bubble">{{ message.text }}</div>
              </div>
            </div>

            <footer v-if="phase === 'asking'" class="guide-compose">
              <p class="context-hint">{{ currentHint }}</p>
              <div class="compose-row">
                <el-input
                  v-model="input"
                  placeholder="请根据上方提示输入真实情况"
                  size="large"
                  autofocus
                  @keyup.enter="submitAnswer"
                />
                <el-button type="primary" size="large" :disabled="!canSubmitAnswer" @click="submitAnswer">发送</el-button>
              </div>
            </footer>

            <footer v-else-if="phase === 'failed'" class="guide-compose guide-compose--failed">
              <span>学习方案生成未完成，请从第一个问题重新开始。</span>
              <el-button type="primary" :loading="retrying" @click="restartGuide">重新开始引导</el-button>
            </footer>

            <footer v-else-if="['submitting', 'result'].includes(phase)" class="guide-compose guide-compose--generating">
              <span><i class="busy-dot" />{{ statusText }}</span>
              <el-button type="primary" @click="enterSystem">进入系统</el-button>
            </footer>

            <footer v-else class="guide-compose guide-compose--busy">
              <span class="busy-dot" />{{ statusText }}
            </footer>
          </section>

          <aside class="senior-guide-character" aria-hidden="true">
            <div class="character-flight"><img :src="guideImage" alt="" /></div>
          </aside>
        </div>
      </div>
    </transition>
  </teleport>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { getJuniorState, restartFailedJuniorOnboarding, submitJuniorOnboarding } from '@/api/junior'
import { isWorkflowSubjectAvailable } from '@/config/subjects'
import { createProfileGuideQuestions } from '@/config/profileGuideQuestions'
import { cancelTtsPlayback, speakWithTts } from '@/composables/ttsPlayer'
import stage3GuideImage from '@/assets/images/stage3-ai-guide.png'
import stage4GuideImage from '@/assets/images/stage4-ai-guide.png'

const userStore = useUserStore()
const currentStage = computed(() => Number(userStore.stage) || 4)
const isCurrentSubjectAvailable = computed(() => isWorkflowSubjectAvailable(currentStage.value, userStore.currentSubject))
const guideImage = computed(() => currentStage.value === 3 ? stage3GuideImage : stage4GuideImage)
const visible = ref(false)
const entered = ref(false)
const leaving = ref(false)
const phase = ref('checking')
const index = ref(0)
const input = ref('')
const messages = ref([])
const answers = ref({})
const messageBox = ref(null)
const retrying = ref(false)
const lastWorkflowStage = ref('')
const workflowMessageKeys = new Set()
const currentWorkflowState = ref(null)
let enterTimer = null
let closeTimer = null
let introSpeechTimer = null
let workflowPollTimer = null
let requestToken = 0

const questions = computed(() => createProfileGuideQuestions(currentStage.value, userStore.currentSubject))

const currentQuestion = computed(() => questions.value[Math.min(index.value, questions.value.length - 1)])
const currentHint = computed(() => currentQuestion.value.hint)
const canSubmitAnswer = computed(() => phase.value === 'asking' && Boolean(input.value.trim()) && isCurrentSubjectAvailable.value)
const progress = computed(() => ['submitting', 'result'].includes(phase.value) ? 100 : Math.round(index.value / questions.value.length * 100))
const statusText = computed(() => {
  if (phase.value === 'submitting') return '智能体正在准备学习方案'
  if (phase.value === 'result') return '学习方案已准备完成'
  if (phase.value === 'failed') return '生成未完成'
  return `第 ${index.value + 1} / ${questions.value.length} 题`
})

function notifyVisibility(show) {
  document.body.classList.toggle('senior-guide-open', show)
  window.dispatchEvent(new CustomEvent('senior-guide-visibility', { detail: { visible: show } }))
}

async function scrollBottom() {
  await nextTick()
  if (messageBox.value) messageBox.value.scrollTop = messageBox.value.scrollHeight
}

function stripSpeechText(text) {
  return String(text || '')
    .replace(/<[^>]+>/g, '')
    .replace(/\*\*(.*?)\*\*/g, '$1')
    .replace(/&nbsp;/g, ' ')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&')
    .replace(/\s+/g, ' ')
    .trim()
}

function cancelSpeech() {
  if (introSpeechTimer) {
    clearTimeout(introSpeechTimer)
    introSpeechTimer = null
  }
  cancelTtsPlayback()
}

function clearWorkflowPoll() {
  if (workflowPollTimer) {
    clearInterval(workflowPollTimer)
    workflowPollTimer = null
  }
}

function speakAssistantText(text, options = {}) {
  const content = stripSpeechText(text)
  if (!content) return false
  return speakWithTts(content, {
    interrupt: options.interrupt,
    rate: 1,
    pitch: 1,
    volume: 1,
    scene: 'profile_onboarding',
    onend: options.onend,
    onerror: options.onerror
  })
}

function beginEntranceSpeech(welcomeText) {
  if (introSpeechTimer) clearTimeout(introSpeechTimer)
  introSpeechTimer = setTimeout(() => {
    introSpeechTimer = null
    if (!visible.value || leaving.value || phase.value !== 'asking') return
    speakAssistantText(welcomeText, { interrupt: true })
    speakAssistantText(questions.value[0].text)
  }, 950)
}

function prepareGuidePresentation() {
  const keepCharacterPosition = visible.value && entered.value && !leaving.value
  clearTimeout(enterTimer)
  visible.value = true
  leaving.value = false
  if (keepCharacterPosition) return
  entered.value = false
  enterTimer = setTimeout(() => { entered.value = true }, 40)
}

function openGuide() {
  clearWorkflowPoll()
  cancelSpeech()
  prepareGuidePresentation()
  phase.value = 'asking'
  index.value = 0
  input.value = ''
  answers.value = {}
  workflowMessageKeys.clear()
  const welcomeText = `你好！这是我们第一次一起学习本年级的这门课。我会通过几个容易回答的小问题了解你的学习情况，然后自动准备${userStore.currentSubject}当前章节的学习路径与资源。`
  messages.value = [{ role: 'assistant', text: welcomeText }, { role: 'assistant', text: questions.value[0].text }]
  if (!isCurrentSubjectAvailable.value) {
    ElMessage({
      message: `${userStore.currentSubject}暂未开放完整学习流程，请切换其他已开放科目。`,
      type: 'warning',
      customClass: 'senior-unavailable-message',
      duration: 2600,
      showClose: true
    })
  }
  notifyVisibility(true)
  beginEntranceSpeech(welcomeText)
  scrollBottom()
}

function showWaitingGuide(state) {
  cancelSpeech()
  clearWorkflowPoll()
  prepareGuidePresentation()
  phase.value = 'submitting'
  index.value = questions.value.length
  lastWorkflowStage.value = ''
  workflowMessageKeys.clear()
  currentWorkflowState.value = state
  messages.value = [{ role: 'assistant', text: `正在后台继续准备${userStore.currentSubject}的学习画像、学习路径和章节资源。您可以进入系统，稍后刷新页面或重新登录查看。` }]
  notifyVisibility(true)
  handleWorkflowState(state)
  if (state?.workflowStage !== 'FAILED' && !isGeneratedResourceBatchComplete(state)) startWorkflowPolling()
  scrollBottom()
}

function closeGuide() {
  clearWorkflowPoll()
  cancelSpeech()
  leaving.value = true
  entered.value = false
  closeTimer = setTimeout(() => {
    visible.value = false
    leaving.value = false
    notifyVisibility(false)
  }, 760)
}

async function checkState() {
  const token = ++requestToken
  if (!userStore.isLogin || ![3, 4].includes(currentStage.value)) return
  if (!isCurrentSubjectAvailable.value) {
    // 普通页面切换到未开放科目时只保留当前页面，不启动画像引导。
    // 只有引导页已经打开时，才继续维持引导状态和禁用发送按钮。
    if (visible.value && !leaving.value) openGuide()
    return
  }
  phase.value = 'checking'
  try {
    const state = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: currentStage.value })
    if (token !== requestToken) return
    if (state?.workflowStage === 'FAILED') {
      await restartFailedJuniorOnboarding({ userId: userStore.userId, stage: currentStage.value, subject: userStore.currentSubject })
      if (token !== requestToken) return
      clearWorkflowDismissal(state)
      openGuide()
    }
    else if (!state?.onboardingCompleted) openGuide()
    else if ((['PROFILE_GENERATING', 'PATH_GENERATING', 'RESOURCE_PLANNING', 'RESOURCE_GENERATING'].includes(state.workflowStage)
      || (state.workflowStage === 'READY' && !isGeneratedResourceBatchComplete(state)))) {
      if (isWorkflowDismissed(state)) {
        visible.value = false
        notifyVisibility(false)
      } else {
        showWaitingGuide(state)
      }
    }
    else {
      clearWorkflowPoll()
      cancelSpeech()
      visible.value = false
      notifyVisibility(false)
    }
  } catch (error) {
    if (token !== requestToken || !isCurrentSubjectAvailable.value) return
    ElMessage.error(error?.message || '首次学习画像状态读取失败')
  }
}

const workflowMessages = {
  PROFILE_GENERATING: '正在生成你的当前学科学习画像。',
  PATH_GENERATING: '学习画像已经生成，正在结合教材章节规划学习路径。',
  RESOURCE_PLANNING: '学习路径已经生成，正在规划本章节的学习资源和练习。',
  RESOURCE_GENERATING: '资源方案已经完成，正在生成PPT、思维导图、视频、动画和练习。学习资源生成时间较长，大概要十分钟以上，请耐心等待。',
  READY: '学习画像、学习路径和本章节资源都准备好了！现在可以开始学习。',
  FAILED: '学习方案生成未完成，请从第一个问题重新开始引导。'
}

function handleWorkflowState(state) {
  if (!state?.workflowStage) return
  currentWorkflowState.value = state
  const signature = `${state.workflowStage}:${state.resourcePlan?.status || ''}:${state.resources?.length || 0}`
  if (signature === lastWorkflowStage.value) return
  lastWorkflowStage.value = signature
  const text = workflowMessages[state.workflowStage] || state.workflowMessage
  const messageKey = `${state.workflowStage}:${text || ''}`
  const readyToEnter = state.workflowStage === 'READY' && isGeneratedResourceBatchComplete(state)
  if (!readyToEnter && text && !workflowMessageKeys.has(messageKey)) {
    workflowMessageKeys.add(messageKey)
    messages.value.push({ role: 'assistant', text })
    scrollBottom()
  }
  if (state.workflowStage === 'READY') {
    if (!isGeneratedResourceBatchComplete(state)) {
      phase.value = 'submitting'
      messages.value.push({ role: 'assistant', text: '资源生成结果正在写入并核对，请继续停留在引导页。' })
      startWorkflowPolling()
      scrollBottom()
      return
    }
    clearWorkflowPoll()
    clearWorkflowDismissal(state)
    phase.value = 'result'
    window.dispatchEvent(new CustomEvent('junior-workflow-state', { detail: { status: 'ready', stage: currentStage.value, subject: userStore.currentSubject } }))
    let closed = false
    const finish = () => {
      if (closed) return
      closed = true
      closeGuide()
    }
    const completionText = `${text} 本章节全部学习资源已经生成完毕，现在进入系统开始学习。`
    messages.value.push({ role: 'assistant', text: completionText })
    scrollBottom()
    const spoken = speakAssistantText(completionText, { interrupt: true, onend: finish, onerror: finish })
    if (!spoken) closeTimer = setTimeout(finish, 1200)
    ElMessage.success('学习画像、路径和资源已准备完成')
    return
  }
  if (state.workflowStage === 'FAILED') {
    clearWorkflowPoll()
    phase.value = 'failed'
    speakAssistantText(text, { interrupt: true })
    return
  }
  phase.value = 'submitting'
  speakAssistantText(text, { interrupt: true })
}

function isGeneratedResourceBatchComplete(state) {
  const items = state?.resourcePlan?.items || []
  const resources = state?.resources || []
  if (state?.workflowStage !== 'READY' || state?.resourcePlan?.status !== 'COMPLETED' || !items.length) return false
  if (resources.length < items.length) return false
  return items.every(item => resources.some(resource => resource.kind === item.type && (resource.resourceId || resource.quizId)))
}

async function pollWorkflowState() {
  const subject = userStore.currentSubject
  try {
    const state = await getJuniorState({ userId: userStore.userId, subject, stage: currentStage.value })
    if (!isCurrentSubjectAvailable.value || subject !== userStore.currentSubject || !visible.value || leaving.value) return
    handleWorkflowState(state)
  } catch (error) {
    if (!isCurrentSubjectAvailable.value || subject !== userStore.currentSubject) return
    clearWorkflowPoll()
    phase.value = 'failed'
    ElMessage.error(error?.message || '学习方案状态读取失败')
  }
}

function startWorkflowPolling() {
  clearWorkflowPoll()
  pollWorkflowState()
  workflowPollTimer = setInterval(pollWorkflowState, 1400)
}

async function submitAnswer() {
  const value = input.value.trim()
  if (!isCurrentSubjectAvailable.value || !value || phase.value !== 'asking') return
  const question = currentQuestion.value
  answers.value[question.key] = value
  messages.value.push({ role: 'user', text: value })
  input.value = ''
  index.value += 1
  if (index.value < questions.value.length) {
    messages.value.push({ role: 'assistant', text: questions.value[index.value].text })
    speakAssistantText(questions.value[index.value].text, { interrupt: true })
    scrollBottom()
    return
  }

  phase.value = 'submitting'
  const submittingText = '收到。我会在后台依次生成画像、规划完整章节路径、规划并生成学习资源。学习资源生成时间较长，大概要十分钟以上，请耐心等待。'
  messages.value.push({ role: 'assistant', text: submittingText })
  messages.value.push({ role: 'assistant', text: '您可以现在进入系统，等十分钟左右刷新页面或重新登录，查看学习资源情况，或者耐心等待学习资源生成完成后进入系统。' })
  speakAssistantText(submittingText, { interrupt: true })
  scrollBottom()
  const subject = userStore.currentSubject
  try {
    const state = await submitJuniorOnboarding({
      userId: userStore.userId,
      stage: currentStage.value,
      subject,
      textbook: userStore.textbook || '人教版教材',
      answers: answers.value
    })
    if (!isCurrentSubjectAvailable.value || subject !== userStore.currentSubject) return
    lastWorkflowStage.value = ''
    handleWorkflowState(state)
    startWorkflowPolling()
  } catch (error) {
    if (!isCurrentSubjectAvailable.value || subject !== userStore.currentSubject) return
    phase.value = 'asking'
    index.value = questions.value.length - 1
    ElMessage.error(error?.message || '画像提交失败，请重试')
  }
}

function enterSystem() {
  rememberWorkflowDismissal(currentWorkflowState.value)
  closeGuide()
  ElMessage.info('学习资源将在后台继续生成，十分钟左右可刷新页面或重新登录查看。')
}

function workflowDismissKey(state = currentWorkflowState.value) {
  const chapterSeq = Number(state?.chapterSeq) || 1
  return `k12-guide-dismissed:${userStore.userId}:${currentStage.value}:${userStore.currentSubject}:${chapterSeq}`
}

function rememberWorkflowDismissal(state) {
  if (typeof window === 'undefined') return
  window.localStorage.setItem(workflowDismissKey(state), String(Date.now()))
}

function isWorkflowDismissed(state) {
  if (typeof window === 'undefined') return false
  const key = workflowDismissKey(state)
  const dismissedAt = Number(window.localStorage.getItem(key))
  if (!Number.isFinite(dismissedAt) || Date.now() - dismissedAt > 2 * 60 * 60 * 1000) {
    window.localStorage.removeItem(key)
    return false
  }
  return true
}

function clearWorkflowDismissal(state) {
  if (typeof window === 'undefined') return
  window.localStorage.removeItem(workflowDismissKey(state))
}

async function restartGuide() {
  if (!isCurrentSubjectAvailable.value || retrying.value) return
  retrying.value = true
  const subject = userStore.currentSubject
  try {
    clearWorkflowDismissal(currentWorkflowState.value)
    const state = await restartFailedJuniorOnboarding({ userId: userStore.userId, stage: currentStage.value, subject })
    if (!isCurrentSubjectAvailable.value || subject !== userStore.currentSubject) return
    clearWorkflowDismissal(state)
    openGuide()
  } catch (error) {
    if (!isCurrentSubjectAvailable.value || subject !== userStore.currentSubject) return
    phase.value = 'failed'
    ElMessage.error(error?.message || '重新开始引导失败，请刷新页面后重试')
  } finally {
    retrying.value = false
  }
}

watch(
  () => [userStore.userId, currentStage.value, userStore.currentSubject],
  () => checkState(),
  { immediate: true }
)

onBeforeUnmount(() => {
  requestToken += 1
  clearTimeout(enterTimer)
  clearTimeout(closeTimer)
  clearWorkflowPoll()
  cancelSpeech()
  notifyVisibility(false)
})
</script>

<style scoped lang="scss">
.senior-guide-overlay { display: contents; pointer-events: none; }
.senior-guide-backdrop { position: fixed; z-index: 5200; inset: 0; background: rgba(220, 238, 255, .16); backdrop-filter: blur(5px) saturate(1.08); pointer-events: auto; }
:global(body.senior-guide-open) { overflow: hidden; }
.senior-guide-shell { position: fixed; z-index: 5202; top: 50%; left: 50%; width: min(1120px, 94vw); display: grid; grid-template-columns: minmax(520px, 650px) 1fr; align-items: center; gap: 36px; pointer-events: none; transform: translate(-50%, -50%); }
.senior-guide-dialog { height: 610px; display: flex; flex-direction: column; overflow: hidden; background: rgba(247, 252, 255, .93); border: 1px solid rgba(65, 145, 225, .42); box-shadow: 0 24px 70px rgba(41, 91, 145, .28); border-radius: 12px; pointer-events: auto; }
.guide-header { min-height: 84px; padding: 18px 22px 14px; display: flex; align-items: center; justify-content: space-between; gap: 16px; border-bottom: 1px solid rgba(52, 125, 200, .18); background: linear-gradient(115deg, rgba(225, 242, 255, .92), rgba(255,255,255,.88)); }
.guide-kicker { color: #2379ca; font-size: 12px; font-weight: 800; }
.guide-header h2 { margin: 4px 0 0; color: #153d64; font-size: 21px; letter-spacing: 0; }
.guide-status { padding: 6px 10px; color: #176db7; background: #e7f4ff; border: 1px solid #b9dcf8; border-radius: 6px; font-size: 12px; font-weight: 700; white-space: nowrap; }
.guide-progress { height: 3px; background: rgba(49, 126, 202, .12); flex: 0 0 auto; }
.guide-progress span { display: block; height: 100%; background: linear-gradient(90deg, #2c8bdd, #67b8f1); transition: width .3s ease; }
.guide-messages { flex: 1; min-height: 0; overflow-y: auto; padding: 20px 22px; scroll-behavior: smooth; }
.guide-message { display: flex; margin-bottom: 13px; }
.guide-message.user { justify-content: flex-end; }
.message-bubble { max-width: 82%; padding: 11px 14px; border-radius: 8px; color: #244866; line-height: 1.65; background: #edf7ff; border: 1px solid #d0e9fb; }
.guide-message.user .message-bubble { color: #fff; background: #338bd2; border-color: #338bd2; }
.guide-compose { flex: 0 0 116px; padding: 12px 22px 16px; border-top: 1px solid rgba(52, 125, 200, .18); background: rgba(250,253,255,.95); }
.context-hint { margin: 0 0 9px; color: #537792; font-size: 12px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.compose-row { display: grid; grid-template-columns: 1fr auto; gap: 10px; }
.guide-compose--busy { display: flex; align-items: center; justify-content: center; color: #2379ca; font-weight: 700; }
.guide-compose--generating {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  color: #2379ca;
  font-weight: 700;
}
.guide-compose--generating > span { display: flex; align-items: center; min-width: 0; }
.guide-compose--failed { display: flex; align-items: center; justify-content: space-between; gap: 14px; color: #b54a58; font-weight: 700; }
.busy-dot { width: 9px; height: 9px; margin-right: 9px; border-radius: 50%; background: #338bd2; box-shadow: 0 0 0 0 rgba(51,139,210,.4); animation: busyPulse 1.4s infinite; }
.senior-guide-character { height: 610px; display: flex; align-items: center; justify-content: center; pointer-events: none; }
.character-flight { width: min(390px, 32vw); transform: translate(44vw, 36vh) scale(.18) rotate(18deg); opacity: 0; transform-origin: 80% 100%; transition: transform .82s cubic-bezier(.18,.86,.28,1.18), opacity .25s ease; }
.entered .character-flight { transform: translate(0, 0) scale(1) rotate(0); opacity: 1; }
.leaving .character-flight { transform: translate(44vw, 36vh) scale(.12) rotate(16deg); opacity: 0; transition-timing-function: cubic-bezier(.65,-.25,.82,.2); }
.character-flight img { display: block; width: 100%; max-height: 540px; object-fit: contain; filter: drop-shadow(0 22px 24px rgba(24,65,105,.24)); animation: characterFloat 3.4s ease-in-out infinite; }
.senior-guide-fade-enter-active, .senior-guide-fade-leave-active { transition: opacity .25s ease; }
.senior-guide-fade-enter-from, .senior-guide-fade-leave-to { opacity: 0; }
@keyframes characterFloat { 0%,100% { transform: translateY(0); } 50% { transform: translateY(-12px); } }
@keyframes busyPulse { 70% { box-shadow: 0 0 0 9px rgba(51,139,210,0); } 100% { box-shadow: 0 0 0 0 rgba(51,139,210,0); } }
:global(.senior-unavailable-message) { z-index: 5300 !important; }
.junior-guide .senior-guide-backdrop { background: rgba(232, 249, 232, .14); }
.junior-guide .senior-guide-dialog { background: rgba(248, 255, 248, .93); border-color: rgba(82, 196, 26, .38); box-shadow: 0 24px 70px rgba(65, 135, 75, .22); }
.junior-guide .guide-header { background: linear-gradient(115deg, rgba(236, 250, 232, .94), rgba(255, 255, 255, .88)); border-bottom-color: rgba(82, 196, 26, .18); }
.junior-guide .guide-kicker, .junior-guide .guide-header h2, .junior-guide .guide-compose--busy, .junior-guide .guide-compose--generating { color: #389e0d; }
.junior-guide .guide-status { color: #328b11; background: #effbe9; border-color: #b7e3a5; }
.junior-guide .guide-progress span { background: linear-gradient(90deg, #52c41a, #95de64); }
.junior-guide .message-bubble { color: #356044; background: #f1faed; border-color: #d0edc4; }
.junior-guide .guide-message.user .message-bubble { color: #fff; background: #52c41a; border-color: #52c41a; }
.junior-guide .busy-dot { background: #52c41a; }
@media (max-width: 850px) { .senior-guide-shell { grid-template-columns: 1fr; width: 94vw; } .senior-guide-dialog { height: min(610px, 82vh); } .senior-guide-character { position: absolute; right: -30px; top: -90px; height: 170px; opacity: .35; } .character-flight { width: 150px; } }
</style>
