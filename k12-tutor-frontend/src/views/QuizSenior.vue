<!--
  高中练习测试页
  - 展示形式对齐资源集合: 筛选栏 + 卡片网格 + 详情/作答区
  - 错题统一从首页错题速查进入学习评估页
  - 编程题只展示练习模板与任务说明, 不提供在线调试环境
-->
<template>
  <div class="quiz-senior-page" :class="{ 'junior-quiz-page': userStore.stage === 3 }">
    <FrostGlassCard v-if="phase === 'list'" class="practice-section">
      <header class="practice-section-head">
        <div>
          <h2>练习集合</h2>
          <p>按当前学科整理测验与编程练习，错题复盘统一从首页错题速查进入。</p>
        </div>
      </header>

      <div class="filter-row">
        <el-tabs v-model="curType" class="type-tabs">
          <el-tab-pane v-for="t in typeTabs" :key="t.value" :label="t.label" :name="t.value" />
        </el-tabs>
        <el-input
          v-model="keyword"
          class="keyword-input"
          placeholder="搜索主题或编程题"
          clearable
          size="default"
        />
      </div>

      <div class="practice-scope-tabs" role="tablist">
        <button type="button" :class="{ active: practiceScope === 'current' }" @click="practiceScope = 'current'">
          当前资源 <b>{{ currentPracticeCount }}</b>
        </button>
        <button type="button" :class="{ active: practiceScope === 'history' }" @click="practiceScope = 'history'">
          历史资源 <b>{{ historyPracticeItems.length }}</b>
        </button>
      </div>

      <div v-loading="tplLoading" class="res-grid">
        <article
          v-for="item in displayPracticeItems"
          :key="item.id"
          class="res-card senior-glass senior-glass-hover"
          :class="{ 'is-historical': item.historical, 'is-done': item.workflowItem?.completed }"
          @click="openPractice(item)"
        >
          <span
            v-if="item.subject"
            class="subject-badge"
            :style="{ background: getSubjectMeta(item.subject).color }"
            :title="item.subject"
          >
            {{ getSubjectMeta(item.subject).emoji }}
          </span>
          <div class="res-cover">{{ item.coverEmoji }}</div>
          <div class="res-title">{{ practiceCardTitle(item) }}</div>
          <div class="res-meta">
            <el-tag size="small" :type="item.kind === 'quiz' ? 'success' : 'warning'">
              {{ item.kind === 'quiz' ? '测试题' : '编程题' }}
            </el-tag>
          </div>
          <span v-if="userStore.stage !== 3" class="k-sub res-topic">{{ item.topic }}</span>
        </article>
        <el-empty
          v-if="!tplLoading && !displayPracticeItems.length"
          :description="practiceScope === 'history' ? '暂无历史练习资源' : '暂无当前练习资源'"
          style="grid-column: 1 / -1"
        />
      </div>
    </FrostGlassCard>

    <FrostGlassCard v-else-if="phase === 'form'" class="practice-workspace">
      <header class="workspace-head">
        <div>
          <h2>生成主题测验</h2>
          <p>输入要检测的知识点，系统会生成选择、判断或简答题。</p>
        </div>
        <el-button @click="backToList">返回练习集合</el-button>
      </header>

      <div class="gen-card">
        <div class="gen-emoji">🎮</div>
        <h2 class="gen-title">选择主题与题量</h2>
        <el-input
          v-model="topic"
          size="large"
          class="gen-input"
          :placeholder="inputPlaceholder"
          @keyup.enter="generate"
        />
        <el-radio-group v-model="count">
          <el-radio-button :value="3">3题</el-radio-button>
          <el-radio-button :value="5">5题</el-radio-button>
          <el-radio-button :value="8">8题</el-radio-button>
        </el-radio-group>
        <button class="k-big-btn" :disabled="loading" @click="generate">
          {{ loading ? '正在出题...' : '开始挑战' }}
        </button>
      </div>
    </FrostGlassCard>

    <FrostGlassCard v-else-if="phase === 'code-detail'" class="practice-workspace code-detail-workspace">
      <header class="workspace-head">
        <div>
          <h2>{{ cleanSectionTitle(selectedCode?.title) || '编程练习' }}</h2>
          <p>{{ selectedCode?.template?.description || '阅读左侧题目要求，在线完成编程实现。' }}</p>
        </div>
        <el-button @click="backToList">返回练习集合</el-button>
      </header>

      <ProgrammingWorkspace
        :task="selectedCode?.template || {}"
        :resource-id="selectedCode?.workflowItem?.resourceId"
        :workflow="Boolean(selectedCode?.workflowItem)"
        :resource-key="selectedCode?.workflowItem?.resourceKey || ''"
        :plan-step="selectedCode?.workflowItem?.planStep || ''"
        @back="backToList"
        @completed="handleCodeCompleted"
      />
    </FrostGlassCard>

    <FrostGlassCard v-else-if="phase === 'playing'" class="practice-workspace">
      <div class="play-head">
        <span class="play-title">{{ quiz.title }}</span>
        <span class="play-progress">{{ qIdx + 1 }} / {{ quiz.questions.length }}</span>
      </div>
      <el-progress
        :percentage="Math.round(((qIdx + 1) / quiz.questions.length) * 100)"
        :show-text="false"
        class="q-progress"
      />

      <div class="q-card">
        <div class="q-emoji" v-if="curQ.emoji">{{ curQ.emoji }}</div>
        <div class="q-text">{{ curQ.question }}</div>

        <div v-if="curQ.type === 'choice'" class="opt-list">
          <button
            v-for="(opt, i) in curQ.options || []"
            :key="i"
            class="opt-btn"
            :class="{ picked: myAnswer === opt }"
            @click="myAnswer = opt"
          >
            <span class="opt-label">{{ 'ABCD'[i] || (i + 1) }}</span>{{ opt }}
          </button>
        </div>

        <div v-else-if="curQ.type === 'judge'" class="judge-row">
          <button class="judge-btn yes" :class="{ picked: myAnswer === '对' }" @click="myAnswer = '对'">对</button>
          <button class="judge-btn no" :class="{ picked: myAnswer === '错' }" @click="myAnswer = '错'">错</button>
        </div>

        <el-input
          v-else
          v-model="myAnswer"
          size="large"
          placeholder="在这里写答案"
          @keyup.enter="nextQuestion"
        />

        <button class="k-big-btn next-btn" :disabled="!String(myAnswer).trim()" @click="nextQuestion">
          {{ qIdx === quiz.questions.length - 1 ? '提交答卷' : '下一题' }}
        </button>
      </div>
    </FrostGlassCard>

    <FrostGlassCard v-else-if="phase === 'result'" class="practice-workspace">
      <header class="workspace-head">
        <div>
          <h2>练习结果</h2>
          <p>错题将汇总到首页错题速查入口，由学习评估页统一分析。</p>
        </div>
        <el-button @click="backToList">返回练习集合</el-button>
      </header>

      <div class="result-area">
        <div class="result-card">
          <div ref="scoreRef" class="score-chart" />
          <div class="gained">获得积分 +{{ result.gainedPoints }}</div>
          <div class="encourage">{{ result.encourage || '继续保持, 稳步提升!' }}</div>
          <div class="rate k-sub">
            正确率 {{ result.results?.length ? Math.round((correctCount / result.results.length) * 100) : 0 }}%
          </div>
          <div class="result-ops">
            <el-button type="primary" size="large" @click="restart">再来一局</el-button>
            <el-button size="large" @click="backToList">返回集合</el-button>
          </div>
        </div>

        <div class="analysis">
          <div
            v-for="(r, i) in result.results"
            :key="r.questionId"
            class="ana-item"
            :class="{ wrong: !r.correct }"
          >
            <div class="ana-q">
              <span :class="r.correct ? 'ok-mark' : 'bad-mark'">{{ r.correct ? '✔' : '✘' }}</span>
              {{ i + 1 }}. {{ questionText(r.questionId) }}
            </div>
            <div v-if="!r.correct" class="ana-row">正确答案: <b>{{ r.rightAnswer }}</b></div>
            <div class="ana-explain k-sub">💡 {{ r.explain }}</div>
          </div>
        </div>
      </div>
    </FrostGlassCard>
  </div>
