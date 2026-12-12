<template>
  <div class="codelab-page" :class="{ 'is-junior': userStore.stage === 3 }">
    <ProgrammingWorkspace
      :task="task"
      :resource-id="resourceId"
      :workflow="workflow"
      :resource-key="resourceKey"
      :plan-step="planStep"
      @back="router.back()"
    />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ProgrammingWorkspace from '@/components/senior/ProgrammingWorkspace.vue'
import { getJuniorState } from '@/api/junior'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const resourceId = ref(String(route.query.resourceId || ''))
const resourceKey = ref(String(route.query.resourceKey || ''))
const planStep = ref(String(route.query.planStep || ''))
const workflow = ref(Boolean(route.query.workflow))
const task = ref({
  title: String(route.query.title || '编程任务'),
  chapter: String(route.query.topic || ''),
  description: String(route.query.topic || '请先从练习测试中打开由智能体生成的编程资源。'),
  mode: String(route.query.mode || 'practice'),
  language: String(route.query.language || 'python'),
  starterCode: String(route.query.code || ''),
  completeCode: String(route.query.completeCode || ''),
  problem: {},
  tests: [],
  hints: []
})

async function locateCurrentCodeResource() {
  if (resourceId.value) return
  try {
    const state = await getJuniorState({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject
    })
    const item = (state?.resources || []).find(resource => resource.kind === 'code')
    if (!item?.resourceId) return
    resourceId.value = String(item.resourceId)
    resourceKey.value = String(item.resourceKey || '')
    planStep.value = String(item.planStep || '')
    workflow.value = true
    task.value = {
      ...task.value,
      title: item.title || task.value.title,
      chapter: item.topic || task.value.chapter,
      description: item.topic || task.value.description
    }
  } catch {
    // 请求拦截器负责显示服务错误；页面保持空任务，避免伪造智能体结果。
  }
}

onMounted(locateCurrentCodeResource)
</script>

<style scoped lang="scss">
.codelab-page {
  min-height: calc(100vh - 130px);
  height: calc(100vh - 130px);
  overflow: hidden;
}

/* 初中导航栏更高，工作台必须扣除真实导航高度才不会撑出幕布。 */
.codelab-page.is-junior {
  min-height: calc(100dvh - var(--junior-background-top, 190px) - 54px);
  height: calc(100dvh - var(--junior-background-top, 190px) - 54px);
}

.codelab-page :deep(.programming-workspace) {
  height: 100%;
  min-height: 0;
}
</style>
