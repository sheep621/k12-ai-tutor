<!--
  高中首页 (stage4)
  - 四个快捷入口: 进度分析、错题分析、差距分析、专题学习
  - 主体数据区: 热力图 + 雷达图 + 作答趋势 + 推荐 + 错题速查
  - 保留 stage3 兼容
-->
<template>
  <div class="home-senior">
    <!-- stage4: 四个快捷入口（KPI卡片风格，同 ai-tutor） -->
    <section v-if="userStore.stage === 4" class="action-grid">
      <FrostGlassCard
        v-for="item in actionCards"
        :key="item.title"
        class="action-card"
        clickable
        :style="{ '--ac-color': item.color }"
        @click="router.push(item.to)"
      >
        <div class="ac-icon-wrap">
          <el-icon class="ac-icon"><component :is="item.icon" /></el-icon>
          <span class="ac-icon-ring"></span>
        </div>
        <div class="ac-info">
          <div class="ac-label">{{ item.title }}</div>
          <div class="ac-desc">{{ item.desc }}</div>
        </div>
      </FrostGlassCard>
    </section>

    <!-- stage4: 首页主体布局 -->
    <section v-if="userStore.stage === 4" class="home-analytics">
      <SeniorChartCard class="area-heat" title="学习活跃热力图">
        <div ref="heatmapRef" class="chart-box"></div>
      </SeniorChartCard>

      <StudentRadarPanel class="area-radar" />

      <SeniorChartCard class="area-trend" title="作答趋势">
        <div ref="quizTrendRef" class="chart-box"></div>
      </SeniorChartCard>

      <FrostGlassCard class="area-recommend">
        <div class="card-head-row">
          <h3 class="card-title">为你推荐</h3>
          <el-button text type="primary" @click="router.push('/resources')">
            更多 <el-icon><ArrowRight /></el-icon>
          </el-button>
        </div>
        <div v-loading="recLoading" class="rec-list">
          <div v-for="r in recommendList" :key="r.resourceId" class="rec-item"
            @click="router.push(`/resource/${r.resourceId}`)">
            <div class="rec-icon-wrap" :style="{ '--rec-color': typeColor(r.type) }">
              <span>{{ r.coverEmoji || typeEmojiIcon(r.type) }}</span>
            </div>
            <div class="rec-info">
              <div class="rec-title">{{ r.title }}</div>
              <div class="rec-meta">
                <span class="rec-tag">{{ typeLabel(r.type) }}</span>
                <span class="rec-topic">{{ r.topic }}</span>
              </div>
            </div>
          </div>
          <div v-if="!recLoading && !recommendList.length" class="empty-tip">暂无推荐</div>
        </div>
      </FrostGlassCard>

      <FrostGlassCard class="area-wrong">
        <div class="card-head-row">
          <h3 class="card-title">错题速查</h3>
          <el-button text type="primary" @click="router.push('/wrong-review-senior')">
            更多 <el-icon><ArrowRight /></el-icon>
          </el-button>
        </div>
        <div v-loading="wrongLoading" class="wrong-list">
          <div v-for="w in wrongList" :key="w.questionId" class="wrong-item"
            @click="router.push({ path: '/evaluation', query: { mode: 'wrong', qid: w.questionId } })">
            <div class="wrong-content">
              <div class="wrong-q">{{ w.question }}</div>
              <div class="wrong-meta">{{ w.topic }}</div>
            </div>
            <el-button size="small" text type="primary">查看</el-button>
          </div>
          <div v-if="!wrongLoading && !wrongList.length" class="empty-tip">错题本是空的，继续保持！</div>
        </div>
      </FrostGlassCard>
    </section>

    <!-- stage3: 保留原初中首页内容 -->
    <template v-if="userStore.stage !== 4">
      <div class="banner k-card">
        <div>
          <div class="banner-title">你好, {{ userStore.nickname }} 👋</div>
          <div class="banner-sub k-sub">
            初中{{ userStore.currentSubject }} · {{ juniorState?.chapterTitle || '等待当前章节路径' }}
            <span v-if="juniorState"> · {{ juniorProgressText }}</span>
          </div>
        </div>
        <el-button type="primary" size="large" @click="router.push('/chat')">
          💬 开始{{ userStore.currentSubject }} AI 辅导
        </el-button>
      </div>

      <div class="junior-state-strip" aria-label="当前学科学习状态">
        <div class="junior-state-item k-card">
          <span>当前章节</span>
          <strong>{{ juniorState?.chapterTitle || '尚未生成' }}</strong>
        </div>
        <div class="junior-state-item k-card">
          <span>学习路径</span>
          <strong>{{ pathStatusText }}</strong>
        </div>
        <div class="junior-state-item k-card">
          <span>本章资源</span>
          <strong>{{ resourceCountText }}</strong>
        </div>
        <div class="junior-state-item k-card">
          <span>学习评估</span>
          <strong>{{ evaluationStatusText }}</strong>
        </div>
      </div>

      <div class="section-title">🚀 学习功能</div>
      <div class="feature-grid">
        <div v-for="f in features" :key="f.path" class="feature-card k-card" @click="router.push(f.path)">
          <span class="subject-badge" :style="{ background: subjectMeta.color }"
            :title="userStore.currentSubject">{{ subjectMeta.emoji }}</span>
          <div class="feature-icon">{{ f.icon }}</div>
          <div class="feature-name">{{ f.name }}</div>
          <div class="feature-desc k-sub">{{ f.desc }}</div>
        </div>
      </div>

      <div class="section-title">📚 {{ userStore.currentSubject }}课程章节</div>
      <div v-loading="chapterLoading" class="chapter-list">
        <el-collapse v-if="chapters.length">
          <el-collapse-item v-for="c in chapters" :key="c.chapterId" :name="c.chapterId">
            <template #title>
              <span class="chapter-title">{{ c.title }}</span>
            </template>
            <div class="point-list">
              <div v-for="p in c.points || []" :key="p.pointId" class="point-item">
                <div class="point-name">🔹 {{ p.name }}</div>
                <div class="point-desc k-sub">{{ p.desc }}</div>
                <div class="point-ops">
                  <el-button size="small" type="primary" link @click="askPoint(p)">💬 问AI</el-button>
                  <el-button size="small" type="success" link
                    @click="router.push({ path: '/quiz', query: { topic: p.name, auto: 1 } })">✏️ 练一练</el-button>
                </div>
              </div>
            </div>
          </el-collapse-item>
        </el-collapse>
        <el-empty v-else-if="!chapterLoading" description="暂无章节数据" />
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, watch, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { getSubjectMeta } from '@/config/subjects'
import { getChapters } from '@/api/knowledge'
import { getStudySummary } from '@/api/study'
import { getWrongbook } from '@/api/quiz'
import { listResources } from '@/api/resource'
import { getJuniorState } from '@/api/junior'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'
import SeniorChartCard from '@/components/senior/SeniorChartCard.vue'
import StudentRadarPanel from '@/components/senior/StudentRadarPanel.vue'

