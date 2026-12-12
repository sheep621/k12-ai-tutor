<template>
  <div class="path-senior-page">
    <FrostGlassCard class="path-agent-card">
      <AgentChatPanel
        title="画像分析智能体"
        agent-type="profile-analysis"
        placeholder="说说你的学习目标、薄弱知识点或最近困惑"
        :starter="profileStarter"
        hide-voice
        hide-header
        @agent-finished="onProfileUpdated"
      />
    </FrostGlassCard>

    <FrostGlassCard class="path-graph-card">
      <header class="path-head">
        <div>
          <h2>学习路径流程图</h2>
          <p>{{ state?.chapterTitle || path?.goal || '正在读取当前章节学习路径' }}</p>
        </div>
        <el-tag :type="workflowTag">{{ workflowLabel }}</el-tag>
      </header>

      <section class="path-summary">
        <div><span>当前学科</span><strong>{{ userStore.currentSubject }}</strong></div>
        <div><span>教材</span><strong>{{ state?.textbook || '人教版教材' }}</strong></div>
        <div><span>当前章节</span><strong>{{ state?.chapterSeq || 1 }}</strong></div>
        <div><span>完成率</span><strong>{{ completionPercent }}%</strong></div>
      </section>
      <div v-if="loading" class="path-empty" v-loading="true">正在同步学习路径</div>
      <div v-else-if="!path?.nodes?.length" class="path-empty">
        <h3>{{ state?.workflowMessage || '学习路径尚未准备完成' }}</h3>
        <p>画像、路径与资源由后台智能体依次自动生成，无需手动操作。</p>
      </div>
      <div v-else class="path-flow" aria-label="当前章节学习路径流程图">
        <svg class="path-flow-svg" viewBox="0 0 760 230" role="img" preserveAspectRatio="xMidYMid meet">
          <defs>
            <marker id="senior-path-arrow" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
              <path d="M 0 0 L 10 5 L 0 10 z" />
            </marker>
          </defs>
          <path
            v-for="edge in graphEdges"
            :key="edge.key"
            class="graph-edge"
            :d="edge.path"
            marker-end="url(#senior-path-arrow)"
          />
          <g
            v-for="point in graphPoints"
            :key="point.key"
            class="graph-node"
            :class="[point.node.status, { selected: selectedNode === point.node }]"
            role="button"
            tabindex="0"
            @click="selectedNode = point.node"
            @keyup.enter="selectedNode = point.node"
          >
            <circle v-if="point.node.status === 'doing'" class="graph-node-pulse" :cx="point.x" :cy="point.y" r="38" />
            <circle class="graph-node-core" :cx="point.x" :cy="point.y" :r="point.node.status === 'doing' ? 31 : 25" />
            <text class="graph-node-index" :x="point.x" :y="point.y + 4">{{ point.index + 1 }}</text>
            <text class="graph-node-title" :x="point.x" :y="point.y + 49">{{ shortNodeTitle(point.node.title) }}</text>
            <text class="graph-node-status" :x="point.x" :y="point.y + 68">{{ statusLabel(point.node.status) }}</text>
            <title>{{ point.node.title }}：{{ point.node.knowledgePoint }}，{{ statusLabel(point.node.status) }}</title>
          </g>
        </svg>
      </div>

      <section v-if="selectedNode" class="node-detail">
        <div>
          <span>{{ statusLabel(selectedNode.status) }}</span>
          <h3>{{ selectedNode.title }}</h3>
          <p>{{ selectedNode.knowledgePoint }}</p>
        </div>
        <el-button type="primary" @click="router.push('/resources')">查看本章资源</el-button>
      </section>
    </FrostGlassCard>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { getCurrentPath } from '@/api/path'
import { getJuniorState } from '@/api/junior'
import AgentChatPanel from '@/components/senior/AgentChatPanel.vue'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'

const router = useRouter()
const userStore = useUserStore()
const state = ref(null)
const path = ref(null)
const loading = ref(false)
const selectedNode = ref(null)
let pollTimer = null

