<template>
  <div class="path-junior">
    <JuniorCard class="path-head" data-card-title="学习路径">
      <el-button v-if="userStore.stage !== 1" type="primary" :loading="generating || planningResources" @click="generateJuniorPath">
        {{ planningResources ? '正在自动生成资源...' : '生成路径' }}
      </el-button>
      <span v-else class="workflow-status">低年级路径由后台智能体自动规划</span>
    </JuniorCard>

    <section class="path-layout">
      <JuniorCard v-if="userStore.stage !== 1" data-card-title="路径引导智能体">
        <div class="agent-box">
          <div class="agent-logo">🤖</div>
          <div>
            <strong>我会先问目标，再拆步骤。</strong>
            <p>如果你不确定怎么学，可以先告诉我“哪里没懂”。</p>
          </div>
        </div>
        <el-input
          v-model="goal"
          type="textarea"
          :rows="4"
          placeholder="例如：我想把一次函数应用题学清楚"
        />
        <el-button class="full-btn" type="primary" :loading="generating" @click="generateJuniorPath">
          让 AI 拆成学习路径
        </el-button>
      </JuniorCard>
      <JuniorCard v-else data-card-title="后台编排状态">
        <div class="agent-box">
          <div class="agent-logo">🤖</div>
          <div>
            <strong>{{ juniorState?.workflowMessage || '正在读取后台学习路径' }}</strong>
            <p>画像、路径、资源和评估会按当前学科自动串行执行。</p>
          </div>
        </div>
      </JuniorCard>

      <JuniorCard data-card-title="当前路径">
        <div class="section-head">
          <span class="progress-pill">{{ pathStats.done }} / {{ pathStats.total }}</span>
        </div>
        <el-progress :percentage="pathStats.percent" :stroke-width="12" />

        <div class="node-list">
          <article v-for="(n, index) in nodes" :key="n.nodeId || index" class="node-card" :class="n.status">
            <span class="node-index">{{ index + 1 }}</span>
            <div>
              <h3>{{ n.title }}</h3>
              <p>{{ n.knowledgePoint || n.desc || '看讲解，再做小测。' }}</p>
              <div v-if="stepForNode(n, index)" class="node-plan-box">
                <div class="resource-line">
                  <span class="resource-label">优先资源</span>
                  <strong>{{ stepForNode(n, index).resourceTitle }}</strong>
                </div>
                <div class="node-flow">
                  <span :class="{ done: stepForNode(n, index).resourceDone }">资源学习</span>
                  <i></i>
                  <span :class="{ done: stepForNode(n, index).practiceDone }">
                    {{ stepForNode(n, index).practiceType === 'code' ? '编程练习' : '习题练习' }}
                  </span>
                  <em>{{ stepStatusLabel(stepForNode(n, index)) }}</em>
                </div>
              </div>
              <div class="node-actions">
                <el-button size="small" type="primary" plain @click="goStepResource(n, index)">
                  学习优先资源
                </el-button>
                <el-button size="small" :disabled="!stepForNode(n, index)?.resourceDone" @click="goStepPractice(n, index)">
                  {{ stepForNode(n, index)?.practiceType === 'code' ? '编程练习' : '习题练习' }}
                </el-button>
                <el-button v-if="n.status !== 'done'" size="small" type="success" @click="markDone(n)">
                  标记完成
                </el-button>
              </div>
            </div>
          </article>
        </div>
      </JuniorCard>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { generatePath, getCurrentPath, updatePathProgress } from '@/api/path'
import { getJuniorState } from '@/api/junior'
import {
  ensureJuniorResourcePlan,
  getPracticeRouteForStep,
  getResourceRouteForStep,
  markJuniorPracticeDone
} from '@/composables/useJuniorLearningPlan'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const router = useRouter()
const userStore = useUserStore()
const path = ref(null)
const generating = ref(false)
const planningResources = ref(false)
const juniorPlan = ref(null)
const juniorState = ref(null)
const goal = ref(`${userStore.currentSubject}本周补基础`)

const nodes = computed(() => path.value?.nodes || [])
const pathStats = computed(() => {
  const total = nodes.value.length
  const done = nodes.value.filter(n => n.status === 'done').length
  return { total, done, percent: total ? Math.round(done * 100 / total) : 0 }
})

function mockPath() {
  const subject = userStore.currentSubject
  return {
    pathId: `mock-junior-${userStore.userId || 'guest'}-${userStore.currentSubject}`,
    goal: goal.value || `${subject}基础巩固`,
    nodes: [
      { nodeId: 1, title: '先看概念', knowledgePoint: `${subject}核心概念`, status: 'doing' },
      { nodeId: 2, title: '看一道例题', knowledgePoint: '典型题拆解', status: 'pending' },
      { nodeId: 3, title: '做 5 题小测', knowledgePoint: '基础练习', status: 'pending' },
      { nodeId: 4, title: '复盘错因', knowledgePoint: '错因整理', status: 'pending' }
    ]
  }
}