// 资源类型辅助
function typeColor(type) {
  return { doc: '#1689ff', ppt: '#7c3aed', mindmap: '#13a47a', video: '#ff4d8d', storybook: '#00ffa3', animation: '#f4b35d' }[type] || '#1689ff'
}
function typeEmojiIcon(type) {
  return { doc: '📄', ppt: '📊', mindmap: '🧠', video: '🎞️', storybook: '📖', animation: '🎬' }[type] || '📄'
}
function typeLabel(type) {
  return { doc: '文档', ppt: 'PPT', mindmap: '思维导图', video: '视频', storybook: '绘本', animation: '动画' }[type] || type
}

const router = useRouter()
const userStore = useUserStore()

// 四个快捷入口
const actionCards = [
  {
    title: '进度分析',
    desc: '学习进度、完成率与近期投入',
    icon: 'DataLine',
    color: '#1689ff',
    to: { path: '/evaluation', query: { mode: 'progress' } }
  },
  {
    title: '错题分析',
    desc: '错题分布、易错知识点与原因',
    icon: 'Warning',
    color: '#1689ff',
    to: { path: '/evaluation', query: { mode: 'wrong' } }
  },
  {
    title: '差距分析',
    desc: '目标要求对比与薄弱方向',
    icon: 'Aim',
    color: '#1689ff',
    to: { path: '/evaluation', query: { mode: 'gap' } }
  },
  {
    title: '专题学习',
    desc: '学科专题系统学习资源',
    icon: 'Collection',
    color: '#1689ff',
    to: { path: '/resources', query: { mode: 'topic' } }
  }
]

