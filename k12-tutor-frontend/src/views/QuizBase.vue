<!--
  练习测试基础版 (stage3 及以下)
  - 生成练习 + 错题本
  - 保留原有答题逻辑和逐题解析
  - 不使用高中玻璃风
-->
<template>
  <div class="quiz-page">
    <div v-if="showFireworks" class="quiz-fireworks" aria-hidden="true">
      <span v-for="i in 3" :key="i" class="quiz-firework-burst" :style="{ '--delay': `${(i - 1) * .14}s` }"></span>
    </div>
    <el-tabs v-model="tab" class="quiz-tabs">
      <el-tab-pane label="✏️ 练习测验" name="quiz" />
      <el-tab-pane label="📕 错题本" name="wrongbook" />
    </el-tabs>

    <!-- 错题本 -->
    <div v-if="tab === 'wrongbook'" v-loading="wrongLoading" class="wrong-list">
      <el-empty v-if="!wrongLoading && !wrongs.length" description="太棒了, 暂无错题!" />
      <div v-for="w in wrongs" :key="w.questionId" class="k-card wrong-item">
        <div class="wrong-q">❓ {{ w.question }}</div>
        <div class="wrong-row"><span class="tag bad">我的答案</span>{{ w.myAnswer || '(未作答)' }}</div>
        <div class="wrong-row"><span class="tag good">正确答案</span>{{ w.rightAnswer }}</div>
        <div class="wrong-explain k-sub">💡 {{ w.explain }}</div>
        <div class="wrong-meta k-sub">主题: {{ w.topic }} · {{ (w.createdAt || '').slice(0, 10) }}</div>
      </div>
    </div>

    <template v-else>
      <!-- 出题表单 -->
      <div v-if="phase === 'form'" class="gen-card k-card">
        <div class="gen-emoji k-bounce">🎮</div>
        <h2 class="gen-title">生成主题测验</h2>
        <el-input v-model="topic" size="large" class="gen-input"
          :placeholder="inputPlaceholder" @keyup.enter="generate" />
        <el-radio-group v-model="count">
          <el-radio-button :value="3">3题</el-radio-button>
          <el-radio-button :value="5">5题</el-radio-button>
          <el-radio-button :value="8">8题</el-radio-button>
        </el-radio-group>
        <button class="k-big-btn" :disabled="loading" @click="generate">
          {{ loading ? '🎲 正在出题...' : '🎲 开始挑战' }}
        </button>
      </div>

      <!-- 逐题作答 -->
      <div v-else-if="phase === 'playing'" class="play-area">
        <div class="play-head">
          <span class="play-title">{{ quiz.title }}</span>
          <span class="play-progress">{{ qIdx + 1 }} / {{ quiz.questions.length }}</span>
        </div>
        <el-progress :percentage="Math.round(((qIdx + 1) / quiz.questions.length) * 100)" :show-text="false" class="q-progress" />

        <div class="q-card k-card">
          <div class="q-emoji" v-if="curQ.emoji">{{ curQ.emoji }}</div>
          <div class="q-text">{{ curQ.question }}</div>

          <div v-if="curQ.type === 'choice'" class="opt-list">
            <button v-for="(opt, i) in curQ.options || []" :key="i" class="opt-btn"
              :class="{ picked: myAnswer === opt }" @click="myAnswer = opt">
              <span class="opt-label">{{ 'ABCD'[i] || (i + 1) }}</span> {{ opt }}
            </button>
          </div>

          <div v-else-if="curQ.type === 'judge'" class="judge-row">
            <button class="judge-btn yes" :class="{ picked: myAnswer === '对' }" @click="myAnswer = '对'">✔️ 对</button>
            <button class="judge-btn no" :class="{ picked: myAnswer === '错' }" @click="myAnswer = '错'">❌ 错</button>
          </div>

          <el-input v-else v-model="myAnswer" size="large" placeholder="在这里写答案~" @keyup.enter="nextQuestion" />

          <button class="k-big-btn next-btn" :disabled="!String(myAnswer).trim()" @click="nextQuestion">
            {{ qIdx === quiz.questions.length - 1 ? '🏁 提交答卷' : '下一题 ➡️' }}
          </button>
        </div>
      </div>

      <!-- 结果页 -->
      <div v-else-if="phase === 'result'" class="result-area">
        <div class="k-card result-card">
          <div ref="scoreRef" class="score-chart" />
          <div v-if="passedForKids" class="gained">🏅 获得积分 +{{ result.gainedPoints }}</div>
          <div class="encourage">{{ passedForKids ? (result.encourage || '继续保持, 稳步提升!') : retryMessage }}</div>
          <div class="rate k-sub">
            正确率 {{ result.results?.length ? Math.round((correctCount / result.results.length) * 100) : 0 }}%
          </div>
          <div class="result-ops">
            <el-button type="primary" size="large" @click="restart">🔁 再来一局</el-button>
            <el-button size="large" @click="router.push('/')">🏠 回首页</el-button>
          </div>
        </div>

        <div class="analysis">
          <div v-for="(r, i) in result.results" :key="r.questionId" class="k-card ana-item"
            :class="{ wrong: !r.correct }">
            <div class="ana-q">
              <span :class="r.correct ? 'ok-mark' : 'bad-mark'">{{ r.correct ? '✔' : '✘' }}</span>
              {{ i + 1 }}. {{ questionText(r.questionId) }}
            </div>
            <div v-if="!r.correct" class="ana-row">正确答案: <b>{{ r.rightAnswer }}</b></div>
            <div class="ana-explain k-sub">💡 {{ r.explain }}</div>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, nextTick, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { topicPlaceholder } from '@/config/subjects'
