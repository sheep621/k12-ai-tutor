<template>
  <div class="junior-home">
    <!-- 合并卡片：跟学计划 + 学习目标 + 开始学习 -->
    <JuniorCard class="home-shell-card hero-card" data-card-title="今日学习">
      <div class="hero-content">
        <div class="goal-section">
          <div class="goal-main">{{ todayGoal }}</div>
          <div class="task-list">
            <span>1. 学习当前优先级资源</span>
            <span>2. 完成配套{{ activeStep?.practiceType === 'code' ? '编程练习' : '习题练习' }}</span>
            <span>3. 练习完成后进入下一优先级</span>
          </div>
        </div>
      </div>
      <el-button type="primary" size="large" :loading="planLoading" @click="goNextStep">去学习</el-button>
    </JuniorCard>

    <!-- 优先级学习队列 -->
    <JuniorCard class="home-shell-card plan-queue-card" data-card-title="资源学习">
      <div v-if="planSteps.length" class="plan-step-list">
        <article
          v-for="(step, index) in planSteps"
          :key="step.stepId"
          class="plan-step-card"
          :class="[step.status, { done: step.completed }]"
          role="button"
          tabindex="0"
          @click="goPlanResource(step)"
          @keyup.enter="goPlanResource(step)"
        >
          <span class="lesson-tab">{{ lessonOrderLabel(index) }}</span>
          <div class="step-main">
            <div class="step-title-row">
              <h3>{{ step.title }}</h3>
            </div>
            <p>{{ step.description }}</p>
            <el-button
              class="step-resource-btn"
              size="small"
              :class="{ done: step.completed }"
              @click.stop="goPlanResource(step)"
            >
              {{ step.completed ? '已学习' : '去学习' }}
            </el-button>
          </div>
          <span class="step-state-tab">{{ lessonStateLabel(step) }}</span>
        </article>
        <article
          class="plan-step-card evaluation-step-card"
          :class="{ locked: !allPlanStepsDone }"
          @click="goEvaluation"
        >
          <span class="lesson-tab evaluation-tab">学习评估</span>
          <div class="step-main">
            <div class="step-title-row">
              <h3>学习评估</h3>
            </div>
            <p>完成当前优先级队列后，生成本轮学习效果评估。</p>
            <el-button
              class="step-resource-btn"
              size="small"
              :disabled="!allPlanStepsDone"
              @click.stop="goEvaluation"
            >
              去评估
            </el-button>
          </div>
          <span class="step-state-tab">{{ allPlanStepsDone ? '待评估' : '未开放' }}</span>
        </article>
      </div>
      <el-empty v-else description="暂无学习队列，请先生成学习路径" />
    </JuniorCard>

    <!-- 薄弱点 + 历史学习路径 -->
    <section class="main-grid">
      <JuniorCard class="home-shell-card weak-card" data-card-title="薄弱点">
        <div class="section-head">
          <el-button link type="primary" @click="router.push('/wrong-review')">去复盘</el-button>
        </div>
        <div v-loading="wrongLoading" class="weak-list">
          <div v-for="w in weakPoints" :key="w.questionId" class="weak-item">
            <span class="weak-tag">错因</span>
            <div>
              <strong>{{ w.topic || '未分类知识点' }}</strong>
              <p>{{ w.question }}</p>
            </div>
          </div>
          <el-empty v-if="!wrongLoading && !weakPoints.length" description="暂无薄弱点，继续保持" />
        </div>
      </JuniorCard>

      <JuniorCard class="home-shell-card history-card" data-card-title="历史学习路径">
        <div class="section-head">
          <span class="muted">共 {{ totalHistoryPaths }} 条</span>
          <el-button
            class="more-history-btn"
            link
            type="primary"
            @click="router.push('/history-paths')"
          >
            {{ '\u66f4\u591a\u8def\u5f84' }}
          </el-button>
        </div>
        <div v-if="recentHistoryPaths.length" class="history-path-list">
          <article
            v-for="item in recentHistoryPaths"
            :key="item.pathId"
            class="history-path-card"
            @click="relearnPath(item)"
          >
            <div class="hp-main">
              <div class="hp-title-row">
                <h3>{{ item.goal }}</h3>
                <el-tag size="small" :type="item.status === 'done' ? 'success' : 'info'">
                  {{ item.status === 'done' ? '已完成' : '进行中' }}
                </el-tag>
              </div>
              <p class="hp-meta">{{ item.subject }} · {{ item.nodeCount }} 个节点 · {{ item.completedAt }}</p>
            </div>
            <el-button size="small" type="primary" plain>重新学习</el-button>
          </article>
        </div>
        <el-empty v-else description="暂无历史学习路径" />
      </JuniorCard>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { getWrongbook } from '@/api/quiz'