// 首页推荐和错题
const recommendList = ref([])
const recLoading = ref(false)
const wrongList = ref([])
const wrongLoading = ref(false)

// ECharts
const heatmapRef = ref(null)
const quizTrendRef = ref(null)
let heatmapChart = null
let trendChart = null
let workflowRefreshTimer = null

const subjectMeta = computed(() => getSubjectMeta(userStore.currentSubject))
const juniorState = ref(null)
const juniorProgressText = computed(() => {
  const resources = juniorState.value?.resources || []
  if (!resources.length) return juniorState.value?.workflowMessage || '资源准备中'
  const done = resources.filter(item => item.completed).length
  return `资源 ${done}/${resources.length} 已完成`
})
const pathStatusText = computed(() => {
  const stage = juniorState.value?.workflowStage
  if (stage === 'READY') return '已生成'
  if (stage === 'EVALUATING') return '评估中'
  if (stage === 'COMPLETED') return '已完成'
  return stage === 'FAILED' ? '生成失败' : '准备中'
})
const resourceCountText = computed(() => {
  const resources = juniorState.value?.resources || []
  const done = resources.filter(item => item.completed).length
  return resources.length ? `${done}/${resources.length} 已完成` : '准备中'
})
const evaluationStatusText = computed(() => juniorState.value?.evaluation ? '已有报告' : juniorState.value?.workflowStage === 'EVALUATING' ? '生成中' : '待完成')

// stage3 保留内容
const chapters = ref([])
const chapterLoading = ref(false)
const features = [
  { path: '/chat', icon: '💬', name: 'AI 辅导', desc: '大模型分步引导答疑' },
  { path: '/resources', icon: '📦', name: '资源中心', desc: '文档 PPT 视频脚本' },
  { path: '/quiz', icon: '✏️', name: '游戏化测验', desc: '闯关答题赢积分' },
  { path: '/codelab', icon: '💻', name: '编程实验室', desc: '在线运行 Python' },
  { path: '/animation', icon: '🎬', name: '动画讲解', desc: '算法可视化演示' },
  { path: '/profile', icon: '📊', name: '学习画像', desc: '五维雷达与路径' }
]

function askPoint(p) {
  router.push({ path: '/chat', query: { ask: `请给我讲讲「${p.name}」这个知识点` } })
}

async function loadChapters() {
  chapterLoading.value = true
  try {
    chapters.value = (await getChapters(userStore.stage, userStore.currentSubject, userStore.textbook, userStore.grade)) || []
  } catch (e) { /* 拦截器已提示 */ } finally {
    chapterLoading.value = false
  }
}

async function loadJuniorState() {
  if (![3, 4].includes(userStore.stage)) return
  juniorState.value = await getJuniorState({
    userId: userStore.userId,
    subject: userStore.currentSubject,
    stage: userStore.stage
  }).catch(() => null)
  if (userStore.stage === 4 && !['READY', 'COMPLETED', 'FAILED'].includes(juniorState.value?.workflowStage)) {
    if (workflowRefreshTimer) window.clearTimeout(workflowRefreshTimer)
    workflowRefreshTimer = window.setTimeout(refreshSeniorHome, 3000)
  }
}

// 加载推荐资源
async function loadRecommend() {
  recLoading.value = true
  try {
    const data = await listResources({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject })
    recommendList.value = (data || []).filter(r => !['quiz', 'code'].includes(r.type)).slice(0, 5)
  } catch (e) { recommendList.value = [] } finally {
    recLoading.value = false
  }
}

// 加载错题速查
async function loadWrongbook() {
  wrongLoading.value = true
  try {
    const data = await getWrongbook(userStore.userId, userStore.currentSubject)
    wrongList.value = (data || []).slice(0, 5)
  } catch (e) { wrongList.value = [] } finally {
    wrongLoading.value = false
  }
}