import { generateQuiz, submitQuiz, getQuiz, getWrongbook } from '@/api/quiz'
import { markJuniorProgress } from '@/api/junior'
import { useStudyTimer } from '@/composables/useStudyTimer'
import { markJuniorPracticeDone } from '@/composables/useJuniorLearningPlan'
import { speakWithTts } from '@/composables/ttsPlayer'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
useStudyTimer('quiz')

const tab = ref(route.query.tab === 'wrongbook' ? 'wrongbook' : 'quiz')
const phase = ref('form')
const topic = ref(String(route.query.topic || ''))
const count = ref(5)
const loading = ref(false)
const quiz = ref(null)
const qIdx = ref(0)
const myAnswer = ref('')
const answers = ref([])
const result = ref(null)
const scoreRef = ref(null)
const wrongs = ref([])
const wrongLoading = ref(false)
const showFireworks = ref(false)
let scoreChart = null

const curQ = computed(() => quiz.value?.questions?.[qIdx.value] || {})
const correctCount = computed(() => (result.value?.results || []).filter(r => r.correct).length)
const passedForKids = computed(() => {
  const total = result.value?.results?.length || 0
  return total > 0 && correctCount.value * 100 >= total * 60
})
const retryMessage = '请继续学习本节内容后再练习一次'

const inputPlaceholder = computed(() =>
  topicPlaceholder(userStore.currentSubject, '输入测验主题'))

function questionText(qid) {
  return quiz.value?.questions?.find(q => q.questionId === qid)?.question || ''
}

