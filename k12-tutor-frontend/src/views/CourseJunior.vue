<template>
  <div class="junior-course">
    <JuniorCard class="course-head" :data-card-title="activePointName">
      <el-button type="primary" @click="router.push({ path: '/quiz', query: { topic: activePointName } })">
        做 5 题小测
      </el-button>
    </JuniorCard>

    <section class="course-layout">
      <JuniorCard class="chapter-card" data-card-title="知识点">
        <div v-loading="loading" class="point-list">
          <button
            v-for="p in points"
            :key="p.pointId || p.name"
            type="button"
            class="point-btn"
            :class="{ active: p.name === activePointName }"
            @click="activePoint = p"
          >
            {{ p.name }}
          </button>
          <el-empty v-if="!loading && !points.length" description="暂无知识点" />
        </div>
      </JuniorCard>

      <main class="learn-stack">
        <JuniorCard data-card-title="第一步">
          <h2>{{ activePointName }} 是什么？</h2>
          <p class="explain">{{ activePoint?.desc || `先理解${activePointName}的定义、条件和常见用法。遇到复杂问题时，先找关键词，再判断用哪条规则。` }}</p>
          <div class="keyword-row">
            <span v-for="k in keywords" :key="k">{{ k }}</span>
          </div>
        </JuniorCard>

        <JuniorCard data-card-title="第二步">
          <h2>例题拆解</h2>
          <ol class="step-list">
            <li>读题时先圈出已知条件。</li>
            <li>判断题目考的是哪个知识点。</li>
            <li>写出第一步，再按步骤推进。</li>
            <li>最后检查答案是否符合题意。</li>
          </ol>
        </JuniorCard>

        <JuniorCard data-card-title="第三步">
          <h2>你来回答</h2>
          <p class="explain">如果题目问到“为什么”，先说原因，再说结论。</p>
          <div class="action-row">
            <el-button type="primary" @click="router.push({ path: '/chat', query: { ask: `请一步一步讲解${activePointName}` } })">
              问 AI
            </el-button>
            <el-button @click="router.push({ path: '/quiz', query: { topic: activePointName, auto: 1 } })">
              练一练
            </el-button>
          </div>
        </JuniorCard>
      </main>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { getChapters } from '@/api/knowledge'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const chapters = ref([])
const activePoint = ref(null)

const points = computed(() => chapters.value.flatMap(c => c.points || []))
const activePointName = computed(() => activePoint.value?.name || String(route.query.point || `${userStore.currentSubject}核心知识点`))
const keywords = computed(() => [userStore.currentSubject, '关键词', '第一步', '易错点'])

async function loadChapters() {
  loading.value = true
  try {
    chapters.value = (await getChapters(userStore.stage, userStore.currentSubject, userStore.textbook, userStore.grade)) || []
    const queryPoint = String(route.query.point || '')
    activePoint.value = points.value.find(p => p.name === queryPoint) || points.value[0] || null
  } finally {
    loading.value = false
  }
}

onMounted(loadChapters)
</script>

<style scoped lang="scss">
.junior-course {
  max-width: 1120px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.course-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 18px;
}

.course-head h1 {
  margin: 0;
  font-size: 26px;
}

.explain {
  color: var(--text-sub);
  line-height: 1.75;
}

.course-layout {
  display: grid;
  grid-template-columns: 280px 1fr;
  gap: 14px;
}

.point-list,
.learn-stack {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.point-btn {
  border: 1px solid var(--border-color);
  background: var(--bg-soft);
  color: var(--text-main);
  border-radius: 12px;
  padding: 10px 12px;
  text-align: left;
  cursor: pointer;
  font-weight: 800;
}

.point-btn.active {
  color: #fff;
  background: var(--primary);
}

.keyword-row,
.action-row {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.keyword-row span {
  color: var(--primary);
  background: var(--bg-soft);
  border-radius: 999px;
  padding: 5px 11px;
  font-weight: 800;
}

.step-list {
  margin: 0;
  padding-left: 20px;
  color: var(--text-main);
  line-height: 1.9;
}

@media (max-width: 900px) {
  .course-head,
  .course-layout {
    grid-template-columns: 1fr;
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