// 渲染学习活跃热力图（日历热力图，同 ai-tutor）
async function renderHeatmap() {
  await nextTick()
  if (!heatmapRef.value) return
  if (!heatmapChart) heatmapChart = echarts.init(heatmapRef.value)

  // 固定展示最近 30 天，并为没有学习记录的日期补齐空白格。
  const rangeDays = 30
  const end = new Date()
  end.setHours(0, 0, 0, 0)
  const start = new Date(end)
  start.setDate(start.getDate() - rangeDays + 1)

  const dateKey = date => {
    const year = date.getFullYear()
    const month = String(date.getMonth() + 1).padStart(2, '0')
    const day = String(date.getDate()).padStart(2, '0')
    return `${year}-${month}-${day}`
  }
  const dailyValues = new Map()
  const dailySeconds = new Map()
  try {
    const s = await getStudySummary(userStore.userId, userStore.currentSubject)
    const daily = s.daily || []
    daily.forEach(d => {
      const seconds = Math.max(0, Number(d.seconds || 0))
      const hours = seconds / 3600
      const val = hours > 0 ? Math.min(10, Math.max(1, Math.ceil(hours / 2) * 2)) : 0
      const dateStr = d.date || ''
      if (dateStr) {
        const key = String(dateStr).slice(0, 10)
        dailyValues.set(key, val)
        dailySeconds.set(key, seconds)
      }
    })
  } catch (e) {
    dailyValues.clear()
    dailySeconds.clear()
  }

  // 补齐范围内每一天，没有学习记录的日期显示为 0。
  const allData = []
  const heatColors = {
    low: '#b9dcff',
    medium: '#4fa0ed',
    high: '#1689ff',
    veryHigh: '#12b981',
    highest: '#9af9c0'
  }
  const colorForValue = value => {
    if (value <= 0) return 'transparent'
    if (value <= 2) return heatColors.low
    if (value <= 4) return heatColors.medium
    if (value <= 6) return heatColors.high
    if (value <= 8) return heatColors.veryHigh
    return heatColors.highest
  }
  for (let date = new Date(start); date <= end; date.setDate(date.getDate() + 1)) {
    const dateStr = dateKey(date)
    const value = dailyValues.get(dateStr) || 0
    allData.push({
      value: [dateStr, value],
      seconds: dailySeconds.get(dateStr) || 0,
      // 直接设置单元格颜色，避免 ECharts visualMap 仅更新图例而不填充日历格。
      itemStyle: {
        color: colorForValue(value),
        borderWidth: 0
      }
    })
  }

  const option = {
    backgroundColor: 'transparent',
    tooltip: {
      appendToBody: true,
      confine: false,
      backgroundColor: 'rgba(15, 28, 63, 0.92)',
      borderColor: '#1689ff',
      textStyle: { color: '#e6f1ff' },
      formatter: p => {
        const value = p.data.value || []
        const seconds = Number(p.data.seconds || 0)
        const hours = seconds / 3600
        const duration = seconds > 0
          ? `${hours.toFixed(2)} 小时（${seconds} 秒）`
          : '无学习记录'
        return `${value[0]}<br/>数据库学习时长: <b style="color:#1689ff">${duration}</b>`
      }
    },
    visualMap: {
      min: 0,
      max: 10,
      type: 'piecewise',
      orient: 'horizontal',
      left: 'center',
      bottom: 0,
      itemWidth: 12,
      itemHeight: 12,
      textStyle: { color: '#8a94b3', fontSize: 9 },
      itemGap: 4,
      pieces: [
        { min: 1, max: 2, label: '0-2h', color: heatColors.low },
        { min: 3, max: 4, label: '3-4h', color: heatColors.medium },
        { min: 5, max: 6, label: '5-6h', color: heatColors.high },
        { min: 7, max: 8, label: '7-8h', color: heatColors.veryHigh },
        { min: 9, max: 10, label: '9-10h', color: heatColors.highest }
      ]
    },
    calendar: {
      top: 28,
      left: 30,
      right: 10,
      bottom: 50,
      cellSize: ['auto', 10],
      range: [dateKey(start), dateKey(end)],
      monthLabel: { color: '#8a94b3', fontSize: 9 },
      dayLabel: { color: '#637895', fontSize: 8, firstDay: 1 },
      yearLabel: { color: '#1689ff', fontSize: 12, fontWeight: 'bold', position: 'top' },
      itemStyle: {
        color: 'transparent',
        borderColor: 'rgba(22, 137, 255, 0.22)',
        borderWidth: 1.5
      },
      splitLine: { lineStyle: { color: 'rgba(22, 137, 255, 0.12)' } }
    },
    series: {
      type: 'heatmap',
      coordinateSystem: 'calendar',
      data: allData
    }
  }

  heatmapChart.setOption(option)
  heatmapChart._allData = allData
  heatmapChart._rangeStart = start
  heatmapChart._end = end
}