const profileStarter = computed(() => `可填写下面任意 1-6 个画像维度，至少填写一个。系统只更新有内容的维度，未填写维度保留原分数。教材和当前章节由注册信息自动获取。`)
const completionPercent = computed(() => {
  const resources = state.value?.resources || []
  if (!resources.length) return 0
  return Math.round(resources.filter(item => item.completed).length / resources.length * 100)
})
const workflowLabel = computed(() => ({ READY: '资源已就绪', EVALUATING: '评估中', COMPLETED: '全部完成', FAILED: '生成失败' }[state.value?.workflowStage] || '智能体工作中'))
const workflowTag = computed(() => state.value?.workflowStage === 'FAILED' ? 'danger' : state.value?.workflowStage === 'READY' ? 'success' : 'primary')
const graphPoints = computed(() => {
  const nodes = path.value?.nodes || []
  const count = nodes.length
  return nodes.map((node, index) => {
    const t = count <= 1 ? .5 : index / (count - 1)
    return {
      key: node.nodeId || node.id || index,
      node,
      index,
      x: 78 + t * 604,
      y: 112 - Math.sin(t * Math.PI) * 48 + (index % 2 === 0 ? -7 : 7)
    }
  })
})
const graphEdges = computed(() => graphPoints.value.slice(0, -1).map((point, index) => {
  const next = graphPoints.value[index + 1]
  const middle = (point.x + next.x) / 2
  return {
    key: `${point.key}-${next.key}`,
    path: `M ${point.x} ${point.y} C ${middle} ${point.y - 34}, ${middle} ${next.y - 34}, ${next.x} ${next.y}`
  }
}))

async function load() {
  loading.value = !state.value
  try {
    state.value = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: userStore.stage })
    path.value = await getCurrentPath(userStore.userId, userStore.currentSubject, userStore.stage)
    selectedNode.value = path.value?.nodes?.find(node => node.status === 'doing') || path.value?.nodes?.[0] || null
  } finally { loading.value = false }
}

function onProfileUpdated() {
  clearInterval(pollTimer)
  load()
  pollTimer = setInterval(load, 2500)
}
function statusLabel(status) { return { done: '已完成', doing: '当前学习', pending: '待学习' }[status] || '待学习' }
function shortNodeTitle(title) { const text = String(title || '学习节点'); return text.length > 8 ? `${text.slice(0, 8)}…` : text }
watch(() => userStore.currentSubject, load)
onMounted(() => { load(); pollTimer = setInterval(load, 5000) })
onBeforeUnmount(() => { clearInterval(pollTimer) })
</script>

<style scoped lang="scss">
.path-senior-page :deep(.frost-card::before) {
  background: rgba(232, 244, 255, 0.3);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}