async function generate() {
  if (!topic.value.trim()) {
    ElMessage.warning('先输入主题吧~')
    return
  }
  loading.value = true
  try {
    const data = await generateQuiz({
      userId: userStore.userId, stage: userStore.stage,
      topic: topic.value.trim(), count: count.value,
      subject: userStore.currentSubject
    })
    if (!data?.questions?.length) {
      ElMessage.warning('题目生成失败, 换个主题试试')
      return
    }
    quiz.value = data
    qIdx.value = 0
    answers.value = []
    myAnswer.value = ''
    phase.value = 'playing'
  } catch (e) { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

async function loadExistingQuiz() {
  if (!route.query.quizId) return false
  loading.value = true
  try {
    const data = await getQuiz(String(route.query.quizId), userStore.userId)
    if (!data?.questions?.length) return false
    quiz.value = data
    topic.value = String(data.topic || data.title || topic.value)
    qIdx.value = 0
    answers.value = []
    myAnswer.value = ''
    phase.value = 'playing'
    return true
  } catch {
    return false
  } finally {
    loading.value = false
  }
}

async function nextQuestion() {
  if (!String(myAnswer.value).trim()) return
  answers.value.push({ questionId: curQ.value.questionId, answer: String(myAnswer.value).trim() })
  myAnswer.value = ''
  if (qIdx.value < quiz.value.questions.length - 1) {
    qIdx.value++
    return
  }
  try {
    const data = await submitQuiz({ quizId: quiz.value.quizId, userId: userStore.userId, answers: answers.value })
    result.value = data
    phase.value = 'result'
    if (passedForKids.value) {
      userStore.setPoints(userStore.points + (data.gainedPoints || 0))
      celebrateQuiz()
      if (userStore.stage === 2 && route.query.planStep) {
        const marked = await markJuniorPracticeDone(userStore, String(route.query.planStep))
        if (marked) {
          ElMessage.success('习题完成，回首页继续下一站。')
        } else {
          ElMessage.warning('请按闯关顺序完成前面的学习和练习。')
        }
      }
      if (userStore.stage === 1 && route.query.planStep) {
        try {
          await markJuniorProgress({
            userId: userStore.userId,
            stage: 1,
            subject: userStore.currentSubject,
            kind: 'game',
            resourceKey: String(route.query.planStep)
          })
        } catch {
          ElMessage.info('测试已完成，完成绘本后系统会同步本单元进度。')
        }
      }
    } else if (userStore.stage === 1 || userStore.stage === 2) {
      speakWithTts(retryMessage, {
        interrupt: true,
        rate: 0.92,
        pitch: 1.1,
        volume: 1
      })
    }
    await nextTick()
    renderScoreChart()
  } catch (e) { /* 拦截器已提示 */ }
}

function celebrateQuiz() {
  showFireworks.value = true
  playCelebrationSound()
  setTimeout(() => { showFireworks.value = false }, 1800)
}

function playCelebrationSound() {
  try {
    const AudioCtx = window.AudioContext || window.webkitAudioContext
    if (!AudioCtx) return
    const context = new AudioCtx()
    const notes = [523.25, 659.25, 783.99, 1046.5]
    notes.forEach((frequency, index) => {
      const oscillator = context.createOscillator()
      const gain = context.createGain()
      const start = context.currentTime + index * .12
      oscillator.type = 'triangle'
      oscillator.frequency.setValueAtTime(frequency, start)
      gain.gain.setValueAtTime(.0001, start)
      gain.gain.exponentialRampToValueAtTime(.2, start + .025)
      gain.gain.exponentialRampToValueAtTime(.0001, start + .22)
      oscillator.connect(gain)
      gain.connect(context.destination)
      oscillator.start(start)
      oscillator.stop(start + .24)
    })
    setTimeout(() => context.close?.(), 900)
  } catch {
    // Audio playback must never interrupt quiz submission or result rendering.
  }
}

function renderScoreChart() {
  if (!scoreRef.value || !result.value) return
  scoreChart = echarts.init(scoreRef.value)
  const score = result.value.score || 0
  const total = result.value.total || 100
  scoreChart.setOption({
    series: [{
      type: 'gauge', startAngle: 90, endAngle: -270,
      min: 0, max: total, progress: { show: true, width: 16, roundCap: true },
      pointer: { show: false }, axisLine: { lineStyle: { width: 16 } },
      axisTick: { show: false }, splitLine: { show: false }, axisLabel: { show: false },
      detail: {
        valueAnimation: true, fontSize: 40, fontWeight: 800, offsetCenter: [0, 0],
        formatter: `{value}分`, color: 'inherit'
      },
      data: [{ value: score }]
    }]
  })
}

function restart() {
  scoreChart?.dispose()
  scoreChart = null
  quiz.value = null
  result.value = null
  phase.value = 'form'
}

async function loadWrongbook() {
  wrongLoading.value = true
  try {
    wrongs.value = (await getWrongbook(userStore.userId)) || []
  } catch (e) { /* 拦截器已提示 */ } finally {
    wrongLoading.value = false
  }
}

watch(tab, (t) => { if (t === 'wrongbook') loadWrongbook() })

onMounted(() => {
  if (tab.value === 'wrongbook') loadWrongbook()
  else if (route.query.auto && route.query.quizId) {
    loadExistingQuiz().then(loaded => {
      if (!loaded && topic.value) generate()
    })
  } else if (route.query.auto && topic.value) generate()
})

onBeforeUnmount(() => {
  scoreChart?.dispose()
})
</script>

<style scoped lang="scss">
.quiz-page { max-width: 820px; margin: 0 auto; padding: 0 16px 30px; }
.quiz-fireworks {
  position: fixed;
  inset: 0;
  z-index: 3100;
  pointer-events: none;
  overflow: hidden;
}
.quiz-firework-burst {
  position: absolute;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: #fff8aa;
  box-shadow:
    0 -74px #fff5a0,
    52px -52px #ff9dc8,
    74px 0 #9cecff,
    52px 52px #c9b4ff,
    0 74px #ffb55f,
    -52px 52px #90f0c5,
    -74px 0 #ffe579,
    -52px -52px #ff91b7;
  opacity: 0;
  transform: scale(.08);
  animation: quiz-firework-burst 1.45s ease-out var(--delay, 0s) forwards;
}
.quiz-firework-burst:nth-child(1) { left: 26%; top: 32%; }
.quiz-firework-burst:nth-child(2) { left: 52%; top: 20%; }
.quiz-firework-burst:nth-child(3) { left: 77%; top: 39%; }
@keyframes quiz-firework-burst {
  0% { opacity: 0; transform: scale(.08); }
  20% { opacity: 1; }
  82% { opacity: .95; }
  100% { opacity: 0; transform: scale(1.06); }
}
.quiz-tabs { margin-top: 0; }

.gen-card { text-align: center; padding: 44px 32px; display: flex; flex-direction: column; gap: 18px; align-items: center; }
.gen-emoji { font-size: 72px; }
.gen-title { margin: 0; font-size: var(--font-title); }
.gen-input { max-width: 460px; }

.play-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.play-title { font-weight: 800; font-size: calc(var(--font-base) + 3px); }
.play-progress { font-weight: 800; color: var(--primary); }
.q-progress { margin-bottom: 16px; }

.q-card { display: flex; flex-direction: column; gap: 20px; padding: 30px; }
.q-emoji { font-size: 52px; text-align: center; }
.q-text { font-size: calc(var(--font-base) + 6px); font-weight: 800; line-height: 1.6; text-align: center; }

.opt-list { display: flex; flex-direction: column; gap: 12px; }
.opt-btn {
  min-height: var(--btn-height); border: 3px solid var(--border-color); border-radius: var(--radius-sm);
  background: var(--bg-card); color: var(--text-main); font-size: var(--font-base); font-weight: 700;
  cursor: pointer; text-align: left; padding: 10px 18px; transition: all 0.15s;
  &:hover { border-color: var(--primary-light); transform: translateX(4px); }
  &.picked { border-color: var(--primary); background: var(--bg-soft); }
}
.opt-label {
  display: inline-block; width: 30px; height: 30px; line-height: 30px; text-align: center;
  border-radius: 50%; background: var(--primary); color: #fff; margin-right: 10px;
}

.judge-row { display: flex; gap: 20px; justify-content: center; }
.judge-btn {
  flex: 1; max-width: 220px; height: calc(var(--btn-height) + 16px); border: none; cursor: pointer;
  border-radius: var(--radius-sm); font-size: calc(var(--font-base) + 6px); font-weight: 800; color: #fff;
  transition: transform 0.15s; box-shadow: var(--shadow);
  &.yes { background: var(--success); }
  &.no { background: #f36c6c; }
  &:hover { transform: scale(1.05); }
  &.picked { outline: 4px solid var(--primary); transform: scale(1.05); }
}
.next-btn { align-self: center; min-width: 220px; }
.k-big-btn:disabled { background: #ccc; cursor: not-allowed; box-shadow: none; transform: none; }

.result-card { text-align: center; padding: 30px; display: flex; flex-direction: column; align-items: center; gap: 10px; }
.score-chart { width: 220px; height: 220px; }
.gained { font-size: calc(var(--font-base) + 4px); font-weight: 800; color: var(--primary); }
.encourage { font-weight: 800; font-size: calc(var(--font-base) + 2px); }
.result-ops { margin-top: 10px; }

.analysis { margin-top: 18px; display: flex; flex-direction: column; gap: 12px; }
.ana-item { padding: 16px 20px; &.wrong { border-left: 5px solid #f36c6c; } }
.ana-q { font-weight: 700; margin-bottom: 6px; }
.ok-mark { color: var(--success); font-weight: 800; margin-right: 6px; }
.bad-mark { color: #f36c6c; font-weight: 800; margin-right: 6px; }
.ana-row { margin: 4px 0; }

.wrong-list { display: flex; flex-direction: column; gap: 12px; }
.wrong-item { padding: 16px 20px; }
.wrong-q { font-weight: 800; margin-bottom: 8px; }
.wrong-row { margin: 4px 0; }
.tag {
  display: inline-block; padding: 2px 10px; border-radius: 999px; color: #fff;
  font-size: 12px; font-weight: 700; margin-right: 8px;
  &.bad { background: #f36c6c; }
  &.good { background: var(--success); }
}
.wrong-explain { margin-top: 6px; }
.wrong-meta { margin-top: 6px; font-size: 12px; }
</style>