// 渲染作答趋势（双轴：作答数柱状 + 正确率折线，同 ai-tutor）
async function renderQuizTrend() {
  await nextTick()
  if (!quizTrendRef.value) return
  if (!trendChart) trendChart = echarts.init(quizTrendRef.value)

  // 先建立近7天零值坐标，再用后端真实作答趋势覆盖。
  const days = []
  const totalArr = []
  const accArr = []
  const now = new Date()
  for (let i = 6; i >= 0; i--) {
    const d = new Date(now)
    d.setDate(d.getDate() - i)
    days.push(`${d.getMonth() + 1}/${d.getDate()}`)
    totalArr.push(0)
    accArr.push(0)
  }

  // 尝试从学习统计中获取作答数据
  try {
    const s = await getStudySummary(userStore.userId, userStore.currentSubject)
    if (s?.quizStats?.trend?.length) {
      const trend = s.quizStats.trend.slice(-7)
      for (let i = 0; i < Math.min(7, trend.length); i++) {
        if (trend[i].total != null) totalArr[i] = trend[i].total
        if (trend[i].accuracy != null) accArr[i] = Math.round(trend[i].accuracy * 100)
      }
    }
  } catch (e) {
    // 数据库无作答记录时保持零值，明确展示为空数据状态。
  }

  trendChart.setOption({
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'axis',
      appendToBody: true,
      confine: false,
      backgroundColor: 'rgba(15, 28, 63, 0.92)',
      borderColor: '#1689ff',
      textStyle: { color: '#e6f1ff' },
      axisPointer: { type: 'cross', label: { color: '#04081a', backgroundColor: '#1689ff' } }
    },
    legend: {
      top: 0, left: 'center',
      textStyle: { color: '#8a94b3', fontSize: 10 },
      itemWidth: 12, itemHeight: 6,
      itemGap: 14
    },
    grid: { left: 40, right: 50, top: 32, bottom: 22 },
    xAxis: {
      type: 'category',
      data: days,
      axisLine: { lineStyle: { color: 'rgba(22, 137, 255, 0.15)' } },
      axisLabel: { color: '#8a94b3', fontSize: 9 }
    },
    yAxis: [
      {
        type: 'value',
        name: '题目数',
        position: 'left',
        nameTextStyle: { color: '#637895', fontSize: 9, padding: [0, 0, 4, -6] },
        axisLine: { lineStyle: { color: 'rgba(22, 137, 255, 0.12)' } },
        axisLabel: { color: '#637895', fontSize: 9 },
        splitLine: { lineStyle: { color: 'rgba(22, 137, 255, 0.05)' } }
      },
      {
        type: 'value',
        name: '正确率%',
        position: 'right',
        max: 100,
        nameTextStyle: { color: '#637895', fontSize: 9, padding: [0, -6, 4, 0] },
        axisLine: { lineStyle: { color: 'rgba(22, 137, 255, 0.12)' } },
        axisLabel: { color: '#637895', fontSize: 9, formatter: '{value}%' },
        splitLine: { show: false }
      }
    ],
    series: [
      {
        name: '作答数',
        type: 'bar',
        barWidth: 12,
        yAxisIndex: 0,
        itemStyle: {
          borderRadius: [4, 4, 0, 0],
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(79, 70, 229, 0.85)' },
            { offset: 1, color: 'rgba(79, 70, 229, 0.15)' }
          ])
        },
        data: totalArr
      },
      {
        name: '正确率',
        type: 'line',
        yAxisIndex: 1,
        smooth: true,
        symbolSize: 6,
        lineStyle: { color: '#1689ff', width: 2.5, shadowBlur: 8, shadowColor: '#1689ff' },
        itemStyle: { color: '#1689ff', borderColor: '#fff', borderWidth: 2 },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(22, 137, 255, 0.30)' },
            { offset: 1, color: 'rgba(22, 137, 255, 0)' }
          ])
        },
        data: accArr
      }
    ]
  })
}

const onResize = () => { heatmapChart?.resize(); trendChart?.resize() }