</template>

<script setup>
import { ref, computed, nextTick, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { getSubjects, getSubjectMeta, topicPlaceholder } from '@/config/subjects'
import { generateQuiz, getQuiz, submitQuiz } from '@/api/quiz'
import { getJuniorState, markJuniorProgress } from '@/api/junior'
import { useStudyTimer } from '@/composables/useStudyTimer'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'
import ProgrammingWorkspace from '@/components/senior/ProgrammingWorkspace.vue'

const route = useRoute()
const userStore = useUserStore()
useStudyTimer('quiz')

const typeTabs = [
  { value: 'all', label: '全部' },
  { value: 'quiz', label: '测试题' },
  { value: 'code', label: '编程题' }
]

const initialType = ['all', 'quiz', 'code'].includes(String(route.query.type))
  ? String(route.query.type)
  : 'all'
const curType = ref(initialType)
const curSubject = ref('')
const keyword = ref('')
const practiceScope = ref('current')
const phase = ref('list')
const topic = ref(String(route.query.topic || ''))
const count = ref(5)
const loading = ref(false)
const tplLoading = ref(false)
const selectedCode = ref(null)
const workflowState = ref(null)
const activeWorkflowItem = ref(null)
const quiz = ref(null)
const qIdx = ref(0)
const myAnswer = ref('')
const answers = ref([])
const result = ref(null)
const scoreRef = ref(null)
let scoreChart = null

const subjects = computed(() => getSubjects(userStore.stage))
const curQ = computed(() => quiz.value?.questions?.[qIdx.value] || {})
const correctCount = computed(() => (result.value?.results || []).filter(r => r.correct).length)
const inputPlaceholder = computed(() => topicPlaceholder(userStore.currentSubject, '输入测验主题'))

function cleanSectionTitle(value) {
  return String(value || '').trim().replace(/\s*[：:]\s*(?=\d+(?:\.\d+)*\b).*$/, '').trim()
}

const workflowQuizItems = computed(() => [...(workflowState.value?.resources || [])]
  .sort((a, b) => Number(a.sequence || 0) - Number(b.sequence || 0))
  .filter(item => item.kind === 'quiz').map(item => ({
  id: item.resourceKey,
  kind: 'quiz',
  title: cleanSectionTitle(item.title),
  topic: item.topic,
  subject: userStore.currentSubject,
  coverEmoji: '📝',
  workflowItem: item,
  action: 'workflow'
})))

const quizItems = computed(() => {
  const subject = userStore.currentSubject || '全学科'
  if (['信息科技', '人工智能通识'].includes(subject)) {
    return workflowQuizItems.value
  }
  return [...workflowQuizItems.value,
    {
      id: 'quiz-custom',
      kind: 'quiz',
      title: '生成主题测验',
      topic: topic.value || `${subject}自定义主题`,
      subject,
      coverEmoji: '🎮',
      action: 'form'
    },
    {
      id: 'quiz-foundation',
      kind: 'quiz',
      title: `${subject}基础巩固`,
      topic: '基础概念与核心公式',
      subject,
      coverEmoji: '📘',
      action: 'quick',
      quickTopic: `${subject}基础概念与核心公式`
    },
    {
      id: 'quiz-transfer',
      kind: 'quiz',
      title: `${subject}题型迁移`,
      topic: '综合应用与迁移训练',
      subject,
      coverEmoji: '🧩',
      action: 'quick',
      quickTopic: `${subject}综合应用与迁移训练`
    }
  ]
})

const workflowCodeItems = computed(() => {
  if (!['信息科技', '人工智能通识'].includes(userStore.currentSubject)) return []
  return [...(workflowState.value?.resources || [])]
    .sort((a, b) => Number(a.sequence || 0) - Number(b.sequence || 0))
    .filter(item => item.kind === 'code').map(item => {
    let content = item.data?.content || '{}'
    try { content = typeof content === 'string' ? JSON.parse(content) : content } catch { content = {} }
    return {
      id: item.resourceKey, kind: 'code', title: cleanSectionTitle(item.title), topic: cleanSectionTitle(item.topic),
      subject: userStore.currentSubject, coverEmoji: '💻', workflowItem: item,
      template: {
        ...content,
        title: content.title || item.title,
        chapter: workflowState.value?.chapterTitle || item.topic,
        description: content.description || item.topic,
        starterCode: content.starterCode || '',
        completeCode: content.completeCode || '',
        tests: content.tests || [],
        hints: content.hints || [],
        adjustmentHint: content.adjustmentHint || '',
        reference: content.reference || {}
      }
    }
  })
})

// 编程题只展示资源生成智能体返回的工作流资源，避免把数据库预置模板误当成大模型题目。
const practiceItems = computed(() => [...quizItems.value, ...workflowCodeItems.value])
const historyPracticeItems = computed(() => (workflowState.value?.resourceHistory || []).flatMap(batch =>
  (batch.resources || []).filter(item => ['quiz', 'code'].includes(item.kind)).map(item => {
    let content = item.data?.content || item.data || {}
    try { content = typeof content === 'string' ? JSON.parse(content) : content } catch { content = {} }
    return {
      id: `history-${batch.batchId}-${item.resourceKey}`,
      kind: item.kind,
      title: cleanSectionTitle(item.title),
      topic: item.topic,
      subject: userStore.currentSubject,
      coverEmoji: item.kind === 'code' ? '💻' : '📝',
      historical: true,
      workflowItem: { ...item, data: item.kind === 'quiz' ? content : item.data },
      template: item.kind === 'code' ? {
        ...content,
        title: content.title || item.title,
        chapter: batch.chapterTitle || item.topic,
        description: content.description || item.topic,
        starterCode: content.starterCode || '',
        completeCode: content.completeCode || '',
        tests: content.tests || [],
        hints: content.hints || [],
        adjustmentHint: content.adjustmentHint || '',
        reference: content.reference || {}
      } : null,
      batchTitle: batch.chapterTitle
    }
  })
))
const currentPracticeCount = computed(() => practiceItems.value.filter(item => item.kind === 'quiz' || item.kind === 'code').length)
const displayPracticeItems = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  const source = practiceScope.value === 'history' ? historyPracticeItems.value : practiceItems.value
  return source.filter(item => {
    if (curType.value !== 'all' && item.kind !== curType.value) return false
    if (curSubject.value && item.subject !== curSubject.value) return false
    if (!kw) return true
    return String(item.title || '').toLowerCase().includes(kw)
      || String(item.topic || '').toLowerCase().includes(kw)
  })
})

