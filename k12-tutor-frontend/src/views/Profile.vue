<!--
  学生画像 & 学习路径 & 效果评估页
  - 画像: /api/profile/get 雷达图(ECharts) + 兴趣标签 + 总结; 刷新按钮 /api/profile/refresh
  - 学习路径: stage3/4 用时间线展示节点, 可标记完成 PUT /api/path/progress
  - 效果评估: POST /api/evaluation/run 生成 markdown 报告 + 历史列表
-->
<template>
  <div class="profile-page">
    <!-- ===== 学生画像 ===== -->
    <div class="k-card sec">
      <div class="sec-head">
        <span class="sec-title">🧭 学生画像</span>
        <el-button type="primary" size="small" :loading="refreshing" @click="doRefresh">🔄 重新分析</el-button>
      </div>
      <div v-loading="profileLoading" class="profile-body">
        <template v-if="profile">
          <div ref="radarRef" class="radar-box" />
          <div class="profile-info">
            <div class="sum-title">📋 综合评价</div>
            <p class="sum-text">{{ profile.summary || '暂无评价, 多学习一会儿再来看看~' }}</p>
            <div class="sum-title">💗 兴趣标签</div>
            <div class="tags">
              <el-tag v-for="(t, i) in profile.interests || []" :key="i" effect="light" round>{{ t }}</el-tag>
              <span v-if="!(profile.interests || []).length" class="k-sub">暂无</span>
            </div>
            <div class="dim-comments">
              <div v-for="d in profile.dimensions || []" :key="d.name" class="dim-item">
                <b>{{ d.name }}</b> {{ d.score }}分 <span class="k-sub">{{ d.comment }}</span>
              </div>
            </div>
          </div>
        </template>
        <el-empty v-else-if="!profileLoading" description="暂无画像, 点击右上角开始分析" />
      </div>
    </div>

    <!-- ===== 学习路径 ===== -->
    <div class="k-card sec">
      <div class="sec-head">
        <span class="sec-title">🛤️ 学习路径</span>
        <span v-if="path" class="k-sub">目标: {{ path.goal }}</span>
      </div>
      <el-timeline v-if="path && path.nodes?.length" class="path-timeline">
        <el-timeline-item v-for="n in path.nodes" :key="n.nodeId"
          :type="n.status === 'done' ? 'success' : n.status === 'doing' ? 'primary' : 'info'"
          :hollow="n.status === 'pending'">
          <div class="path-node">
            <div>
              <span class="node-title">{{ n.seq }}. {{ n.title }}</span>
              <span class="k-sub node-kp"> {{ n.knowledgePoint }}</span>
            </div>
            <el-button v-if="n.status !== 'done'" size="small" type="success" plain
              @click="markDone(n)">标记完成</el-button>
            <el-tag v-else type="success" size="small">已完成</el-tag>
          </div>
        </el-timeline-item>
      </el-timeline>
      <el-empty v-else description="暂无学习路径, 去首页生成吧" :image-size="70" />
    </div>

    <!-- ===== 效果评估 ===== -->
    <div class="k-card sec">
      <div class="sec-head">
        <span class="sec-title">📈 学习效果评估</span>
        <el-button type="primary" size="small" :loading="evalRunning" @click="doEvaluate">🚀 生成评估报告</el-button>
      </div>
      <div v-if="curEval" class="eval-report">
        <div class="md-body" v-html="renderMd(curEval.report)" />
        <div v-if="(curEval.suggestions || []).length" class="eval-sugg">
          <b>💡 建议:</b>
          <ul><li v-for="(s, i) in curEval.suggestions" :key="i">{{ s }}</li></ul>
        </div>
      </div>
      <div v-if="evalList.length" class="eval-history">
        <div class="sum-title">🗂️ 历史报告</div>
        <div v-for="e in evalList" :key="e.evaluationId" class="eval-item"
          :class="{ active: curEval && curEval.evaluationId === e.evaluationId }" @click="curEval = e">
          {{ (e.createdAt || '').slice(0, 16) }} 的评估报告
        </div>
      </div>
      <el-empty v-if="!curEval && !evalList.length" description="还没有评估报告" :image-size="70" />
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { getProfile, refreshProfile } from '@/api/profile'
import { getCurrentPath, updatePathProgress } from '@/api/path'
import { runEvaluation, listEvaluations } from '@/api/evaluation'
import { renderMd } from '@/composables/useMarkdown'
import { normalizeProfileDimensions } from '@/constants/profileDimensions'

const userStore = useUserStore()
const profile = ref(null)
const profileLoading = ref(false)
const refreshing = ref(false)
const path = ref(null)
const curEval = ref(null)
const evalList = ref([])
const evalRunning = ref(false)
const radarRef = ref(null)
let radarChart = null