async function refreshSeniorHome() {
  if (userStore.stage !== 4) return
  if (workflowRefreshTimer) {
    window.clearTimeout(workflowRefreshTimer)
    workflowRefreshTimer = null
  }
  await loadJuniorState()
  loadRecommend()
  loadWrongbook()
  renderHeatmap()
  renderQuizTrend()
}

function handleWorkflowReady(event) {
  const detail = event?.detail || {}
  if (detail.status !== 'ready') return
  if (Number(detail.stage || userStore.stage) !== Number(userStore.stage)) return
  if (detail.subject && detail.subject !== userStore.currentSubject) return
  refreshSeniorHome()
}

function handleGuideVisibility(event) {
  if (!event?.detail?.visible) refreshSeniorHome()
}

watch(() => userStore.currentSubject, () => {
  if (userStore.stage === 4) {
    refreshSeniorHome()
  } else {
    loadJuniorState()
    loadChapters()
  }
})

onMounted(() => {
  if (userStore.stage === 4) {
    refreshSeniorHome()
    window.addEventListener('resize', onResize)
    window.addEventListener('junior-workflow-state', handleWorkflowReady)
    window.addEventListener('senior-guide-visibility', handleGuideVisibility)
  } else {
    loadJuniorState()
    loadChapters()
  }
})

onBeforeUnmount(() => {
  if (workflowRefreshTimer) window.clearTimeout(workflowRefreshTimer)
  window.removeEventListener('resize', onResize)
  window.removeEventListener('junior-workflow-state', handleWorkflowReady)
  window.removeEventListener('senior-guide-visibility', handleGuideVisibility)
  heatmapChart?.dispose()
  trendChart?.dispose()
})
</script>

<style scoped lang="scss">
.home-senior :deep(.frost-card::before) {
  background: rgba(232, 244, 255, 0.3);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}