function practiceCardTitle(item) {
  if (!item?.workflowItem && !item?.historical) return item?.title || '主题练习'
  const source = item.batchTitle || workflowState.value?.chapterTitle || item?.topic || item?.title || ''
  const parts = String(source).split(/[：:]/).map(value => value.trim()).filter(Boolean)
  const first = parts[0] === userStore.currentSubject && parts.length > 1 ? parts[1] : parts[0]
  return first || item?.title || '当前章节练习'
}

function questionText(qid) {
  return quiz.value?.questions?.find(q => q.questionId === qid)?.question || ''
}

function openQuizForm() {
  phase.value = 'form'
}

function openPractice(item) {
  if (item.kind === 'code') {
    selectedCode.value = item
    phase.value = 'code-detail'
    return
  }
  if ((item.action === 'workflow' || item.historical) && item.workflowItem?.data?.questions?.length) {
    activeWorkflowItem.value = item.workflowItem
    quiz.value = item.workflowItem.data
    qIdx.value = 0
    answers.value = []
    myAnswer.value = ''
    phase.value = 'playing'
    return
  }
  if (item.action === 'quick') {
    topic.value = item.quickTopic
    generate()
    return
  }
  openQuizForm()
}

function backToList() {
  scoreChart?.dispose()
  scoreChart = null
  phase.value = 'list'
}

