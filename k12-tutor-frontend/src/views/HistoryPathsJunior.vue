<template>
  <div class="history-paths-page">
    <JuniorCard class="history-page-card" :data-card-title="text.pageTitle">
      <div v-if="pagedPaths.length" class="history-queue-list">
        <article v-for="item in pagedPaths" :key="item.pathId" class="history-queue-group">
          <header class="history-queue-head">
            <div>
              <h2>{{ item.goal }}</h2>
              <p>{{ pathMeta(item) }}</p>
            </div>
            <span class="path-status" :class="item.status === 'done' ? 'done' : 'active'">
              {{ item.status === 'done' ? text.completed : text.inProgress }}
            </span>
          </header>

          <div class="history-step-list">
            <article
              v-for="(node, index) in stepsFor(item)"
              :key="node.nodeId || node.id || `${item.pathId}-${index}`"
              class="history-step-card"
              :class="node.status === 'done' ? 'done' : ''"
            >
              <span class="lesson-tab">{{ lessonOrderLabel(index) }}</span>
              <div class="step-main">
                <h3>{{ resourceTypeLabel(node.kind) }}</h3>
                <p>{{ resourceCardTitle(node, item) }}</p>
                <el-button
                  class="step-resource-btn"
                  size="small"
                  :class="{ done: node.status === 'done' }"
                  @click="continuePath(item, node)"
                >
                  {{ node.status === 'done' ? text.learned : text.learn }}
                </el-button>
              </div>
              <span class="step-state-tab">{{ stepStateLabel(node) }}</span>
            </article>

          </div>
        </article>
      </div>
      <el-empty v-else :description="text.empty" />

      <div v-if="historyPaths.length > pageSize" class="pagination-row">
        <el-pagination
          v-model:current-page="currentPage"
          :page-size="pageSize"
          :total="historyPaths.length"
          layout="prev, pager, next"
        />
      </div>
    </JuniorCard>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const router = useRouter()
const userStore = useUserStore()
const historyPaths = ref([])
const currentPage = ref(1)
const pageSize = 10

const text = {
  pageTitle: '\u5386\u53f2\u5b66\u4e60\u8def\u5f84',
  completed: '\u5df2\u5b8c\u6210',
  inProgress: '\u8fdb\u884c\u4e2d',
  learned: '\u5df2\u5b66\u4e60',
  learn: '\u53bb\u5b66\u4e60',
  evaluation: '\u5b66\u4e60\u8bc4\u4f30',
  goEvaluation: '\u53bb\u8bc4\u4f30',
  unavailable: '\u672a\u5f00\u653e',
  evaluationHint: '\u5b8c\u6210\u5f53\u524d\u5b66\u4e60\u961f\u5217\u540e\uff0c\u5373\u53ef\u8fdb\u884c\u5b66\u4e60\u8bc4\u4f30\u3002',
  defaultKnowledge: '\u5f53\u524d\u7ae0\u8282\u6838\u5fc3\u77e5\u8bc6\u70b9',
  empty: '\u6682\u65e0\u5386\u53f2\u5b66\u4e60\u8def\u5f84'
}

const pagedPaths = computed(() => {
  const start = (currentPage.value - 1) * pageSize
  return historyPaths.value.slice(start, start + pageSize)
})

function historyStorageKey(subject = userStore.currentSubject) {
  return `junior_history_paths_${userStore.userId}_${subject || 'subject'}`
}

