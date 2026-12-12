<template>
  <div class="quiz-junior">
    <JuniorCard v-if="phase === 'form'" class="quiz-start" data-card-title="练习测试">
      <div class="mode-row">
        <button
          v-for="m in modes"
          :key="m.value"
          type="button"
          class="mode-btn"
          :class="{ active: mode === m.value }"
          @click="mode = m.value"
        >
          <span>{{ m.icon }}</span>
          <strong>{{ m.label }}</strong>
        </button>
      </div>

      <el-input
        v-model="topic"
        size="large"
        class="topic-input"
        :placeholder="inputPlaceholder"
        @keyup.enter="generate"
      />
      <button class="k-big-btn" :disabled="loading" @click="generate">
        {{ loading ? '正在出题...' : '开始 5 题小测' }}
      </button>
      <el-button link type="primary" @click="router.push('/wrong-review')">去错题复盘</el-button>
    </JuniorCard>

    <JuniorCard v-else-if="phase === 'playing'" class="question-card" data-card-title="题目练习">
      <div class="play-head">
        <span>{{ quiz.title }}</span>
        <strong>{{ qIdx + 1 }} / {{ quiz.questions.length }}</strong>
      </div>
      <el-progress :percentage="Math.round(((qIdx + 1) / quiz.questions.length) * 100)" :show-text="false" />

      <div class="q-text">{{ curQ.question }}</div>
      <div v-if="curQ.type === 'choice'" class="opt-list">
        <button
          v-for="(opt, i) in curQ.options || []"
          :key="i"
          class="opt-btn"
          :class="{ picked: myAnswer === opt }"
          @click="myAnswer = opt"
        >
          <span>{{ 'ABCD'[i] || (i + 1) }}</span>{{ opt }}
        </button>
      </div>
      <div v-else-if="curQ.type === 'judge'" class="judge-row">
        <button class="judge-btn" :class="{ picked: myAnswer === '对' }" @click="myAnswer = '对'">对</button>
        <button class="judge-btn" :class="{ picked: myAnswer === '错' }" @click="myAnswer = '错'">错</button>
      </div>
      <el-input v-else v-model="myAnswer" size="large" placeholder="写一句关键答案" @keyup.enter="nextQuestion" />

      <div class="hint-box">
        <strong>提示</strong>
        <span>先找关键词，再判断用哪个知识点。</span>
      </div>

      <button class="k-big-btn next-btn" :disabled="!String(myAnswer).trim()" @click="nextQuestion">
        {{ qIdx === quiz.questions.length - 1 ? '提交答卷' : '下一题' }}
      </button>
    </JuniorCard>

    <section v-else-if="phase === 'result'" class="result-layout">
      <JuniorCard class="result-card" data-card-title="练习结果">
        <div ref="scoreRef" class="score-chart"></div>
        <h2>正确率 {{ result.results?.length ? Math.round((correctCount / result.results.length) * 100) : 0 }}%</h2>
        <p>{{ result.encourage || '已经完成一次练习，接下来重点看错因。' }}</p>
        <div class="result-actions">
          <el-button type="primary" @click="restart">再练一次</el-button>
          <el-button v-if="route.query.planStep" type="success" @click="router.push('/')">回首页继续下一优先级</el-button>
          <el-button @click="router.push('/wrong-review')">复盘错题</el-button>
        </div>
      </JuniorCard>

      <JuniorCard data-card-title="逐题反馈">
        <div class="feedback-list">
          <article v-for="(r, i) in result.results" :key="r.questionId" class="feedback-item" :class="{ wrong: !r.correct }">
            <strong>{{ r.correct ? '答对了' : '需要复盘' }} · 第 {{ i + 1 }} 题</strong>
            <p>{{ questionText(r.questionId) }}</p>
            <p v-if="!r.correct">正确答案：{{ r.rightAnswer }}</p>
            <p class="muted">{{ r.explain }}</p>
          </article>
        </div>
      </JuniorCard>
    </section>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { topicPlaceholder } from '@/config/subjects'
import { generateQuiz, getQuiz, submitQuiz } from '@/api/quiz'
import { markJuniorPracticeDone } from '@/composables/useJuniorLearningPlan'
import { useStudyTimer } from '@/composables/useStudyTimer'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
useStudyTimer('quiz')

const modes = [
  { value: 'base', label: '基础练习', icon: '📘' },
  { value: 'solid', label: '巩固练习', icon: '🧩' },
  { value: 'wrong', label: '错题再练', icon: '📕' }
]
const mode = ref('base')
const phase = ref('form')
const topic = ref(String(route.query.topic || ''))
const loading = ref(false)
const quiz = ref(null)
const qIdx = ref(0)
const myAnswer = ref('')
const answers = ref([])
const result = ref(null)
const scoreRef = ref(null)
let scoreChart = null

const inputPlaceholder = computed(() => topicPlaceholder(userStore.currentSubject, '输入要练习的知识点'))
const curQ = computed(() => quiz.value?.questions?.[qIdx.value] || {})
const correctCount = computed(() => (result.value?.results || []).filter(r => r.correct).length)

function questionText(qid) {
  return quiz.value?.questions?.find(q => q.questionId === qid)?.question || ''
}