async function handleCodeCompleted() {
  await loadWorkflowState()
  backToList()
}

async function generate() {
  if (!topic.value.trim()) {
    ElMessage.warning('先输入主题')
    phase.value = 'form'
    return
  }
  loading.value = true
  try {
    const data = await generateQuiz({
      userId: userStore.userId,
      stage: userStore.stage,
      topic: topic.value.trim(),
      count: count.value,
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
  if (activeWorkflowItem.value) {
    await markJuniorProgress({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject, kind: 'quiz', resourceKey: activeWorkflowItem.value.resourceKey })
    activeWorkflowItem.value = null
    await loadWorkflowState()
  }
  await nextTick()
  renderScoreChart()
}

function renderScoreChart() {
  if (!scoreRef.value || !result.value) return
  scoreChart?.dispose()
  scoreChart = echarts.init(scoreRef.value)
  const score = result.value.score || 0
  const total = result.value.total || 100
  scoreChart.setOption({
    series: [{
      type: 'gauge',
      startAngle: 90,
      endAngle: -270,
      min: 0,
      max: total,
      progress: { show: true, width: 16, roundCap: true },
      pointer: { show: false },
      axisLine: { lineStyle: { width: 16 } },
      axisTick: { show: false },
      splitLine: { show: false },
      axisLabel: { show: false },
      detail: {
        valueAnimation: true,
        fontSize: 40,
        fontWeight: 800,
        offsetCenter: [0, 0],
        formatter: `{value}分`,
        color: 'inherit'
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

function startQuizFromCode() {
  topic.value = selectedCode.value?.title || 'Python 编程练习'
  phase.value = 'form'
}

async function loadWorkflowState() {
  workflowState.value = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: userStore.stage })
}

function openRequestedWorkflowPractice() {
  const resourceKey = String(route.query.resourceKey || '')
  if (!resourceKey) return false
  const target = practiceItems.value.find(item => item.workflowItem?.resourceKey === resourceKey)
  if (!target) return false
  openPractice(target)
  return true
}

onMounted(async () => {
  await loadWorkflowState()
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
  } else if (openRequestedWorkflowPractice()) {
    // The resource detail page sends the learner directly to this node's practice.
  } else if (route.query.auto && topic.value) generate()
})

watch(() => userStore.currentSubject, () => {
  phase.value = 'list'
  practiceScope.value = 'current'
  loadWorkflowState()
})

onBeforeUnmount(() => {
  scoreChart?.dispose()
})
</script>

<style scoped lang="scss">
.quiz-senior-page :deep(.frost-card::before) {
  background: rgba(232, 244, 255, 0.3);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}
.quiz-senior-page {
  max-width: 1100px;
  margin: 0 auto;
  padding: 0 16px 30px;
  min-height: calc(100vh - 170px);
}

.practice-section,
.practice-workspace {
  margin-bottom: 18px;
}

.code-detail-workspace {
  height: calc(100vh - 150px);
  min-height: 620px;
  display: flex;
  flex-direction: column;
}

.code-detail-workspace :deep(.programming-workspace) {
  flex: 1;
  height: auto;
  min-height: 0;
}

.practice-section-head,
.workspace-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 14px;
  margin-bottom: 14px;
}

.practice-section-head h2,
.workspace-head h2 {
  margin: 0;
  color: var(--senior-text-main);
}

.practice-section-head p,
.workspace-head p {
  margin: 6px 0 0;
  color: var(--senior-text-sub);
  font-size: 13px;
}

.resource-head-right {
  display: flex;
  gap: 10px;
  flex-shrink: 0;
}

.filter-row {
  display: flex;
  align-items: flex-start;
  gap: 14px;
}

.practice-scope-tabs {
  display: flex;
  width: fit-content;
  margin: 12px 0 14px;
  border: 1px solid rgba(49,139,211,.24);
}

.practice-scope-tabs button {
  padding: 8px 15px;
  border: 0;
  border-right: 1px solid rgba(49,139,211,.18);
  color: #66849a;
  background: rgba(255,255,255,.42);
  font-size: 11px;
  cursor: pointer;
}

.practice-scope-tabs button:last-child { border-right: 0; }
.practice-scope-tabs button.active { color: #fff; background: #318bd3; }
.practice-scope-tabs b { margin-left: 5px; }

.type-tabs {
  flex: 1;
  min-width: 0;
}

.type-tabs :deep(.el-tabs__item) {
  color: var(--senior-text-sub);
  font-weight: 700;
}

.type-tabs :deep(.el-tabs__item.is-active) {
  color: var(--senior-primary);
}

.type-tabs :deep(.el-tabs__active-bar) {
  background: var(--senior-gradient-primary);
}

.keyword-input {
  width: 180px;
  flex-shrink: 0;
  margin-top: 4px;
}

.subject-filter {
  width: 140px;
  flex-shrink: 0;
  margin-top: 4px;
}

.res-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 14px;
  min-height: 120px;
}

.res-card {
  cursor: pointer;
  text-align: center;
  padding: 22px 14px;
  position: relative;
}
.res-card.is-historical { opacity: .58; filter: grayscale(.35); }
.res-card.is-done { border-color: rgba(67,170,124,.5); }

.subject-badge {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 24px;
  height: 24px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  box-shadow: var(--shadow);
}

.res-cover {
  font-size: 46px;
}

.res-title {
  font-weight: 800;
  margin: 8px 0 6px;
  font-size: var(--font-base);
  color: var(--senior-text-main);
}

.res-meta {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.junior-quiz-page .res-title {
  min-height: 2.8em;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
  overflow: hidden;
}

.junior-quiz-page .res-meta {
  width: 100%;
  justify-content: center;
  margin: 8px auto 0;
}

.res-topic {
  display: block;
  margin: 8px auto 0;
  text-align: center;
  line-height: 1.45;
  font-size: 12px;
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.gen-card {
  text-align: center;
  padding: 44px 32px;
  display: flex;
  flex-direction: column;
  gap: 18px;
  align-items: center;
}

.gen-emoji {
  font-size: 72px;
}

.gen-title {
  margin: 0;
  font-size: var(--font-title);
}

.gen-input {
  max-width: 460px;
}

.code-detail-layout {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 14px;
}

.task-card,
.code-card,
.q-card,
.result-card,
.ana-item {
  border-radius: 14px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
  box-shadow: var(--senior-shadow-soft);
}

.task-card,
.code-card {
  padding: 16px;
}

.task-card p {
  color: var(--senior-text-sub);
  line-height: 1.8;
}

.task-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 16px;
}

.box-title {
  font-weight: 800;
  color: var(--senior-text-main);
  margin-bottom: 10px;
}

.code-card pre {
  margin: 0;
  padding: 16px;
  min-height: 320px;
  overflow: auto;
  border-radius: 12px;
  background: rgba(20,20,31,0.92);
  color: #cdd6f4;
  font-family: Consolas, 'Courier New', monospace;
  line-height: 1.6;
}

.play-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.play-title {
  font-weight: 800;
  font-size: calc(var(--font-base) + 3px);
}

.play-progress {
  font-weight: 800;
  color: var(--primary);
}

.q-progress {
  margin-bottom: 16px;
}

.q-card {
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding: 30px;
}

.q-emoji {
  font-size: 52px;
  text-align: center;
}

.q-text {
  font-size: calc(var(--font-base) + 6px);
  font-weight: 800;
  line-height: 1.6;
  text-align: center;
}

.opt-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.opt-btn {
  min-height: var(--btn-height);
  border: 1px solid rgba(80,125,180,0.22);
  border-radius: var(--radius-sm);
  background: rgba(255,255,255,0.30);
  color: var(--text-main);
  font-size: var(--font-base);
  font-weight: 700;
  cursor: pointer;
  text-align: left;
  padding: 10px 18px;
  transition: all 0.15s;

  &:hover {
    border-color: var(--primary-light);
    transform: translateX(4px);
  }

  &.picked {
    border-color: var(--primary);
    background: rgba(232,244,255,0.30);
  }
}

.opt-label {
  display: inline-block;
  width: 30px;
  height: 30px;
  line-height: 30px;
  text-align: center;
  border-radius: 50%;
  background: var(--primary);
  color: #fff;
  margin-right: 10px;
}

.judge-row {
  display: flex;
  gap: 20px;
  justify-content: center;
}

.judge-btn {
  flex: 1;
  max-width: 220px;
  height: calc(var(--btn-height) + 16px);
  border: none;
  cursor: pointer;
  border-radius: var(--radius-sm);
  font-size: calc(var(--font-base) + 6px);
  font-weight: 800;
  color: #fff;
  transition: transform 0.15s;
  box-shadow: var(--shadow);

  &.yes {
    background: var(--success);
  }

  &.no {
    background: #f36c6c;
  }

  &:hover,
  &.picked {
    transform: scale(1.05);
  }
}

.next-btn {
  align-self: center;
  min-width: 220px;
}

.k-big-btn:disabled {
  background: #ccc;
  cursor: not-allowed;
  box-shadow: none;
  transform: none;
}

.result-area {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 16px;
}

.result-card {
  text-align: center;
  padding: 30px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.score-chart {
  width: 220px;
  height: 220px;
}

.gained {
  font-size: calc(var(--font-base) + 4px);
  font-weight: 800;
  color: var(--primary);
}

.encourage {
  font-weight: 800;
  font-size: calc(var(--font-base) + 2px);
}

.result-ops {
  margin-top: 10px;
}

.analysis {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.ana-item {
  padding: 16px 20px;

  &.wrong {
    border-left: 5px solid #f36c6c;
  }
}

.ana-q {
  font-weight: 700;
  margin-bottom: 6px;
}

.ok-mark {
  color: var(--success);
  font-weight: 800;
  margin-right: 6px;
}

.bad-mark {
  color: #f36c6c;
  font-weight: 800;
  margin-right: 6px;
}

.ana-row {
  margin: 4px 0;
}

@media (max-width: 900px) {
  .filter-row,
  .practice-section-head,
  .workspace-head,
  .result-area,
  .code-detail-layout {
    grid-template-columns: 1fr;
    flex-direction: column;
  }

  .keyword-input,
  .subject-filter {
    width: 100%;
  }
}
</style>
