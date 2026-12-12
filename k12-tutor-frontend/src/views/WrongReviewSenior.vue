<template>
  <div class="wrong-review-senior">
    <FrostGlassCard class="review-shell">
      <header class="page-head">
        <div>
          <span class="page-kicker">错题复盘中心</span>
          <h1>错题速查</h1>
          <p>{{ userStore.currentSubject }} · 按当前学科查看需要重点复习的题目</p>
        </div>
        <div class="head-actions">
          <el-button plain @click="router.push({ path: '/evaluation', query: { mode: 'wrong' } })">
            <el-icon><DataAnalysis /></el-icon>错题分析
          </el-button>
          <el-button type="primary" :loading="loading" @click="loadWrongbook">
            <el-icon><Refresh /></el-icon>刷新
          </el-button>
        </div>
      </header>

      <section class="stats-grid" aria-label="错题统计">
        <article class="stat-item">
          <span class="stat-icon"><el-icon><Warning /></el-icon></span>
          <div><small>待复盘错题</small><strong>{{ wrongs.length }}</strong></div>
        </article>
        <article class="stat-item">
          <span class="stat-icon blue"><el-icon><Collection /></el-icon></span>
          <div><small>涉及知识点</small><strong>{{ topicCount }}</strong></div>
        </article>
        <article class="stat-item">
          <span class="stat-icon violet"><el-icon><TrendCharts /></el-icon></span>
          <div><small>高频薄弱主题</small><strong>{{ topTopic || '暂无' }}</strong></div>
        </article>
      </section>

      <section class="review-toolbar">
        <div>
          <h2>当前学科错题</h2>
          <span>共 {{ wrongs.length }} 道 · 错题内容来自你的真实作答记录</span>
        </div>
        <el-tag v-if="wrongs.length" type="warning" effect="plain">建议优先复盘高频主题</el-tag>
      </section>

      <div v-loading="loading" class="wrong-list">
        <article v-for="(wrong, index) in wrongs" :key="wrong.questionId || index" class="wrong-item">
          <div class="wrong-index">{{ String(index + 1).padStart(2, '0') }}</div>
          <div class="wrong-main">
            <div class="wrong-meta">
              <span class="topic-label">{{ wrong.topic || userStore.currentSubject }}</span>
              <span>{{ formatDate(wrong.createdAt) }}</span>
            </div>
            <h3>{{ wrong.question || '题目内容暂不可用' }}</h3>
            <div class="answer-grid">
              <div><span>我的答案</span><strong class="my-answer">{{ wrong.myAnswer || '未作答' }}</strong></div>
              <div><span>正确答案</span><strong class="right-answer">{{ wrong.rightAnswer || '暂无记录' }}</strong></div>
            </div>
            <div class="explain-box">
              <span>错因提示</span>
              <p>{{ wrong.explain || `建议回到“${wrong.topic || userStore.currentSubject}”的核心概念，先理解再练习。` }}</p>
            </div>
            <div class="item-actions">
              <el-button size="small" type="primary" @click="askAi(wrong)">
                <el-icon><ChatDotRound /></el-icon>让 AI 拆解
              </el-button>
              <el-button size="small" @click="practice(wrong)">
                <el-icon><EditPen /></el-icon>同类题再练
              </el-button>
              <el-button size="small" text type="primary" @click="analyse(wrong)">
                <el-icon><DataAnalysis /></el-icon>评估分析
              </el-button>
            </div>
          </div>
        </article>
        <div v-if="!loading && !wrongs.length" class="empty-state">
          <el-icon><CircleCheck /></el-icon>
          <h3>当前学科暂时没有错题</h3>
          <p>继续保持，完成新的练习后这里会自动更新。</p>
          <el-button type="primary" @click="router.push('/quiz')">去做练习</el-button>
        </div>
      </div>
    </FrostGlassCard>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  ChatDotRound, CircleCheck, Collection, DataAnalysis, EditPen, Refresh,
  TrendCharts, Warning
} from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { getWrongbook } from '@/api/quiz'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'

const router = useRouter()
const userStore = useUserStore()
const wrongs = ref([])
const loading = ref(false)

const topicFrequency = computed(() => {
  const counts = new Map()
  wrongs.value.forEach(item => {
    const topic = item.topic || userStore.currentSubject
    counts.set(topic, (counts.get(topic) || 0) + 1)
  })
  return [...counts.entries()].sort((a, b) => b[1] - a[1])
})
const topicCount = computed(() => topicFrequency.value.length)
const topTopic = computed(() => topicFrequency.value[0]?.[0] || '')

function formatDate(value) {
  if (!value) return '最近记录'
  return String(value).replace('T', ' ').slice(0, 16)
}

function askAi(item) {
  router.push({ path: '/chat', query: { ask: `请一步一步讲解这道错题：${item.question || ''}` } })
}

function practice(item) {
  router.push({ path: '/quiz', query: { topic: item.topic || userStore.currentSubject, auto: 1 } })
}

function analyse(item) {
  router.push({ path: '/evaluation', query: { mode: 'wrong', qid: item.questionId } })
}