async function generate() {
  if (!topic.value.trim()) {
    ElMessage.warning('先输入一个主题')
    return
  }
  loading.value = true
  try {
    const data = await generateQuiz({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      topic: `${topic.value.trim()} ${modes.find(m => m.value === mode.value)?.label || ''}`,
      count: 5
    })
    if (!data?.questions?.length) {
      ElMessage.warning('题目生成失败，换个主题试试')
      return
    }
    quiz.value = data
    qIdx.value = 0
    answers.value = []
    myAnswer.value = ''
    phase.value = 'playing'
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
  const data = await submitQuiz({ quizId: quiz.value.quizId, userId: userStore.userId, answers: answers.value })
  result.value = data
  phase.value = 'result'
  userStore.setPoints(userStore.points + (data.gainedPoints || 0))
  if (route.query.planStep) {
    const marked = await markJuniorPracticeDone(userStore, String(route.query.planStep))
    if (marked) {
      ElMessage.success('当前优先级已完成，回首页继续下一步')
    } else {
      ElMessage.warning('请按当前学习路径顺序完成前面的任务')
    }
  }
  await nextTick()
  renderScoreChart()
}

function renderScoreChart() {
  if (!scoreRef.value || !result.value) return
  scoreChart?.dispose()
  scoreChart = echarts.init(scoreRef.value)
  scoreChart.setOption({
    series: [{
      type: 'gauge',
      min: 0,
      max: result.value.total || 100,
      progress: { show: true, width: 14 },
      pointer: { show: false },
      axisTick: { show: false },
      splitLine: { show: false },
      axisLabel: { show: false },
      axisLine: { lineStyle: { width: 14 } },
      detail: { formatter: '{value}分', fontSize: 30, fontWeight: 900 },
      data: [{ value: result.value.score || 0 }]
    }]
  })
}

function restart() {
  scoreChart?.dispose()
  scoreChart = null
  result.value = null
  quiz.value = null
  phase.value = 'form'
}

onMounted(async () => {
  if (route.query.quizId) {
    loading.value = true
    try {
      const data = await getQuiz(route.query.quizId, userStore.userId)
      if (!data?.questions?.length) throw new Error('测验内容为空')
      quiz.value = data
      qIdx.value = 0
      answers.value = []
      myAnswer.value = ''
      phase.value = 'playing'
    } catch (error) {
      ElMessage.error(error?.message || '打开专项练习失败')
    } finally { loading.value = false }
  } else if (route.query.auto && topic.value) generate()
})

onBeforeUnmount(() => {
  scoreChart?.dispose()
})
</script>

<style scoped lang="scss">
.quiz-junior {
  max-width: 980px;
  margin: 0 auto;
}

.quiz-start {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  text-align: center;
}

.quiz-start h1 {
  margin: 0;
}

.muted,
.result-card p {
  color: var(--text-sub);
}

.mode-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  width: 100%;
  max-width: 600px;
}

.mode-btn,
.opt-btn,
.judge-btn {
  border: 1px solid var(--border-color);
  border-radius: 14px;
  background: var(--bg-soft);
  color: var(--text-main);
  cursor: pointer;
  font-weight: 800;
}

.mode-btn {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 8px;
  padding: 13px;
}

.mode-btn.active,
.opt-btn.picked,
.judge-btn.picked {
  color: #fff;
  background: var(--primary);
}

.topic-input {
  max-width: 520px;
}

.question-card {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.play-head {
  display: flex;
  justify-content: space-between;
  font-weight: 900;
}

.q-text {
  font-size: 21px;
  font-weight: 900;
  line-height: 1.7;
  text-align: center;
}

.opt-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.opt-btn {
  min-height: 48px;
  text-align: left;
  padding: 10px 14px;
}

.opt-btn span {
  display: inline-grid;
  place-items: center;
  width: 28px;
  height: 28px;
  margin-right: 10px;
  border-radius: 50%;
  background: rgba(255,255,255,.55);
}

.judge-row {
  display: flex;
  gap: 12px;
  justify-content: center;
}

.judge-btn {
  min-width: 140px;
  min-height: 52px;
}

.hint-box {
  display: flex;
  gap: 10px;
  align-items: center;
  background: var(--bg-soft);
  border-radius: 12px;
  padding: 10px 12px;
  color: var(--text-sub);
}

.hint-box strong {
  color: var(--primary);
}

.next-btn {
  align-self: center;
}

.result-layout {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 14px;
}

.result-card {
  text-align: center;
}

.score-chart {
  width: 220px;
  height: 220px;
  margin: 0 auto;
}

.result-actions,
.feedback-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.feedback-item {
  border: 2px solid rgba(82, 196, 26, 0.66);
  border-radius: 0 16px 16px 16px;
  background: rgba(255, 255, 255, 0.16);
  padding: 12px;
}

.feedback-item.wrong {
  border-color: rgba(243, 108, 108, 0.62);
}

.feedback-item p {
  margin: 6px 0 0;
  line-height: 1.7;
}

@media (max-width: 800px) {
  .mode-row,
  .result-layout {
    grid-template-columns: 1fr;
  }
}
</style>