.home-senior {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.junior-state-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.junior-state-item {
  min-width: 0;
  padding: 16px 18px;
}

.junior-state-item span,
.junior-state-item strong {
  display: block;
}

.junior-state-item span {
  color: var(--text-sub);
  font-size: 12px;
}

.junior-state-item strong {
  margin-top: 8px;
  overflow: hidden;
  color: var(--primary);
  font-size: 16px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 820px) {
  .junior-state-strip { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

// KPI 风格快捷入口
.action-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
  margin-bottom: 0;
}

.action-card {
  position: relative;
  padding: 16px 20px;
  background: transparent;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: none;
  border-radius: 14px;
  display: flex;
  align-items: flex-start;
  gap: 14px;
  cursor: pointer;
  overflow: hidden;
  transition: all 0.3s ease;

  &:hover {
    transform: translateY(-3px);
    box-shadow: 0 0 24px rgba(0, 174, 255, 0.18);
  }
}

.ac-icon-wrap {
  position: relative;
  width: 44px; height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: transparent;
  border-radius: 10px;
  border: 1px solid var(--ac-color, #1689ff);
  box-shadow: 0 0 12px rgba(22, 137, 255, 0.12);
}

.ac-icon {
  font-size: 22px;
  color: var(--ac-color, #1689ff);
}

.ac-icon-ring {
  position: absolute;
  inset: -3px;
  border: 1px solid var(--ac-color, #1689ff);
  border-top-color: transparent;
  border-radius: 10px;
  opacity: 0.45;
  animation: rotate-ring 4s linear infinite;
}

.ac-info {
  flex: 1;
  min-width: 0;
}

.ac-label {
  font-size: 15px;
  font-weight: 800;
  color: var(--senior-text-main);
  margin-bottom: 4px;
}

.ac-desc {
  font-size: 12px;
  color: var(--senior-text-sub);
  font-weight: 400;
  line-height: 1.5;
}

@keyframes rotate-ring {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

// 首页主体
.home-analytics {
  display: grid;
  grid-template-columns: 1fr 1.25fr 1fr;
  grid-template-areas:
    "heat radar trend"
    "recommend radar wrong";
  gap: 16px;
}

.area-heat { grid-area: heat; height: 260px; }
.area-radar { grid-area: radar; height: 535px; }
.area-trend { grid-area: trend; height: 260px; }
.area-recommend { grid-area: recommend; align-self: start; height: 260px; }
.area-wrong { grid-area: wrong; align-self: start; height: 260px; }

.chart-box {
  width: 100%;
  height: 100%;
}

.area-radar {
  min-height: 470px;
}

.card-head-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 14px;
}

.card-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--senior-text-main);
  margin: 0;
}

// 推荐列表
.rec-list, .wrong-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  flex: 1;
}

.rec-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  background: rgba(255,255,255,0.30);
  border: 1px solid transparent;
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.25s ease;

  &:hover {
    border-color: var(--senior-border-glow);
    background: rgba(255,255,255,0.30);
    transform: translateX(4px);
  }
}

.rec-icon-wrap {
  width: 36px; height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  flex-shrink: 0;
  background: rgba(255,255,255,0.06);
  border: 1px solid var(--rec-color, #1689ff);
  color: var(--rec-color, #1689ff);
  box-shadow: 0 0 8px var(--rec-color, #1689ff);
  font-size: 16px;
}

.rec-info {
  flex: 1;
  min-width: 0;
}

.rec-title {
  font-size: 13px;
  color: var(--senior-text-main);
  font-weight: 500;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
  margin-bottom: 2px;
}

.rec-meta {
  font-size: 11px;
  color: var(--senior-text-sub);
}

.rec-tag {
  color: var(--senior-primary);
  background: rgba(22, 137, 255, 0.1);
  padding: 1px 6px;
  border-radius: 4px;
  margin-right: 4px;
}

.rec-topic {
  font-size: 11px;
}

// 错题列表
.wrong-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  background: rgba(255,255,255,0.30);
  border-left: 3px solid var(--senior-danger);
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s ease;

  &:hover {
    background: rgba(255,255,255,0.30);
    transform: translateX(4px);
  }
}

.wrong-idx {
  font-family: Consolas, monospace;
  font-size: 13px;
  color: var(--senior-danger);
  font-weight: 700;
  flex-shrink: 0;
  text-shadow: 0 0 6px var(--senior-danger);
}

.wrong-content {
  flex: 1;
  min-width: 0;
}

.wrong-q {
  font-size: 13px;
  color: var(--senior-text-main);
  margin-bottom: 4px;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}

.wrong-meta {
  font-size: 10px;
  color: var(--senior-text-sub);
}

.empty-tip {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--senior-text-sub);
  font-size: 12px;
  padding: 20px 0;
}

// stage3 样式保留
.banner {
  display: flex; align-items: center; justify-content: space-between;
  background: linear-gradient(120deg, var(--primary), var(--accent));
  color: #fff;
}
.banner-title { font-size: var(--font-title); font-weight: 800; }
.banner-sub { color: rgba(255, 255, 255, 0.85) !important; margin-top: 4px; }

.section-title { font-size: calc(var(--font-base) + 3px); font-weight: 800; margin-top: 6px; }
.feature-grid { display: grid; grid-template-columns: repeat(6, 1fr); gap: 14px; }
.feature-card {
  text-align: center; cursor: pointer; transition: transform 0.15s; padding: 16px 8px;
  position: relative;
  &:hover { transform: translateY(-4px); }
}
.subject-badge {
  position: absolute; top: 8px; right: 8px;
  width: 24px; height: 24px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  font-size: 13px; box-shadow: var(--shadow);
}
.feature-icon { font-size: 32px; }
.feature-name { font-weight: 700; margin-top: 6px; }
.feature-desc { font-size: 12px; margin-top: 4px; }

.chapter-list { background: var(--bg-card); border-radius: var(--radius); padding: 8px 18px; box-shadow: var(--shadow); }
.chapter-title { font-weight: 700; font-size: var(--font-base); }
.point-list { display: flex; flex-direction: column; gap: 10px; }
.point-item {
  background: var(--bg-soft); border-radius: var(--radius-sm); padding: 10px 14px;
  display: grid; grid-template-columns: 180px 1fr auto; gap: 10px; align-items: center;
}
.point-name { font-weight: 700; }
.point-ops { white-space: nowrap; }

@media (max-width: 1100px) {
  .action-grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .home-analytics {
    grid-template-columns: 1fr;
    grid-template-areas:
      "radar"
      "heat"
      "trend"
      "recommend"
      "wrong";
  }
}

@media (max-width: 900px) {
  .feature-grid { grid-template-columns: repeat(3, 1fr); }
  .point-item { grid-template-columns: 1fr; }
}

@media (max-width: 640px) {
  .action-grid {
    grid-template-columns: 1fr;
  }
}
</style>