import { getCurrentPath } from '@/api/path'
import { getJuniorState } from '@/api/junior'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const router = useRouter()
const userStore = useUserStore()
const wrongs = ref([])
const path = ref(null)
const juniorPlan = ref(null)
const workflowResources = ref([])
const workflowStage = ref('')
const wrongLoading = ref(false)
const planLoading = ref(false)

// 历史路径分页
const historyPaths = ref([])
let subjectRequestVersion = 0
let workflowRefreshTimer = null

const learningKinds = ['ppt', 'mindmap', 'video', 'animation']
const practiceKinds = ['quiz', 'code']
const orderedWorkflowResources = computed(() => [...workflowResources.value]
  .sort((a, b) => Number(a.sequence || Number.MAX_SAFE_INTEGER) - Number(b.sequence || Number.MAX_SAFE_INTEGER)))
const planSteps = computed(() => {
  const pathNodes = [...(path.value?.nodes || [])]
    .sort((a, b) => Number(a.seq || Number.MAX_SAFE_INTEGER) - Number(b.seq || Number.MAX_SAFE_INTEGER))
  const sourceNodes = pathNodes.length ? pathNodes : fallbackNodesFromResources(orderedWorkflowResources.value)
  const hasNodeBindings = orderedWorkflowResources.value.some(item => item.pathNodeId != null)

  return sourceNodes.map((node, index) => {
    const nodeId = node.nodeId ?? node.id
    const nodeResources = hasNodeBindings
      ? orderedWorkflowResources.value.filter(item => sameNode(item.pathNodeId, nodeId))
      : legacyResourcesForNode(orderedWorkflowResources.value, index, sourceNodes.length)
    const learningResources = nodeResources.filter(item => learningKinds.includes(item.kind))
    const practiceResources = nodeResources.filter(item => practiceKinds.includes(item.kind))
    const resourceDone = learningResources.length > 0 && learningResources.every(item => item.completed)
    const practiceDone = practiceResources.length > 0 && practiceResources.every(item => item.completed)
    const completed = resourceDone && practiceDone
    const firstPendingPractice = practiceResources.find(item => !item.completed) || practiceResources[0]

    return {
      stepId: String(nodeId ?? `node-${index + 1}`),
      nodeId,
      priority: Number(node.seq || index + 1),
      title: node.title || node.knowledgePoint || node.pathNodeTitle || `学习节点 ${index + 1}`,
      description: node.description || node.desc || node.knowledgePoint || node.pathNodeTitle || '完成本节点的资源学习与配套练习。',
      topic: node.knowledgePoint || node.pathNodeTitle || node.title || '',
      status: completed ? 'done' : (node.status === 'doing' ? 'doing' : 'pending'),
      completed,
      resourceDone,
      practiceDone,
      practiceType: firstPendingPractice?.kind || 'quiz',
      resourceTitle: learningResources.find(item => !item.completed)?.title || learningResources[0]?.title || node.title,
      learningResources,
      practiceResources
    }
  })
})
const activeStep = computed(() => planSteps.value.find(step => !step.completed) || null)
const allPlanStepsDone = computed(() => planSteps.value.length > 0 && planSteps.value.every(step => step.completed))
const todayGoal = computed(() => {
  if (activeStep.value) return `完成「${activeStep.value.topic}」的资源学习和配套练习。`
  if (workflowStage.value === 'COMPLETED' && workflowResources.value.length) {
    return '本章学习已完成，可以复习学习资源、重做练习或查看学习评估。'
  }
  return `理解 ${userStore.currentSubject} 的一个核心知识点，并能讲出解题第一步。`
})
const weakPoints = computed(() => wrongs.value.slice(0, 5))