/** 渲染五维雷达图 */
async function renderRadar() {
  await nextTick()
  if (!radarRef.value || !profile.value?.dimensions?.length) return
  if (!radarChart) radarChart = echarts.init(radarRef.value)
  const dims = normalizeProfileDimensions(profile.value.dimensions)
  const isDark = userStore.stage === 4
  radarChart.setOption({
    radar: {
      indicator: dims.map(d => ({ name: d.name, max: 100 })),
      radius: '65%',
      axisName: { color: isDark ? '#8a94b3' : '#666' }
    },
    series: [{
      type: 'radar',
      data: [{
        value: dims.map(d => d.score),
        name: '能力画像',
        areaStyle: { opacity: 0.35 },
        lineStyle: { width: 2.5 }
      }],
      color: ['#5b8def']
    }]
  })
}

/** 加载画像 */
async function loadProfile() {
  profileLoading.value = true
  try {
    profile.value = await getProfile(userStore.userId, userStore.currentSubject)
    renderRadar()
  } catch (e) { /* 拦截器已提示 */ } finally {
    profileLoading.value = false
  }
}

/** 刷新画像(调画像智能体重算) */
async function doRefresh() {
  refreshing.value = true
  try {
    profile.value = await refreshProfile({ userId: userStore.userId, subject: userStore.currentSubject })
    renderRadar()
    ElMessage.success('画像已更新')
  } catch (e) { /* 拦截器已提示 */ } finally {
    refreshing.value = false
  }
}

/** 加载学习路径 */
async function loadPath() {
  try {
    path.value = await getCurrentPath(userStore.userId, userStore.currentSubject, userStore.stage)
  } catch (e) { /* 静默 */ }
}

/** 标记路径节点完成 */
async function markDone(node) {
  try {
    await updatePathProgress({ userId: userStore.userId, nodeId: node.nodeId, status: 'done' })
    node.status = 'done'
    ElMessage.success('已标记完成!')
  } catch (e) { /* 拦截器已提示 */ }
}

/** 运行效果评估 */
async function doEvaluate() {
  evalRunning.value = true
  try {
    const data = await runEvaluation({ userId: userStore.userId, subject: userStore.currentSubject })
    curEval.value = data
    loadEvalList()
    ElMessage.success('评估完成')
  } catch (e) { /* 拦截器已提示 */ } finally {
    evalRunning.value = false
  }
}

/** 评估历史 */
async function loadEvalList() {
  try {
    evalList.value = (await listEvaluations(userStore.userId, userStore.currentSubject)) || []
    if (!curEval.value && evalList.value.length) curEval.value = evalList.value[0]
  } catch (e) { /* 静默 */ }
}

const onResize = () => radarChart?.resize()

onMounted(() => {
  loadProfile()
  loadPath()
  loadEvalList()
  window.addEventListener('resize', onResize)
})

watch(() => userStore.currentSubject, () => {
  profile.value = null
  path.value = null
  curEval.value = null
  evalList.value = []
  loadProfile()
  loadPath()
  loadEvalList()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  radarChart?.dispose()
})
</script>

<style scoped lang="scss">
.profile-page {
  max-width: 960px; margin: 0 auto; padding: 70px 16px 30px;
  display: flex; flex-direction: column; gap: 18px;
}
:global(.layout-senior) .profile-page { padding-top: 0; }
.sec-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; gap: 10px; }
.sec-title { font-weight: 800; font-size: calc(var(--font-base) + 3px); }

.profile-body { display: grid; grid-template-columns: 320px 1fr; gap: 20px; min-height: 200px; }
.radar-box { height: 300px; }
.profile-info { display: flex; flex-direction: column; gap: 8px; }
.sum-title { font-weight: 800; margin-top: 4px; }
.sum-text { margin: 4px 0; line-height: 1.7; }
.tags { display: flex; flex-wrap: wrap; gap: 8px; }
.dim-comments { margin-top: 6px; display: flex; flex-direction: column; gap: 4px; font-size: calc(var(--font-base) - 1px); }

.path-timeline { padding-left: 4px; }
.path-node { display: flex; justify-content: space-between; align-items: center; gap: 10px; }
.node-title { font-weight: 700; }
.node-kp { font-size: 12px; }

.eval-report { margin-bottom: 14px; }
.eval-sugg { background: var(--bg-soft); border-radius: var(--radius-sm); padding: 10px 16px; margin-top: 10px; }
.eval-history { border-top: 1px dashed var(--border-color); padding-top: 10px; }
.eval-item {
  padding: 8px 12px; border-radius: var(--radius-sm); cursor: pointer; margin-top: 6px;
  background: var(--bg-soft);
  &:hover { outline: 2px solid var(--primary-light); }
  &.active { outline: 2px solid var(--primary); font-weight: 700; }
}

@media (max-width: 760px) {
  .profile-body { grid-template-columns: 1fr; }
}
</style>