function loadHistoryPaths() {
  try {
    const subject = userStore.currentSubject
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

function stepsFor(item) {
  if (Array.isArray(item.resources) && item.resources.length) {
    return item.resources
      .filter(resource => ['ppt', 'mindmap', 'video', 'animation'].includes(resource.kind))
      .sort((a, b) => Number(a.sequence || 0) - Number(b.sequence || 0))
      .map(resource => ({
        ...resource,
        nodeId: resource.resourceKey,
        title: resource.title,
        knowledgePoint: resource.pathNodeTitle || resource.topic,
        status: resource.completed ? 'done' : 'pending'
      }))
  }
  if (Array.isArray(item.nodes) && item.nodes.length) return item.nodes
  return [{ nodeId: `${item.pathId}-summary`, title: item.goal, knowledgePoint: text.defaultKnowledge, status: item.status === 'done' ? 'done' : 'pending' }]
}

function lessonOrderLabel(index) {
  return `\u7b2c${index + 1}\u8bfe`
}

function resourceTypeLabel(kind) {
  return {
    ppt: 'PPT\u8bfe\u4ef6',
    mindmap: '\u601d\u7ef4\u5bfc\u56fe',
    video: '\u6559\u5b66\u89c6\u9891',
    animation: '\u6559\u5b66\u52a8\u753b'
  }[kind] || '\u5b66\u4e60\u8d44\u6e90'
}

function resourceCardTitle(node, item) {
  const source = node?.chapterTitle || node?.topic || node?.title || node?.knowledgePoint || item?.goal || ''
  const chapter = String(source).split(/[\uff1a:]/)[0].trim()
  return chapter || text.defaultKnowledge
}

function stepStateLabel(node) {
  return node.status === 'done' ? text.completed : text.learn
}

function pathMeta(item) {
  const nodes = item.nodeCount || stepsFor(item).length
  return `${item.subject || userStore.currentSubject} \u00b7 ${nodes}\u4e2a\u8282\u70b9 \u00b7 ${item.completedAt || ''}`
}

function continuePath(item, node) {
  if (!node?.resourceId) {
    router.push({ path: '/resources', query: { topic: item.subject || userStore.currentSubject } })
    return
  }
  const path = ['video', 'animation'].includes(node.kind)
    ? '/resources/video/' + node.resourceId
    : node.kind === 'mindmap' ? '/resources/mindmap/' + node.resourceId : '/resources/doc/' + node.resourceId
  router.push({ path, query: { history: 1 } })
}

onMounted(loadHistoryPaths)
watch(() => userStore.currentSubject, () => {
  currentPage.value = 1
  loadHistoryPaths()
})
</script>

<style scoped lang="scss">
.history-paths-page {
  max-width: 1120px;
  margin: 0 auto;
}

.history-queue-list {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.history-queue-group {
  padding: 18px;
  border: 1.8px solid rgba(108, 202, 54, .68);
  border-radius: 20px;
  background: rgba(255, 255, 255, .18);
}

.history-queue-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.history-queue-head h2,
.history-queue-head p {
  margin: 0;
}

.history-queue-head h2 {
  color: var(--text-main);
  font-size: 18px;
  line-height: 1.4;
}

.history-queue-head p {
  margin-top: 5px;
  color: var(--text-sub);
  font-size: 12px;
}

.path-status {
  flex: 0 0 auto;
  padding: 4px 9px;
  border-radius: 999px;
  color: #fff;
  background: #00b96b;
  font-size: 12px;
  font-weight: 800;
}

.path-status.done {
  background: rgba(0, 185, 107, .42);
}

.history-step-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: 0 14px;
}

.history-step-card {
  position: relative;
  display: block;
  min-height: 168px;
  aspect-ratio: 855 / 533;
  padding: calc(14.4% + 5px) 9.4% 12.5% calc(8.7% + 5px);
  background: transparent;
  border: 0;
  transition: transform .2s ease;
}

.history-step-card::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 0;
  background: url('@/assets/images/junior-lesson-card.png') center / 100% 100% no-repeat;
  pointer-events: none;
}

.history-step-card > * {
  position: relative;
  z-index: 1;
}

.history-step-card.done::before,
.evaluation-step-card.locked::before {
  opacity: .36;
}

.lesson-tab,
.step-state-tab {
  position: absolute;
  color: #00b96b;
  background: transparent;
  font-weight: 900;
  line-height: 1;
  white-space: nowrap;
}

.lesson-tab {
  top: calc(13.5% - 5px);
  left: 10.4%;
  transform: translateY(-100%);
  font-size: clamp(13px, 1.35vw, 19px);
}

.step-state-tab {
  right: 8.4%;
  bottom: 9.2%;
  min-width: 78px;
  text-align: center;
  font-size: clamp(13px, 1.25vw, 18px);
}

.history-step-card.done .lesson-tab,
.history-step-card.done .step-state-tab,
.evaluation-step-card.locked .lesson-tab,
.evaluation-step-card.locked .step-state-tab,
.evaluation-step-card.locked h3,
.evaluation-step-card.locked p {
  color: rgba(0, 185, 107, .38);
}

.step-main {
  min-width: 0;
  height: 100%;
}

.step-main h3 {
  margin: 0;
  color: var(--text-main);
  font-size: clamp(15px, 1.25vw, 22px);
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
  bottom: 5.6%;
  left: 50%;
  min-width: 76px;
  transform: translateX(-50%);
  color: #fff;
  border-color: #00b96b;
  background: #00b96b;
  font-weight: 900;
}

.step-resource-btn.done {
  border-color: rgba(0, 185, 107, .36);
  background: rgba(0, 185, 107, .36);
}

.pagination-row {
  display: flex;
  justify-content: center;
  margin-top: 18px;
}

@media (max-width: 720px) {
  .history-queue-group {
    padding: 14px;
  }

  .history-step-list {
    grid-template-columns: 1fr;
  }
}
</style>