const totalHistoryPaths = computed(() => historyPaths.value.length)
const recentHistoryPaths = computed(() => historyPaths.value.slice(0, 5))

const nextAction = computed(() => {
  if (planLoading.value) return { title: '正在生成资源规划', desc: '智能体正在根据画像和学习路径安排资源。', to: '/resources' }
  if (workflowStage.value === 'COMPLETED' && workflowResources.value.length) {
    return { title: '复习本章资源', desc: '本章已完成，可重新打开资源或练习巩固。', to: '/resources' }
  }
  if (activeStep.value && !activeStep.value.resourceDone) {
    return {
      title: `先学资源：${activeStep.value.resourceTitle}`,
      desc: `第 ${activeStep.value.priority} 优先级，学完后再进入配套练习。`,
      to: nodeTargetRoute(activeStep.value)
    }
  }
  if (activeStep.value) {
    return {
      title: activeStep.value.practiceType === 'code' ? '完成编程练习' : '完成习题练习',
      desc: `练习主题：${activeStep.value.topic}。完成后进入下一优先级资源。`,
      to: nodeTargetRoute(activeStep.value)
    }
  }
  if (weakPoints.value.length) return { title: '复盘 1 道错题', desc: '当前路径已完成或暂无路径，可以复盘薄弱点。', to: '/wrong-review' }
  return { title: '生成学习路径', desc: '让 AI 帮你安排下一步。', to: '/path' }
})

function historyStorageKey(subject = userStore.currentSubject) {
  return `junior_history_paths_${userStore.userId}_${subject || 'subject'}`
}

// 从 localStorage 加载当前学科的历史路径。兼容此前按用户混存的旧数据。
function loadHistoryPaths(subject = userStore.currentSubject) {
  try {
    const raw = localStorage.getItem(historyStorageKey(subject))
    if (raw) {
      historyPaths.value = JSON.parse(raw)
      return
    }
    const legacy = localStorage.getItem(`junior_history_paths_${userStore.userId}`)
    const legacyPaths = legacy ? JSON.parse(legacy) : []
    historyPaths.value = legacyPaths.filter(item => (item.subject || subject) === subject)
  } catch {
    historyPaths.value = []
  }
}

// 保存当前路径到历史记录
function savePathToHistory(p) {
  if (!p?.goal) return
  const existing = historyPaths.value.findIndex(h => h.pathId === p.pathId)
  const entry = {
    pathId: p.pathId || `path-${Date.now()}`,
    goal: p.goal,
    subject: p.subject || userStore.currentSubject,
    nodeCount: (p.nodes || []).length,
    status: (p.nodes || []).every(n => n.status === 'done') ? 'done' : 'active',
    completedAt: new Date().toLocaleDateString(),
    nodes: p.nodes || [],
    resources: workflowResources.value.map(item => ({ ...item }))
  }
  if (existing >= 0) {
    historyPaths.value.splice(existing, 1)
    historyPaths.value.unshift(entry)
  } else {
    historyPaths.value.unshift(entry)
  }
  // 最多保留 20 条
  try {
    localStorage.setItem(historyStorageKey(), JSON.stringify(historyPaths.value))
  } catch { /* ignore */ }
}

// 重新学习历史路径
function relearnPath(item) {
  ElMessage.success(`正在加载「${item.goal}」的学习资源`)
  router.push({ path: '/resources', query: { topic: item.subject || userStore.currentSubject } })
}

function goNextStep() {
  router.push(nextAction.value.to)
}

const lessonOrderNumbers = ['一', '二', '三', '四', '五', '六', '七', '八', '九', '十']

function lessonOrderLabel(index) {
  return `第${lessonOrderNumbers[index] || index + 1}课`
}