async function loadPath() {
  try {
    if (userStore.stage === 1) {
      juniorState.value = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: 1 })
      if (!juniorState.value?.onboardingCompleted || juniorState.value.workflowStage === 'ONBOARDING') return
    }
    const data = await getCurrentPath(userStore.userId, userStore.currentSubject, userStore.stage)
    path.value = data?.nodes?.length ? data : mockPath()
  } catch {
    path.value = mockPath()
  }
  if (userStore.stage !== 1) await autoPlanResources(false)
}

async function generateJuniorPath() {
  if (userStore.stage === 1) return
  generating.value = true
  try {
    const data = await generatePath({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      goal: goal.value || `${userStore.currentSubject}基础巩固`
    })
    path.value = data?.nodes?.length ? data : mockPath()
    await autoPlanResources(true)
    ElMessage.success('学习路径已生成，资源已按优先级自动生成')
  } catch {
    path.value = mockPath()
    await autoPlanResources(true)
    ElMessage.success('学习路径已生成（示例），资源已按优先级自动生成')
  } finally {
    generating.value = false
  }
}

async function autoPlanResources(force) {
  if (userStore.stage === 1) return
  if (!path.value?.nodes?.length) return
  planningResources.value = true
  try {
    juniorPlan.value = await ensureJuniorResourcePlan(path.value, userStore, { force })
  } finally {
    planningResources.value = false
  }
}

function stepForNode(node, index) {
  const nodeId = String(node.nodeId ?? node.id ?? `${index + 1}`)
  return juniorPlan.value?.steps?.find(step => String(step.nodeId) === nodeId)
}

function goStepResource(node, index) {
  const step = stepForNode(node, index)
  router.push(step ? getResourceRouteForStep(step) : { path: '/resources', query: { topic: node.knowledgePoint || node.title } })
}

function goStepPractice(node, index) {
  const step = stepForNode(node, index)
  router.push(step ? getPracticeRouteForStep(step) : { path: '/quiz', query: { topic: node.knowledgePoint || node.title } })
}

function stepStatusLabel(step) {
  if (!step) return ''
  if (step.status === 'done') return '已完成'
  if (step.resourceDone) return step.practiceType === 'code' ? '等待编程练习' : '等待习题练习'
  return '等待资源学习'
}

async function markDone(node) {
  try {
    await updatePathProgress({ userId: userStore.userId, nodeId: node.nodeId, status: 'done' })
  } catch {
    // mock 或演示数据允许本地更新。
  }
  const idx = nodes.value.indexOf(node)
  const step = stepForNode(node, idx)
  if (step) await markJuniorPracticeDone(userStore, step.stepId)
  node.status = 'done'
  if (idx >= 0 && nodes.value[idx + 1]?.status === 'pending') nodes.value[idx + 1].status = 'doing'
  await autoPlanResources(false)
  ElMessage.success('已完成，继续下一步')
}

onMounted(loadPath)
</script>

<style scoped lang="scss">
.path-junior {
  max-width: 1100px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.path-head,
.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
}

.path-head h1 {
  margin: 0;
}

.agent-box p,
.node-card p {
  color: var(--text-sub);
  margin: 0;
  line-height: 1.65;
}

.path-layout {
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 14px;
}

.agent-box {
  display: flex;
  gap: 12px;
  padding: 12px;
  border-radius: 14px;
  background: var(--bg-soft);
  margin-bottom: 12px;
}

.agent-logo {
  font-size: 32px;
}

.full-btn {
  width: 100%;
  margin-top: 12px;
}

.progress-pill {
  color: var(--primary);
  background: var(--bg-soft);
  border-radius: 999px;
  padding: 6px 12px;
  font-weight: 900;
}

.node-list {
  margin-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.node-card {
  display: grid;
  grid-template-columns: 42px 1fr;
  gap: 12px;
  padding: 14px;
  border: 2px solid rgba(108, 202, 54, 0.72);
  border-radius: 0 18px 18px 18px;
  background: rgba(255, 255, 255, 0.16);
}

.node-card.done {
  border-color: rgba(54, 179, 107, .36);
}

.node-card.doing {
  border-color: rgba(82, 196, 26, 0.88);
}

.node-index {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--primary);
  color: #fff;
  font-weight: 900;
}

.node-card h3 {
  margin: 0 0 5px;
}

.node-plan-box {
  margin-top: 10px;
  padding: 10px;
  border-radius: 12px;
  background: rgba(255,255,255,.72);
  border: 1px solid var(--border-color);
}

.resource-line {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.resource-label {
  flex-shrink: 0;
  color: #fff;
  background: var(--primary);
  border-radius: 999px;
  padding: 3px 8px;
  font-size: 12px;
  font-weight: 900;
}

.resource-line strong {
  color: var(--text-main);
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.node-flow {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-sub);
  font-weight: 800;
}

.node-flow span {
  border-radius: 999px;
  background: var(--bg-soft);
  padding: 3px 8px;
}

.node-flow span.done {
  color: #fff;
  background: var(--success);
}

.node-flow i {
  width: 20px;
  height: 2px;
  border-radius: 2px;
  background: var(--border-color);
}

.node-flow em {
  color: var(--primary);
  font-style: normal;
}

.node-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 10px;
}

@media (max-width: 900px) {
  .path-head,
  .path-layout,
  .section-head {
    grid-template-columns: 1fr;
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
