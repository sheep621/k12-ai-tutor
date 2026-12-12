<template>
  <div class="wrong-review">
    <section class="review-layout">
      <JuniorCard class="progress-card" data-card-title="错题清理进度">
        <p class="progress-summary">
          当前累计总错题 <strong>{{ totalWrongCount }}</strong> 题，复盘后正确
          <strong>{{ correctedCount }}</strong> 题，还剩错题 <strong>{{ remainingWrongCount }}</strong> 题。
        </p>
        <div class="progress-count">{{ correctedCount }} / {{ totalWrongCount }}</div>
        <el-progress :percentage="progress" :stroke-width="12" :show-text="false" />
      </JuniorCard>

      <JuniorCard class="wrong-list-card" data-card-title="错题列表">
        <div v-loading="loading" class="wrong-list">
          <article v-for="w in pagedWrongs" :key="w.questionId" class="wrong-card">
            <div class="wrong-title">{{ w.question }}</div>
            <div class="answer-row"><b>我的答案：</b>{{ w.myAnswer || '未作答' }}</div>
            <div class="answer-row"><b>正确答案：</b>{{ w.rightAnswer }}</div>
            <div class="reason-box">
              <strong>核心错因</strong>
              <p>{{ reasonText(w) }}</p>
            </div>
            <div class="action-row">
              <el-button size="small" type="primary" @click="router.push({ path: '/chat', query: { ask: `请一步一步讲解这道错题：${w.question}` } })">
                让 AI 拆解
              </el-button>
              <el-button size="small" @click="router.push({ path: '/quiz', query: { topic: w.topic || userStore.currentSubject, auto: 1 } })">
                同类题再练
              </el-button>
            </div>
          </article>
          <el-empty v-if="!loading && !wrongs.length" description="暂时没有错题，继续保持" />
          <el-pagination
            v-if="wrongs.length > pageSize"
            v-model:current-page="currentPage"
            :page-size="pageSize"
            :total="wrongs.length"
            layout="prev, pager, next"
            class="wrong-pagination"
          />
        </div>
      </JuniorCard>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { getWrongbook } from '@/api/quiz'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const router = useRouter()
const userStore = useUserStore()
const wrongs = ref([])
const loading = ref(false)
const currentPage = ref(1)
const pageSize = 10
const correctedCount = computed(() => 0)
const totalWrongCount = computed(() => wrongs.value.length)
const remainingWrongCount = computed(() => Math.max(0, totalWrongCount.value - correctedCount.value))
const progress = computed(() => totalWrongCount.value
  ? Math.round(correctedCount.value * 100 / totalWrongCount.value)
  : 0)
const pagedWrongs = computed(() => {
  const start = (currentPage.value - 1) * pageSize
  return wrongs.value.slice(start, start + pageSize)
})

function reasonText(w) {
  return w.explain || `这道题与“${w.topic || userStore.currentSubject}”有关，建议先回到概念，再补做 2 道同类题。`
}

async function loadWrongbook() {
  loading.value = true
  try {
    wrongs.value = (await getWrongbook(userStore.userId, userStore.currentSubject)) || []
    currentPage.value = 1
  } finally {
    loading.value = false
  }
}

onMounted(loadWrongbook)
</script>

<style scoped lang="scss">
.wrong-review {
  max-width: 1040px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.review-layout {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.progress-card,
.wrong-list-card {
  --junior-card-line: 1.8px;
}

.progress-card {
  min-height: 144px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 10px;
}

.progress-summary {
  margin: 0;
  color: var(--text-sub);
  font-size: 17px;
  line-height: 1.7;
}

.progress-summary strong {
  color: var(--primary);
  font-size: 21px;
  font-weight: 900;
}

.progress-count {
  color: var(--text-main);
  font-size: 20px;
  font-weight: 900;
}

.wrong-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.wrong-pagination {
  align-self: center;
  margin-top: 8px;
}

.wrong-card {
  padding: 14px;
  border: 2px solid rgba(108, 202, 54, 0.72);
  border-radius: 0 18px 18px 18px;
  background: rgba(255, 255, 255, 0.16);
}

.wrong-title {
  font-weight: 900;
  margin-bottom: 8px;
}

.answer-row,
.reason-box p {
  color: var(--text-sub);
  line-height: 1.7;
}

.reason-box {
  margin-top: 8px;
}

.action-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 10px;
}

@media (max-width: 900px) {
  .progress-summary { font-size: 16px; }
}
</style>