function lessonStateLabel(step) {
  return step.completed ? '已完成' : '待学习'
}

function sameNode(left, right) {
  return left != null && right != null && String(left) === String(right)
}

function fallbackNodesFromResources(resources) {
  const seen = new Set()
  return resources.reduce((nodes, item, index) => {
    if (item.pathNodeId == null) return nodes
    const key = String(item.pathNodeId)
    if (seen.has(key)) return nodes
    seen.add(key)
    nodes.push({
      nodeId: item.pathNodeId,
      seq: item.sequence || index + 1,
      title: item.pathNodeTitle || item.topic || `学习节点 ${nodes.length + 1}`,
      knowledgePoint: item.pathNodeTitle || item.topic || '',
      status: 'pending'
    })
    return nodes
  }, [])
}

// 改造前生成的资源没有 pathNodeId。按原生成顺序分配到路径节点，
// 使旧学习记录仍可直接打开资源内容；新数据始终使用真实节点关联。
function legacyResourcesForNode(resources, nodeIndex, nodeCount) {
  if (!nodeCount) return []
  const learning = resources.filter(item => learningKinds.includes(item.kind))
  const practice = resources.filter(item => practiceKinds.includes(item.kind))
  const assigned = []

  if (learning[nodeIndex]) assigned.push(learning[nodeIndex])
  if (nodeIndex === nodeCount - 1 && learning.length > nodeCount) {
    assigned.push(...learning.slice(nodeCount))
  }
  if (practice.length) assigned.push(practice[nodeIndex % practice.length])
  return assigned
}

function goPlanResource(step) {
  router.push(nodeTargetRoute(step))
}

function nodeTargetRoute(step) {
  const pendingLearning = step.learningResources.find(item => !item.completed)
  if (pendingLearning) return resourceRoute(pendingLearning)

  const pendingPractice = step.practiceResources.find(item => !item.completed)
  if (pendingPractice) return practiceRoute(pendingPractice)

  const firstLearning = step.learningResources[0]
  if (firstLearning) return resourceRoute(firstLearning)

  const firstPractice = step.practiceResources[0]
  return firstPractice ? practiceRoute(firstPractice) : { path: '/resources' }
}

function resourceRoute(resource) {
  const resourceId = resource?.resourceId ?? resource?.data?.resourceId ?? resource?.data?.id
  if (!resourceId) return { path: '/resources' }
  const targetPath = ['video', 'animation'].includes(resource.kind)
    ? '/resources/video/' + resourceId
    : resource.kind === 'mindmap' ? '/resources/mindmap/' + resourceId : '/resources/doc/' + resourceId
  return { path: targetPath, query: { workflow: 1, resourceKey: resource.resourceKey, kind: resource.kind } }
}

function practiceRoute(practice) {
  return practice?.resourceKey
    ? { path: '/quiz', query: { resourceKey: practice.resourceKey, type: practice.kind } }
    : { path: '/quiz' }
}

function goEvaluation() {
  if (!allPlanStepsDone.value) return
  router.push({ path: '/evaluation', query: { mode: 'progress' } })
}

async function loadWrongbook(subject, requestVersion) {
  wrongLoading.value = true
  try {
    const data = await getWrongbook(userStore.userId, subject)
    if (requestVersion !== subjectRequestVersion || subject !== userStore.currentSubject) return
    wrongs.value = data || []
  } finally {
    if (requestVersion === subjectRequestVersion) wrongLoading.value = false
  }
}