async function loadWrongbook() {
  if (!userStore.userId) return
  loading.value = true
  try {
    wrongs.value = (await getWrongbook(userStore.userId, userStore.currentSubject)) || []
  } catch {
    wrongs.value = []
  } finally {
    loading.value = false
  }
}

watch(() => userStore.currentSubject, loadWrongbook)
onMounted(loadWrongbook)
</script>

<style scoped lang="scss">
.wrong-review-senior { min-height: calc(100vh - 170px); }
.review-shell { width: 100%; min-height: calc(100vh - 190px); }
.page-head { display:flex; align-items:flex-start; justify-content:space-between; gap:20px; padding-bottom:18px; border-bottom:1px solid var(--senior-border-soft); }
.page-kicker { color:#247fc5; font-size:10px; font-weight:900; letter-spacing:.08em; }
.page-head h1 { margin:6px 0 5px; color:var(--senior-text-main); font-size:23px; }
.page-head p { margin:0; color:var(--senior-text-sub); font-size:11px; }
.head-actions { display:flex; gap:8px; flex-shrink:0; }
.stats-grid { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:10px; margin:16px 0; }
.stat-item { display:flex; align-items:center; gap:11px; min-width:0; padding:13px 14px; border:1px solid var(--senior-border-soft); background:rgba(255,255,255,.25); }
.stat-icon { display:grid; place-items:center; width:34px; height:34px; flex:0 0 34px; color:#d88724; background:rgba(255,190,82,.16); border:1px solid rgba(216,135,36,.24); }
.stat-icon.blue { color:#247fc5; background:rgba(49,139,211,.12); border-color:rgba(49,139,211,.22); }
.stat-icon.violet { color:#6755c9; background:rgba(103,85,201,.12); border-color:rgba(103,85,201,.22); }
.stat-item small { display:block; color:var(--senior-text-sub); font-size:10px; }
.stat-item strong { display:block; max-width:100%; overflow:hidden; color:var(--senior-text-main); font-size:18px; text-overflow:ellipsis; white-space:nowrap; }
.review-toolbar { display:flex; justify-content:space-between; align-items:center; gap:14px; padding:14px 0 10px; }
.review-toolbar h2 { margin:0 0 4px; color:var(--senior-text-main); font-size:15px; }
.review-toolbar span { color:var(--senior-text-sub); font-size:10px; }
.wrong-list { min-height:260px; display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:11px; }
.wrong-item { display:flex; min-width:0; border:1px solid var(--senior-border-soft); background:rgba(255,255,255,.28); transition:border-color .18s ease, background .18s ease; }
.wrong-item:hover { border-color:var(--senior-border-glow); background:rgba(235,247,255,.42); }
.wrong-index { display:flex; align-items:flex-start; justify-content:center; width:43px; flex:0 0 43px; padding-top:17px; color:#247fc5; background:rgba(49,139,211,.08); font-size:13px; font-weight:900; }
.wrong-main { min-width:0; padding:14px 15px 13px; }
.wrong-meta { display:flex; align-items:center; justify-content:space-between; gap:8px; color:var(--senior-text-sub); font-size:9px; }
.topic-label { overflow:hidden; color:#247fc5; font-weight:900; text-overflow:ellipsis; white-space:nowrap; }
.wrong-main h3 { margin:9px 0 12px; color:var(--senior-text-main); font-size:12px; line-height:1.65; }
.answer-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:8px; }
.answer-grid > div { min-width:0; padding:8px 9px; background:rgba(241,247,251,.58); }
.answer-grid span,.explain-box > span { display:block; color:var(--senior-text-sub); font-size:9px; }
.answer-grid strong { display:block; margin-top:4px; overflow:hidden; font-size:10px; text-overflow:ellipsis; white-space:nowrap; }
.my-answer { color:#b56565; }.right-answer { color:#31805d; }
.explain-box { margin-top:9px; padding:9px 10px; border-left:2px solid rgba(216,135,36,.55); background:rgba(255,248,231,.52); }
.explain-box p { margin:4px 0 0; color:#617b8d; font-size:10px; line-height:1.6; }
.item-actions { display:flex; flex-wrap:wrap; gap:5px; margin-top:11px; }
.item-actions .el-button { margin:0; }
.empty-state { grid-column:1 / -1; min-height:310px; display:flex; flex-direction:column; align-items:center; justify-content:center; text-align:center; color:var(--senior-text-sub); }
.empty-state > .el-icon { color:#31805d; font-size:38px; }.empty-state h3 { margin:12px 0 4px; color:var(--senior-text-main); font-size:15px; }.empty-state p { margin:0 0 14px; font-size:10px; }
@media (max-width: 820px) { .wrong-list { grid-template-columns:1fr; } }
@media (max-width: 620px) { .page-head,.review-toolbar { flex-direction:column; align-items:stretch; }.head-actions { justify-content:flex-start; }.stats-grid { grid-template-columns:1fr; }.stat-item strong { font-size:16px; } }
</style>
