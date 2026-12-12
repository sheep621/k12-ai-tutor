<!--
  学生画像雷达图组件
  - 加载学生画像 getProfile
  - 渲染 ECharts 雷达图，hover 浮动展示维度详情
  - 展示综合评价
  - 提供 refresh() / reload() 方法供外部调用
-->
<template>
  <FrostGlassCard class="radar-panel profile-panel">
    <div v-loading="loading" class="radar-body">
      <template v-if="profile">
        <div class="radar-stage">
          <div ref="radarRef" class="radar-box" />
        </div>

        <div class="profile-summary">
          <div class="sum-title">AI 解读建议</div>
          <p class="sum-text">{{ profile.summary || '暂无评价, 多学习一会儿再来看看~' }}</p>
        </div>
      </template>
      <el-empty v-else-if="!loading" description="暂无画像数据" />
    </div>
  </FrostGlassCard>
</template>

<script setup>
import { ref, onMounted, onBeforeUnmount, nextTick, watch } from 'vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { getProfile, refreshProfile } from '@/api/profile'
import FrostGlassCard from './FrostGlassCard.vue'
import { normalizeProfileDimensions } from '@/constants/profileDimensions'

const userStore = useUserStore()
const profile = ref(null)
const loading = ref(false)
const refreshing = ref(false)
const radarRef = ref(null)
let radarChart = null

async function renderRadar() {
  await nextTick()
  if (!radarRef.value || !profile.value?.dimensions?.length) return
  if (!radarChart) radarChart = echarts.init(radarRef.value)
  const dims = normalizeProfileDimensions(profile.value.dimensions)
  const isJunior = document.body.classList.contains('theme-stage3')
  const primary = isJunior ? '#00b96b' : '#1689ff'
  const primaryRgb = isJunior ? '0,185,107' : '22,137,255'
  const accentRgb = isJunior ? '82,168,61' : '79,70,229'
  radarChart.setOption({
    tooltip: {
      trigger: 'item',
      appendToBody: true,
      backgroundColor: 'rgba(240, 248, 255, 0.94)',
      borderColor: `rgba(${primaryRgb}, 0.28)`,
      textStyle: { color: '#17324d', fontSize: 12 },
      extraCssText: `max-width:260px; backdrop-filter: blur(16px); -webkit-backdrop-filter: blur(16px); box-shadow: 0 8px 32px rgba(${primaryRgb},0.12);`,
      formatter: (params) => {
        const hoverIdx = params.dataIndex
        const rows = dims.map((d, i) => {
          const marker = i === hoverIdx
            ? `<b style="color:${primary}">▶</b> `
            : '<span style="color:#637895">·</span> '
          return `${marker}<b>${d.name}</b> — <b style="color:${primary}">${d.score}分</b>`
        })
        return `<b style="font-size:14px">能力画像</b><br/><br/>${rows.join('<br/>')}`
      }
    },
    radar: {
      indicator: dims.map(d => ({ name: d.name, max: 100 })),
      radius: '72%',
      splitLine: {
        lineStyle: {
          color: [0.08, 0.16, 0.24, 0.32].map(alpha => `rgba(${primaryRgb},${alpha})`)
        }
      },
      splitArea: {
        areaStyle: {
          color: [`rgba(${primaryRgb},0.02)`, `rgba(${accentRgb},0.04)`]
        }
      },
      axisLine: { lineStyle: { color: `rgba(${primaryRgb},0.20)` } },
      axisName: { color: '#637895', fontSize: 12 }
    },
    series: [{
      type: 'radar',
      data: [{
        value: dims.map(d => d.score),
        name: '能力画像',
        areaStyle: { opacity: 0.38, color: `rgba(${primaryRgb},0.26)` },
        lineStyle: { width: 2.5, color: primary },
        itemStyle: { color: primary, borderColor: '#fff', borderWidth: 2 }
      }],
      color: [isJunior ? '#52a83d' : '#5b8def']
    }]
  })
}

async function loadProfile() {
  loading.value = true
  try {
    profile.value = await getProfile(userStore.userId, userStore.currentSubject)
    renderRadar()
  } catch (e) { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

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

const onResize = () => radarChart?.resize()

onMounted(() => {
  loadProfile()
  window.addEventListener('resize', onResize)
})

watch(() => userStore.currentSubject, loadProfile)

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  radarChart?.dispose()
})

defineExpose({
  reload: loadProfile,
  refresh: doRefresh
})
</script>

<style scoped lang="scss">
.radar-panel {
  height: 100%;
  min-height: 400px;
  overflow: visible;
}

.radar-body {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.radar-stage,
.profile-summary {
  border-radius: 12px;
  background: rgba(255,255,255,0.30);
  border: 0;
}

.radar-stage {
  position: relative;
  flex: 1 1 auto;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.radar-box {
  width: 100%;
  height: 100%;
  min-height: 280px;
}

.profile-summary {
  flex: 0 0 auto;
  padding: 14px 16px;
}

.sum-title {
  font-weight: 800;
  color: var(--senior-text-main);
  margin-bottom: 4px;
}

.sum-text {
  margin: 0;
  line-height: 1.7;
  color: var(--senior-text-sub);
  font-size: 13px;
}

@media (max-width: 760px) {
  .radar-panel {
    min-height: 420px;
  }
}
</style>