async function loadPath(subject, requestVersion) {
  planLoading.value = true
  try {
    const stage = userStore.stage
    const state = await getJuniorState({ userId: userStore.userId, stage, subject })
    if (requestVersion !== subjectRequestVersion || subject !== userStore.currentSubject) return
    workflowStage.value = state?.workflowStage || ''
    workflowResources.value = state?.resources || []

    const currentPath = await getCurrentPath(userStore.userId, subject, stage).catch(() => null)
    if (requestVersion !== subjectRequestVersion || subject !== userStore.currentSubject) return

    path.value = currentPath
    if (currentPath?.nodes?.length) {
      juniorPlan.value = { steps: planSteps.value }
      savePathToHistory(currentPath)
    }
    if (!['READY', 'COMPLETED', 'FAILED'].includes(workflowStage.value)) {
      workflowRefreshTimer = window.setTimeout(refreshSubjectHome, 3000)
    }
  } catch {
    if (requestVersion === subjectRequestVersion && subject === userStore.currentSubject) path.value = null
  } finally {
    if (requestVersion === subjectRequestVersion) planLoading.value = false
  }
}

function refreshSubjectHome() {
  if (workflowRefreshTimer) {
    window.clearTimeout(workflowRefreshTimer)
    workflowRefreshTimer = null
  }
  const subject = userStore.currentSubject
  const requestVersion = ++subjectRequestVersion

  // 先清空旧科目内容，新科目没有路径时也不会残留上一个科目的学习队列。
  wrongs.value = []
  path.value = null
  juniorPlan.value = null
  workflowStage.value = ''
  workflowResources.value = []
  historyPaths.value = []
  loadHistoryPaths(subject)
  loadWrongbook(subject, requestVersion)
  loadPath(subject, requestVersion)
}

function handleWorkflowReady(event) {
  const detail = event?.detail || {}
  if (detail.status !== 'ready') return
  if (Number(detail.stage || userStore.stage) !== Number(userStore.stage)) return
  if (detail.subject && detail.subject !== userStore.currentSubject) return
  refreshSubjectHome()
}

function handleGuideVisibility(event) {
  if (!event?.detail?.visible) refreshSubjectHome()
}

onMounted(() => {
  refreshSubjectHome()
  window.addEventListener('junior-workflow-state', handleWorkflowReady)
  window.addEventListener('senior-guide-visibility', handleGuideVisibility)
})
onBeforeUnmount(() => {
  if (workflowRefreshTimer) window.clearTimeout(workflowRefreshTimer)
  window.removeEventListener('junior-workflow-state', handleWorkflowReady)
  window.removeEventListener('senior-guide-visibility', handleGuideVisibility)
})
watch(() => userStore.currentSubject, refreshSubjectHome)
</script>

<style scoped lang="scss">
.junior-home {
  max-width: 1120px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

// 合并卡片：跟学计划 + 学习目标
.home-shell-card {
  --junior-card-line: 1.8px;
}

.hero-card {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 18px;
}

.hero-card :deep(.junior-card-body) {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 18px;
  width: 100%;
}

.hero-card :deep(.junior-card-body > .el-button) {
  flex: 0 0 auto;
  margin-left: auto;
}

.hero-content {
  flex: 1;
  min-width: 0;
}

.hero-card h1 {
  margin: 0;
  color: var(--text-main);
  font-size: 28px;
}

.hero-card p,
.muted,
.weak-item p,
.hp-meta {
  color: var(--text-sub);
  margin: 0;
  line-height: 1.65;
}

.goal-section {
  margin-top: 0;
}

.goal-main {
  font-size: 18px;
  font-weight: 900;
  color: var(--primary);
  line-height: 1.5;
}

.task-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
  margin-top: 12px;
  color: var(--text-sub);
}

// 优先级队列
.plan-queue-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.plan-step-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 0 14px;
  padding: 0 0 4px;
}

.plan-step-card {
  position: relative;
  display: block;
  min-height: 168px;
  aspect-ratio: 855 / 533;
  margin: 0;
  padding: calc(14.4% + 5px) 9.4% 12.5% calc(8.7% + 5px);
  background: transparent;
  border: 0;
  border-radius: 0;
  clip-path: none;
  box-shadow: none;
  cursor: pointer;
  transition: transform .20s ease;
}

.plan-step-card::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 0;
  background: url('@/assets/images/junior-lesson-card.png') center / 100% 100% no-repeat;
  pointer-events: none;
}

.plan-step-card > * {
  position: relative;
  z-index: 1;
}

.plan-step-card:hover {
  transform: translateY(-1px);
}

