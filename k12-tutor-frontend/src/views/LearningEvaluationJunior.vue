<template>
  <div class="evaluation-junior">
    <JuniorCard class="eval-head" data-card-title="学习评估">
      <el-button type="primary" :loading="running" @click="run('progress')">开始评估</el-button>
    </JuniorCard>

    <section class="eval-grid">
      <JuniorCard
        v-for="item in evalItems"
        :key="item.mode"
        clickable
        class="eval-action"
        :data-card-title="item.title"
        @click="run(item.mode)"
      >
        <div class="eval-icon">{{ item.icon }}</div>
      </JuniorCard>
    </section>

    <section class="eval-layout">
      <JuniorCard class="agent-card" data-card-title="学习评估智能体">
        <div class="agent-box">
          <div class="agent-logo">🤖</div>
          <div>
            <strong>学习评估智能体</strong>
            <p>点击上方卡片后，我会给你一句结论和三个下一步建议。</p>
          </div>
        </div>
        <div v-if="currentEval" class="report-box">
          <div class="report-head">
            <strong>{{ activeTitle }}</strong>
            <span>{{ (currentEval.createdAt || '').slice(0, 16) }}</span>
          </div>
          <div class="md-body" v-html="renderMd(currentEval.report || '')"></div>
          <div v-if="currentEval.pathScore != null" class="path-score-summary">
            <strong>当前路径 {{ currentEval.pathScore }} 分</strong>
            <span>完成度 {{ currentEval.completionScore }}%</span>
            <span>正确率 {{ currentEval.accuracyScore }}%</span>
            <b>{{ currentEval.passed ? '进入下一章节' : '重新规划当前章节' }}</b>
          </div>
        </div>
        <el-empty v-else description="先选择一种评估" />
        <div v-if="activeMode === 'wrong' && wrongAnalysisReady" class="wrong-practice-action">
          <el-button type="primary" :loading="practiceLoading" @click="generateWrongPracticeNow">
            根据错题分析生成一批新习题
          </el-button>
          <small>独立于当前学习路径，不改变章节进度。</small>
        </div>
      </JuniorCard>

      <JuniorCard data-card-title="下一步建议">
        <div class="suggestion-list">
          <div v-for="(s, i) in suggestions" :key="i" class="suggestion-item">
            <span>{{ i + 1 }}</span>
            <p>{{ s }}</p>
          </div>
        </div>
      </JuniorCard>
    </section>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { generateWrongPractice, previewEvaluation, runEvaluation } from '@/api/evaluation'
import { renderMd } from '@/composables/useMarkdown'
import JuniorCard from '@/components/junior/JuniorCard.vue'

const userStore = useUserStore()
const router = useRouter()
const running = ref(false)
const activeMode = ref('')
const currentEval = ref(null)
const wrongAnalysisReady = ref(false)
const practiceLoading = ref(false)

const evalItems = [
  { mode: 'progress', icon: '📈', title: '进度评估', desc: '看看学习路径完成到哪一步。' },
  { mode: 'wrong', icon: '📕', title: '错因评估', desc: '找出最主要的错题原因。' },
  { mode: 'gap', icon: '🎯', title: '薄弱点评估', desc: '比较目标和当前掌握情况。' },
  { mode: 'overall', icon: '🌱', title: '成长反馈', desc: '生成一次完整学习效果反馈。' }
]

const activeTitle = computed(() => evalItems.find(i => i.mode === activeMode.value)?.title || '评估报告')
const suggestions = computed(() => currentEval.value?.suggestions?.length
  ? currentEval.value.suggestions
  : ['先完成当前路径节点', '做 5 道小测检查掌握度', '复盘一个主要错因'])

async function run(mode) {
  running.value = true
  activeMode.value = mode
  wrongAnalysisReady.value = false
  try {
    if (mode === 'overall') {
      currentEval.value = await runEvaluation({
        userId: userStore.userId,
        stage: userStore.stage,
        subject: userStore.currentSubject,
        mode
      })
    } else {
      currentEval.value = await previewEvaluation({
        userId: userStore.userId,
        stage: userStore.stage,
        subject: userStore.currentSubject,
        mode
      })
    }
    ElMessage.success('评估完成')
    wrongAnalysisReady.value = mode === 'wrong'
  } finally {
    running.value = false
  }
}

async function generateWrongPracticeNow() {
  if (practiceLoading.value) return
  practiceLoading.value = true
  try {
    const result = await generateWrongPractice({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject, count: 8 })
    if (!result?.quiz?.quizId) throw new Error('新习题生成结果为空')
    ElMessage.success('错题专项新习题已生成')
    router.push({ path: '/quiz', query: { quizId: result.quiz.quizId } })
  } catch (error) {
    ElMessage.error(error?.message || '错题专项练习生成失败，请稍后重试')
  } finally {
    practiceLoading.value = false
  }
}
</script>

<style scoped lang="scss">
.evaluation-junior {
  max-width: 1080px;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.eval-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
}

.eval-head h1 {
  margin: 0;
}

.eval-head p,
.agent-box p,
.suggestion-item p {
  color: var(--text-sub);
  margin: 0;
  line-height: 1.65;
}

.eval-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
}

.eval-action {
  text-align: center;
}

.eval-icon {
  font-size: 34px;
}

.eval-layout {
  display: grid;
  grid-template-columns: 1fr 340px;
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

.report-box {
  border-radius: 14px;
  background: var(--bg-soft);
  padding: 14px;
  max-height: 420px;
  overflow-y: auto;
}

.report-head {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
  color: var(--primary);
}

.suggestion-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.suggestion-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 10px;
  border: 2px solid rgba(108, 202, 54, 0.62);
  border-radius: 0 16px 16px 16px;
  background: rgba(255, 255, 255, 0.16);
}

.suggestion-item span {
  width: 26px;
  height: 26px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  color: #fff;
  background: var(--primary);
  font-weight: 900;
  flex-shrink: 0;
}

.wrong-practice-action { margin-top:14px; padding:11px; border:1px dashed rgba(108,202,54,.62); background:rgba(238,255,232,.35); }
.wrong-practice-action small { display:block; margin-top:7px; color:var(--text-sub); }
.path-score-summary { display:flex; align-items:center; gap:10px; flex-wrap:wrap; margin-top:12px; padding:10px 11px; border-left:3px solid var(--primary); background:rgba(238,255,232,.45); color:var(--text-sub); font-size:12px; }.path-score-summary strong{color:var(--text-main);font-size:15px}.path-score-summary b{margin-left:auto;color:var(--primary)}

@media (max-width: 900px) {
  .eval-head,
  .eval-grid,
  .eval-layout {
    grid-template-columns: 1fr;
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
