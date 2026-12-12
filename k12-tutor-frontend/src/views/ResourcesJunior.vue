<template>
  <div class="resources-junior">
    <JuniorCard class="resource-head" data-card-title="资源中心">
      <el-button type="primary" :loading="planning" @click="router.push('/path')">
        {{ planning ? '正在自动规划...' : '查看学习路径' }}
      </el-button>
    </JuniorCard>

    <JuniorCard class="plan-card" data-card-title="智能体资源规划">
      <div class="section-head">
        <span class="plan-pill">{{ activeStep ? `当前优先级 ${activeStep.priority}` : '等待路径' }}</span>
      </div>
      <div v-if="juniorPlan?.steps?.length" class="step-strip">
        <button
          v-for="step in juniorPlan.steps"
          :key="step.stepId"
          type="button"
          class="step-chip"
          :class="step.status"
          @click="openStepResource(step)"
        >
          <strong>{{ step.priority }}</strong>
          <span>{{ step.topic }}</span>
          <small>{{ stepStatusLabel(step) }}</small>
        </button>
      </div>
      <div v-if="activeStep" class="current-task">
        <div>
          <span class="task-kicker">当前任务</span>
          <h3>{{ activeStep.resourceDone ? '完成配套练习' : '学习优先资源' }}</h3>
          <p>
            {{ activeStep.resourceDone
              ? `练习主题：${activeStep.topic}，完成后自动进入下一优先级。`
              : `资源：${activeStep.resourceTitle}。学完后再做配套练习。` }}
          </p>
        </div>
        <div class="task-actions">
          <el-button type="primary" @click="openStepResource(activeStep)">去学习</el-button>
          <el-button :disabled="!activeStep.resourceDone" @click="openStepPractice(activeStep)">
            {{ activeStep.practiceType === 'code' ? '编程练习' : '习题练习' }}
          </el-button>
        </div>
      </div>
      <el-empty v-else description="暂无自动规划，请先到学习路径页生成路径" />
    </JuniorCard>

    <JuniorCard data-card-title="资源列表">
      <div class="type-row">
        <button
          v-for="t in typeTabs"
          :key="t.value"
          type="button"
          class="type-btn"
          :class="{ active: curType === t.value }"
          @click="curType = t.value; loadList()"
        >
          {{ t.label }}
        </button>
      </div>

      <div v-loading="loading || planning" class="res-grid">
        <article v-for="r in displayList" :key="r.resourceId" class="res-card" @click="openResource(r)">
          <span v-if="planStepByResource(r)" class="priority-badge">P{{ planStepByResource(r).priority }}</span>
          <div class="res-cover">{{ r.coverEmoji || typeEmoji(r.type) }}</div>
          <h3>{{ r.title }}</h3>
          <p>{{ r.topic || '推荐学习资源' }}</p>
          <div class="tag-row">
            <el-tag size="small">{{ sourceLabel(r.source) }}</el-tag>
            <el-tag v-if="planStepByResource(r)" size="small" type="success">
              {{ stepStatusLabel(planStepByResource(r)) }}
            </el-tag>
          </div>
        </article>
        <el-empty v-if="!loading && !planning && !displayList.length" description="暂无资源，请先生成学习路径" style="grid-column: 1 / -1" />
      </div>
    </JuniorCard>
  </div>
</template>

<script setup>
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { listResources } from '@/api/resource'
import { getCurrentPath } from '@/api/path'
import {
  ensureJuniorResourcePlan,
  getActiveJuniorStep,
  getPracticeRouteForStep,
  getResourceRouteForStep,
  sortResourcesByJuniorPlan
} from '@/composables/useJuniorLearningPlan'
import { useStudyTimer } from '@/composables/useStudyTimer'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
useStudyTimer('resource')

const typeTabs = [
  { value: 'all', label: '全部' },
  { value: 'doc', label: '讲解' },
  { value: 'ppt', label: '例题' },
  { value: 'video', label: '视频' },
  { value: 'animation', label: '动画' }
]
const curType = ref(String(route.query.type || 'all'))
const list = ref([])
const loading = ref(false)
const planning = ref(false)
const juniorPlan = ref(null)
const path = ref(null)

const activeStep = computed(() => getActiveJuniorStep(juniorPlan.value))
const displayList = computed(() => {
  const sorted = sortResourcesByJuniorPlan(list.value, juniorPlan.value)
  if (curType.value === 'all') return sorted
  return sorted.filter(item => item.type === curType.value)
})

function typeEmoji(type) {
  return { doc: '📄', ppt: '🧩', video: '🎞️', animation: '🎬', storybook: '📖' }[type] || '📦'
}

function sourceLabel(source) {
  return { generated: 'AI生成', uploaded: '上传', builtin: '内置' }[source] || source || '资源'
}