.plan-step-card.practice {
  background: transparent;
}

.plan-step-card.done {
  opacity: 1;
}

.plan-step-card.done::before {
  opacity: .36;
  filter: grayscale(1);
}

.plan-step-card.done .step-title-row h3,
.plan-step-card.done .step-main p {
  color: rgba(103, 122, 112, .55);
}

.evaluation-step-card {
  cursor: pointer;
}

.evaluation-step-card.locked {
  cursor: not-allowed;
}

.evaluation-step-card.locked::before {
  opacity: .36;
}

.evaluation-step-card.locked .lesson-tab,
.evaluation-step-card.locked .step-state-tab,
.evaluation-step-card.locked .step-title-row h3,
.evaluation-step-card.locked .step-main p {
  color: rgba(0, 185, 107, 0.38);
}

.lesson-tab,
.step-state-tab {
  position: absolute;
  z-index: 2;
  color: #00b96b;
  background: transparent;
  border: 0;
  font-weight: 900;
  line-height: 1;
  white-space: nowrap;
}

.lesson-tab {
  top: calc(13.5% - 5px);
  left: 10.4%;
  transform: translateY(-100%);
  min-width: 0;
  min-height: 0;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: flex-start;
  text-align: left;
  color: #00b96b;
  background: transparent;
  border: 0;
  border-radius: 0;
  font-size: clamp(13px, 1.35vw, 19px);
}

.step-state-tab {
  right: 8.4%;
  bottom: 9.2%;
  min-width: 78px;
  padding: 0;
  text-align: center;
  font-size: clamp(13px, 1.25vw, 18px);
}

.plan-step-card.done .lesson-tab,
.plan-step-card.done .step-state-tab {
  color: rgba(0, 185, 107, 0.38);
}

.plan-step-card.done .lesson-tab {
  color: rgba(0, 185, 107, 0.38);
}

.step-main {
  min-width: 0;
  height: 100%;
}

.step-title-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
}