.path-senior-page { display: grid; grid-template-columns: minmax(380px,.85fr) minmax(520px,1.15fr); gap: 16px; height: calc(100vh - 160px); }
.path-agent-card,.path-graph-card { height: 100%; min-height: 0; overflow: hidden; padding-top: 30px !important; }
.path-agent-card { display: flex; flex-direction: column; }
.path-graph-card { display: flex; flex-direction: column; }
.path-agent-card :deep(.agent-chat) { flex: 1; min-height: 0; }
.path-agent-card :deep(.agent-starter) {
  padding: 0 0 12px;
  border: 0;
  border-radius: 0;
  background: transparent;
}
.path-agent-card :deep(.starter-logo-row) {
  justify-content: center;
  margin-bottom: 12px;
  padding-top: 18px;
  overflow: visible;
}
.path-agent-card :deep(.starter-logo-row h3) {
  color: #42a83f;
  background: none;
  -webkit-text-fill-color: #42a83f;
  text-align: center;
}
.path-agent-card :deep(.starter-icon-wrap) {
  overflow: visible;
}
.path-agent-card :deep(.starter-icon) {
  color: #1689ff;
  filter: drop-shadow(0 0 12px rgba(22, 137, 255, .62));
}
.path-agent-card :deep(.starter-ring) {
  border-color: rgba(22, 137, 255, .34);
}
.path-agent-card :deep(.starter-logo-row h3) {
  background: none;
  -webkit-text-fill-color: #1689ff;
  color: #1689ff;
}
.path-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.path-head h2 { margin: 0; color: var(--senior-text-main); font-size: 18px; }
.path-head p { margin: 5px 0 0; color: var(--senior-text-sub); font-size: 13px; }
.path-summary { display: grid; grid-template-columns: repeat(4,1fr); gap: 8px; margin: 14px 0 8px; }
.path-summary div { padding: 10px; background: rgba(255,255,255,.34); border: 1px solid var(--senior-border-soft); border-radius: 6px; min-width: 0; }
.path-summary span { display: block; color: var(--senior-text-sub); font-size: 11px; }
.path-summary strong { display: block; margin-top: 4px; color: #247fc5; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.path-flow { flex: 0 0 clamp(210px, 30vh, 260px); min-height: 0; display: flex; align-items: center; justify-content: center; overflow: hidden; padding: 4px 0; }
.path-flow-svg { display: block; width: 100%; height: 100%; overflow: visible; }
.graph-edge { fill: none; stroke: rgba(49,139,211,.52); stroke-width: 2.4; }
#senior-path-arrow path { fill: #4d96cf; }
.graph-node { cursor: pointer; outline: none; }
.graph-node-core { fill: #8ba7bb; stroke: rgba(255,255,255,.96); stroke-width: 2; filter: drop-shadow(0 5px 8px rgba(55,94,125,.18)); transition: all .18s ease; }
.graph-node.done .graph-node-core { fill: #62b58e; }
.graph-node.doing .graph-node-core { fill: #318bd3; stroke-width: 3; filter: drop-shadow(0 0 12px rgba(49,139,211,.62)); }
.graph-node.selected .graph-node-core { stroke: #145f9c; stroke-width: 3; }
.graph-node-pulse { fill: rgba(49,139,211,.12); stroke: rgba(49,139,211,.32); transform-box: fill-box; transform-origin: center; animation: pathNodePulse 1.8s ease-out infinite; }
.graph-node-index { fill: #fff; font-size: 13px; font-weight: 900; text-anchor: middle; pointer-events: none; }
.graph-node-title { fill: #244b6b; font-size: 13px; font-weight: 800; text-anchor: middle; pointer-events: none; }
.graph-node-status { fill: #5e8099; font-size: 11px; text-anchor: middle; pointer-events: none; }
.graph-node.doing .graph-node-status { fill: #247fc5; font-weight: 800; }
.graph-node.done .graph-node-status { fill: #3c926a; }
.path-empty { flex: 0 0 clamp(210px, 30vh, 260px); display: flex; flex-direction: column; align-items: center; justify-content: center; text-align: center; color: var(--senior-text-sub); }
.path-empty h3 { margin: 0 0 8px; color: var(--senior-text-main); }
.node-detail { display: flex; align-items: center; justify-content: space-between; gap: 14px; padding: 12px 14px; background: rgba(255,255,255,.34); border: 1px solid var(--senior-border-soft); border-radius: 7px; }
.node-detail span { color: #247fc5; font-size: 11px; font-weight: 800; }.node-detail h3 { margin: 3px 0; color: var(--senior-text-main); font-size: 14px; }.node-detail p { margin: 0; color: var(--senior-text-sub); font-size: 12px; }
.path-senior-page :deep(.el-button) {
  color: #fff !important;
  background: #1689ff !important;
  border-color: #1689ff !important;
}
.path-senior-page :deep(.el-button:hover),
.path-senior-page :deep(.el-button:focus) {
  color: #fff !important;
  background: #0876e8 !important;
  border-color: #0876e8 !important;
}
@keyframes pathNodePulse { 0% { transform: scale(.82); opacity: .9; } 100% { transform: scale(1.35); opacity: 0; } }
@media(max-width:900px){.path-senior-page{grid-template-columns:1fr;height:auto}.path-agent-card,.path-graph-card{min-height:520px}.path-summary{grid-template-columns:repeat(2,1fr)}.path-flow{justify-content:flex-start}}
</style>