async function loadList() {
  loading.value = true
  try {
    const params = { userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject }
    list.value = ((await listResources(params)) || []).filter(r => !['quiz', 'code'].includes(r.type)).slice(0, 24)
  } finally {
    loading.value = false
  }
}

function openResource(r) {
  const step = planStepByResource(r)
  if (step) {
    router.push(getResourceRouteForStep(step))
    return
  }
  if (r.type === 'animation') {
    router.push({ path: '/animation', query: { topic: r.topic || r.title, auto: 1 } })
    return
  }
  router.push(`/resource/${r.resourceId}`)
}

function openStepResource(step) {
  router.push(getResourceRouteForStep(step))
}

function openStepPractice(step) {
  router.push(getPracticeRouteForStep(step))
}

function planStepByResource(resource) {
  return juniorPlan.value?.steps?.find(step => String(step.resourceId) === String(resource.resourceId))
}

function stepStatusLabel(step) {
  if (!step) return ''
  if (step.status === 'done') return '已完成'
  if (step.status === 'practice') return step.practiceType === 'code' ? '待编程练习' : '待习题练习'
  return '待学习资源'
}

async function loadAutoPlan() {
  planning.value = true
  try {
    path.value = await getCurrentPath(userStore.userId, userStore.currentSubject, userStore.stage)
    if (path.value?.nodes?.length) {
      juniorPlan.value = await ensureJuniorResourcePlan(path.value, userStore)
    }
    await loadList()
  } finally {
    planning.value = false
  }
}

onMounted(loadAutoPlan)
</script>

<style scoped lang="scss">
.resources-junior {
  max-width: 1080px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.resource-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
}

.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
}

.section-head h2 {
  margin: 0 0 5px;
}

.section-head p {
  margin: 0;
  color: var(--text-sub);
}

.plan-pill {
  color: #fff;
  background: var(--primary);
  border-radius: 999px;
  padding: 7px 13px;
  font-weight: 900;
  white-space: nowrap;
}

.step-strip {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 10px;
  margin-top: 14px;
}

.step-chip {
  display: grid;
  grid-template-columns: 32px 1fr;
  gap: 8px;
  align-items: center;
  border: 1px solid var(--border-color);
  border-radius: 14px;
  background: var(--bg-soft);
  color: var(--text-main);
  cursor: pointer;
  padding: 10px;
  text-align: left;
}

.step-chip strong {
  grid-row: span 2;
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: var(--primary);
  color: #fff;
}

.step-chip span {
  font-weight: 900;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.step-chip small {
  color: var(--text-sub);
}

.step-chip.practice {
  border-color: var(--primary-light);
}

.step-chip.done {
  opacity: .72;
  border-color: rgba(54, 179, 107, .45);
}

.current-task {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  margin-top: 14px;
  padding: 14px;
  border-radius: 16px;
  background: linear-gradient(135deg, rgba(79,107,237,.10), rgba(54,179,107,.08));
  border: 1px solid var(--primary-light);
}

.task-kicker {
  color: var(--primary);
  font-size: 12px;
  font-weight: 900;
}

.current-task h3 {
  margin: 5px 0;
  color: var(--text-main);
}

.current-task p {
  margin: 0;
  color: var(--text-sub);
  line-height: 1.6;
}

.task-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.resource-head h1 {
  margin: 0;
}

.res-card p {
  color: var(--text-sub);
  margin: 0;
}

.type-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.type-btn {
  border: 1px solid var(--border-color);
  border-radius: 999px;
  background: var(--bg-soft);
  color: var(--text-main);
  cursor: pointer;
  font-weight: 800;
  padding: 8px 14px;
}

.type-btn.active {
  color: #fff;
  background: var(--primary);
}

.res-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 12px;
}

.res-card {
  min-height: 170px;
  border: 2px solid rgba(108, 202, 54, 0.72);
  border-radius: 0 18px 18px 18px;
  background: rgba(255, 255, 255, 0.16);
  padding: 16px;
  text-align: center;
  cursor: pointer;
  transition: transform .18s ease;
  position: relative;
}

.res-card:hover {
  transform: translateY(-3px);
  border-color: rgba(82, 196, 26, 0.88);
}

.res-cover {
  font-size: 40px;
}

.res-card h3 {
  margin: 8px 0 6px;
  font-size: 16px;
}

.priority-badge {
  position: absolute;
  top: 10px;
  right: 10px;
  color: #fff;
  background: var(--primary);
  border-radius: 999px;
  font-weight: 900;
  font-size: 12px;
  padding: 3px 8px;
}

.tag-row {
  display: flex;
  justify-content: center;
  gap: 6px;
  flex-wrap: wrap;
}

@media (max-width: 760px) {
  .resource-head {
    flex-direction: column;
    align-items: stretch;
  }

  .current-task {
    flex-direction: column;
    align-items: stretch;
  }

  .task-actions {
    flex-direction: column;
  }
}
</style>