.step-title-row h3 {
  margin: 0;
  font-size: clamp(15px, 1.25vw, 22px);
  color: var(--text-main);
  line-height: 1.35;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.step-main p {
  margin: 8px 0 0;
  color: var(--text-sub);
  font-size: clamp(12px, 1vw, 16px);
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.step-resource-btn {
  position: absolute;
  left: 50%;
  bottom: 5.6%;
  transform: translateX(-50%);
  color: #fff;
  background: #00b96b;
  border-color: #00b96b;
  font-weight: 900;
  min-width: 76px;
}

.step-resource-btn:hover {
  color: #fff;
  background: #00a85a;
  border-color: #00a85a;
}

.step-resource-btn.done {
  color: #fff;
  border-color: rgba(0, 185, 107, 0.36);
  background: rgba(0, 185, 107, 0.36);
}

.step-resource-btn.done:hover {
  color: #fff;
  border-color: rgba(0, 185, 107, 0.48);
  background: rgba(0, 185, 107, 0.48);
}

.junior-home :deep(.junior-card .el-button) {
  color: #fff;
  background: #00b96b;
  border-color: #00b96b;
  font-weight: 900;
}

.junior-home :deep(.junior-card .el-button:hover),
.junior-home :deep(.junior-card .el-button:focus) {
  color: #fff;
  background: #00a85a;
  border-color: #00a85a;
}

.junior-home :deep(.junior-card .el-button.is-link) {
  height: 28px;
  padding: 0 12px;
  text-decoration: none;
}

.junior-home .plan-step-card .step-resource-btn.done,
.junior-home .plan-step-card .step-resource-btn.done:hover,
.junior-home .plan-step-card .step-resource-btn.done:focus {
  color: #fff;
  border-color: rgba(0, 185, 107, 0.36);
  background: rgba(0, 185, 107, 0.36);
}

.junior-home .evaluation-step-card.locked .step-resource-btn,
.junior-home .evaluation-step-card.locked .step-resource-btn:hover,
.junior-home .evaluation-step-card.locked .step-resource-btn:focus,
.junior-home .evaluation-step-card.locked .step-resource-btn.is-disabled,
.junior-home .evaluation-step-card.locked .step-resource-btn.is-disabled:hover,
.junior-home .evaluation-step-card.locked .step-resource-btn.is-disabled:focus {
  color: #fff;
  cursor: not-allowed;
  border-color: rgba(0, 185, 107, 0.36);
  background: rgba(0, 185, 107, 0.36);
}

// 薄弱点 + 历史学习路径
.main-grid {
  display: grid;
  grid-template-columns: .8fr 1.2fr;
  align-items: start;
  gap: 14px;
}

.weak-card,
.history-card {
  min-height: 514px;
}

.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.history-card .section-head {
  position: relative;
  height: 16px;
  margin-bottom: 8px;
  justify-content: flex-end;
}

.history-card .section-head .muted {
  display: none;
}

.history-card .section-head :deep(.more-history-btn) {
  position: absolute;
  top: -8px;
  right: 0;
}

.weak-card .section-head {
  position: relative;
  height: 16px;
  margin-bottom: 8px;
}

.weak-card .section-head :deep(.el-button) {
  position: absolute;
  top: -8px;
  right: 0;
}

.section-head h2 {
  margin: 0;
  font-size: 18px;
}

.weak-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.weak-item {
  display: flex;
  gap: 0;
  min-height: 72px;
  height: 72px;
  padding: 10px;
  border: 1.8px solid rgba(108, 202, 54, 0.62);
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.16);
}

.weak-item .weak-tag {
  display: none;
}

.weak-item > div {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.weak-item strong {
  order: 2;
  margin-top: 4px;
  color: var(--text-sub);
  font-size: 14px;
  font-weight: 500;
  line-height: 1.45;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.weak-item p {
  order: 1;
  color: var(--text-main);
  font-size: 15px;
  font-weight: 900;
  line-height: 1.45;
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 1;
}

.weak-tag {
  align-self: flex-start;
  border-radius: 999px;
  color: #fff;
  background: #f36c6c;
  font-weight: 800;
  padding: 3px 9px;
  font-size: 12px;
}

// 历史学习路径
.history-path-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.history-path-card {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: end;
  gap: 12px;
  min-height: 72px;
  height: 72px;
  padding: 12px 14px;
  background: rgba(255, 255, 255, 0.16);
  border: 1.8px solid rgba(108, 202, 54, 0.72);
  border-radius: 16px;
  box-shadow: none;
  cursor: pointer;
  transition: border-color .20s ease, transform .18s ease;
}

.history-path-card:hover {
  border-color: rgba(82, 196, 26, 0.70);
  transform: translateY(-1px);
}

.hp-main {
  min-width: 0;
  grid-column: 1;
}

.hp-title-row {
  display: flex;
  justify-content: flex-start;
  align-items: center;
  gap: 10px;
}

.hp-title-row h3 {
  margin: 0;
  font-size: 15px;
  color: var(--text-main);
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.hp-title-row :deep(.el-tag) {
  position: static;
  flex: 0 0 auto;
  margin-left: 8px;
}

.hp-meta {
  margin-top: 4px;
  font-size: 12px;
}

.history-path-card > :deep(.el-button) {
  position: static;
  grid-column: 2;
  align-self: end;
  margin-top: 0;
  min-width: 96px;
}

.pagination-row {
  display: flex;
  justify-content: center;
  margin-top: 14px;
}

@media (max-width: 900px) {
  .hero-card,
  .main-grid,
  .plan-step-list {
    grid-template-columns: 1fr;
    flex-direction: column;
    align-items: stretch;
  }

  .hero-card :deep(.junior-card-body) {
    flex-direction: column;
    align-items: stretch;
  }

  .hero-card :deep(.junior-card-body > .el-button) {
    align-self: flex-end;
  }

  .plan-step-card {
    padding: calc(14.4% + 5px) 9.4% 12.5% calc(8.7% + 5px);
  }

  .history-path-card {
    flex-wrap: wrap;
  }
}
</style>
