<!--
  动画讲解页
  - 输入主题 → POST /api/animation/generate
  - builtinKey=bubble_sort: 内置冒泡排序交互动画(柱状条, 播放/暂停/单步/重置,
    比较高亮 + 交换 transition, 同步 narration)
  - builtinKey=neural_network: 内置三层神经网络 SVG(节点+连线, 信号流动动画)
  - builtinKey=none: 逐步卡片播放 steps(自动/手动 + 朗读)
-->
<template>
  <div class="anim-page">
    <!-- 生成表单 -->
    <div v-if="!anim" class="gen-card k-card">
      <div class="gen-emoji k-bounce">🎬</div>
      <h2 class="gen-title">{{ userStore.isKids ? '想看什么动画呀?' : '生成概念讲解动画' }}</h2>
      <!-- 主题输入: placeholder 用当前学科的示例主题 -->
      <el-input v-model="topic" size="large" class="gen-input"
        :placeholder="inputPlaceholder" @keyup.enter="generate" />
      <button class="k-big-btn" :disabled="loading" @click="generate">
        {{ loading ? '🎥 正在制作动画...' : '🎥 开始生成' }}
      </button>
    </div>

    <template v-else>
      <h2 class="anim-title">{{ anim.title }}</h2>
      <p class="anim-concept k-sub" v-if="anim.concept">💡 {{ anim.concept }}</p>

      <!-- ===== 内置动画: 冒泡排序 ===== -->
      <div v-if="anim.builtinKey === 'bubble_sort'" class="k-card stage-area">
        <div class="bars-box">
          <div v-for="(v, i) in bars" :key="i" class="bar-wrap">
            <div class="bar" :class="{ hot: hotIdx.includes(i), sorted: sortedFrom <= i }"
              :style="{ height: v * 2.2 + 'px' }">{{ v }}</div>
          </div>
        </div>
        <div class="narration">🗣️ {{ narration }}</div>
        <div class="ctrl-bar">
          <button class="ctrl-btn" @click="togglePlay">{{ playing ? '⏸ 暂停' : '▶️ 播放' }}</button>
          <button class="ctrl-btn" :disabled="playing" @click="stepOnce">⏭ 单步</button>
          <button class="ctrl-btn" @click="resetSort">🔄 重置</button>
        </div>
      </div>

      <!-- ===== 内置动画: 三层神经网络 ===== -->
      <div v-else-if="anim.builtinKey === 'neural_network'" class="k-card stage-area">
        <svg viewBox="0 0 560 300" class="nn-svg">
          <!-- 连线: 输入层→隐藏层, 隐藏层→输出层 -->
          <g>
            <line v-for="(l, i) in nnLinks" :key="'l' + i"
              :x1="l.x1" :y1="l.y1" :x2="l.x2" :y2="l.y2"
              class="nn-line" :class="{ flow: playing && l.layer === activeLayer }" />
          </g>
          <!-- 节点 -->
          <g>
            <circle v-for="(n, i) in nnNodes" :key="'n' + i" :cx="n.x" :cy="n.y" r="20"
              class="nn-node" :class="['layer' + n.layer, { lit: playing && n.layer <= activeLayer + 1 }]" />
          </g>
          <text x="70" y="290" class="nn-label">输入层</text>
          <text x="255" y="290" class="nn-label">隐藏层</text>
          <text x="450" y="290" class="nn-label">输出层</text>
        </svg>
        <div class="narration">🗣️ {{ narration }}</div>
        <div class="ctrl-bar">
          <button class="ctrl-btn" @click="togglePlay">{{ playing ? '⏸ 暂停' : '▶️ 播放' }}</button>
          <button class="ctrl-btn" @click="resetNN">🔄 重置</button>
        </div>
      </div>

      <!-- ===== 通用: 逐步卡片播放 ===== -->
      <div v-else class="k-card stage-area">
        <div class="step-card">
          <div class="step-no">第 {{ stepIdx + 1 }} / {{ steps.length }} 步</div>
          <div class="step-visual">{{ curStep.visual || '✨' }}</div>
          <div class="step-narration">{{ curStep.narration }}</div>
        </div>
        <el-progress :percentage="steps.length ? Math.round(((stepIdx + 1) / steps.length) * 100) : 0"
          :show-text="false" style="margin: 14px 0" />
        <div class="ctrl-bar">
          <button class="ctrl-btn" :disabled="stepIdx === 0" @click="gotoStep(stepIdx - 1)">⬅️ 上一步</button>
          <button class="ctrl-btn" @click="togglePlay">{{ playing ? '⏸ 暂停' : '▶️ 自动播放' }}</button>
          <button class="ctrl-btn" :disabled="stepIdx >= steps.length - 1" @click="gotoStep(stepIdx + 1)">下一步 ➡️</button>
        </div>
      </div>

      <div class="anim-ops">
        <el-button @click="reset">🔁 换一个主题</el-button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { topicPlaceholder } from '@/config/subjects'
import { generateAnimation } from '@/api/animation'
import { useSpeechSynthesis } from '@/composables/useSpeech'
import { useStudyTimer } from '@/composables/useStudyTimer'

const route = useRoute()
const userStore = useUserStore()
useStudyTimer('animation') // 学习时长埋点

const topic = ref(String(route.query.topic || ''))
const loading = ref(false)
const anim = ref(null)
const playing = ref(false)
const narration = ref('')
const tts = useSpeechSynthesis()
let timer = null

const steps = computed(() => anim.value?.steps || [])

// 主题输入 placeholder: 优先当前学科的示例主题, 无则通用文案
const inputPlaceholder = computed(() =>
  topicPlaceholder(userStore.currentSubject, '输入想看的概念, 如: 冒泡排序'))

/* ---------------- 冒泡排序内置动画 ---------------- */
const INIT_BARS = [58, 23, 90, 41, 75, 12, 66, 34]
const bars = ref([...INIT_BARS])
const hotIdx = ref([])       // 正在比较的两根柱
const sortedFrom = ref(INIT_BARS.length) // 该下标之后为已排好区
let si = 0, sj = 0           // 冒泡排序游标

/** 冒泡排序单步推进: 一次比较(必要时交换) */
function stepOnce() {
  const n = bars.value.length
  if (si >= n - 1) {
    narration.value = '🎉 排序完成! 所有数字都从小到大排好啦!'
    hotIdx.value = []
    sortedFrom.value = 0
    stopTimer()
    return
  }
  hotIdx.value = [sj, sj + 1]
  if (bars.value[sj] > bars.value[sj + 1]) {
    // 交换相邻两根柱(CSS transition 呈现动画)
    const arr = [...bars.value]
    ;[arr[sj], arr[sj + 1]] = [arr[sj + 1], arr[sj]]
    bars.value = arr
    narration.value = `${arr[sj + 1]} 比 ${arr[sj]} 大, 交换位置!`
  } else {
    narration.value = `${bars.value[sj]} ≤ ${bars.value[sj + 1]}, 不用交换, 继续比较~`
  }
  sj++
  if (sj >= n - 1 - si) {
    sj = 0
    si++
    sortedFrom.value = n - si
    narration.value += ` 第 ${si} 轮结束, 最大的数字冒到了最后!`
  }
}

/** 重置冒泡排序 */
function resetSort() {
  stopTimer()
  playing.value = false
  bars.value = [...INIT_BARS]
  si = 0; sj = 0
  hotIdx.value = []
  sortedFrom.value = INIT_BARS.length
  narration.value = '点击播放, 看数字们怎么排队!'
}

/* ---------------- 神经网络内置动画 ---------------- */
// 三层节点坐标: 输入3 隐藏4 输出2
const nnNodes = [
  { x: 90, y: 70, layer: 0 }, { x: 90, y: 140, layer: 0 }, { x: 90, y: 210, layer: 0 },
  { x: 280, y: 50, layer: 1 }, { x: 280, y: 115, layer: 1 }, { x: 280, y: 180, layer: 1 }, { x: 280, y: 245, layer: 1 },
  { x: 470, y: 100, layer: 2 }, { x: 470, y: 180, layer: 2 }
]
// 相邻两层全连接
const nnLinks = []
nnNodes.filter(n => n.layer === 0).forEach(a => {
  nnNodes.filter(n => n.layer === 1).forEach(b => {
    nnLinks.push({ x1: a.x, y1: a.y, x2: b.x, y2: b.y, layer: 0 })
  })
})
nnNodes.filter(n => n.layer === 1).forEach(a => {
  nnNodes.filter(n => n.layer === 2).forEach(b => {
    nnLinks.push({ x1: a.x, y1: a.y, x2: b.x, y2: b.y, layer: 1 })
  })
})
const activeLayer = ref(-1) // 信号当前流经的层

/** 神经网络播放推进: 信号逐层流动 */
function nnStep() {
  activeLayer.value = (activeLayer.value + 1) % 3
  const texts = [
    '信号从输入层出发, 每个数字就是一个特征~',
    '隐藏层的神经元把信号加权求和再激活, 提取出更高级的特征!',
    '输出层给出最终答案, 比如"这是猫"还是"这是狗"! 然后开始新一轮~'
  ]
  narration.value = texts[activeLayer.value] || ''
}

/** 重置神经网络动画 */
function resetNN() {
  stopTimer()
  playing.value = false
  activeLayer.value = -1
  narration.value = '点击播放, 看信号如何在网络中流动!'
}

/* ---------------- 通用逐步播放 ---------------- */
const stepIdx = ref(0)
const curStep = computed(() => steps.value[stepIdx.value] || {})

/** 跳到指定步并朗读 */
function gotoStep(i) {
  if (i < 0 || i >= steps.value.length) return
  stepIdx.value = i
  narration.value = curStep.value.narration || ''
  if (tts.supported) tts.speak(curStep.value.narration)
}

/* ---------------- 播放控制(三种模式共用) ---------------- */
function stopTimer() {
  if (timer) { clearInterval(timer); timer = null }
}

/** 播放/暂停切换 */
function togglePlay() {
  if (playing.value) {
    playing.value = false
    stopTimer()
    return
  }
  playing.value = true
  const key = anim.value?.builtinKey
  if (key === 'bubble_sort') {
    timer = setInterval(stepOnce, 1100)
  } else if (key === 'neural_network') {
    nnStep()
    timer = setInterval(nnStep, 2200)
  } else {
    // 通用 steps: 自动逐步播放
    timer = setInterval(() => {
      if (stepIdx.value >= steps.value.length - 1) {
        playing.value = false
        stopTimer()
        return
      }
      gotoStep(stepIdx.value + 1)
    }, 4000)
  }
}

/** 生成动画脚本 */
async function generate() {
  if (!topic.value.trim()) {
    ElMessage.warning('先输入想看的主题吧~')
    return
  }
  loading.value = true
  try {
    // 携带当前学科, 生成对应学科的讲解动画
    const data = await generateAnimation({ userId: userStore.userId, topic: topic.value.trim(), stage: userStore.stage, subject: userStore.currentSubject })
    anim.value = data
    // 初始化对应模式
    if (data.builtinKey === 'bubble_sort') resetSort()
    else if (data.builtinKey === 'neural_network') resetNN()
    else {
      stepIdx.value = 0
      narration.value = steps.value[0]?.narration || ''
      if (tts.supported && steps.value[0]) tts.speak(steps.value[0].narration)
    }
  } catch (e) { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

/** 重置回表单 */
function reset() {
  stopTimer()
  playing.value = false
  tts.cancel()
  anim.value = null
}

onMounted(() => {
  if (route.query.auto && topic.value) generate()
})

onBeforeUnmount(() => {
  stopTimer()
  tts.cancel()
})
</script>

<style scoped lang="scss">
.anim-page { max-width: 860px; margin: 0 auto; padding: 70px 16px 30px; }
.gen-card { text-align: center; padding: 44px 32px; display: flex; flex-direction: column; gap: 18px; align-items: center; }
.gen-emoji { font-size: 72px; }
.gen-title { margin: 0; font-size: var(--font-title); }
.gen-input { max-width: 460px; }
.anim-title { text-align: center; font-size: var(--font-title); margin: 0 0 4px; }
.anim-concept { text-align: center; margin: 0 0 16px; }

.stage-area { padding: 26px; }

/* 冒泡排序柱状条 */
.bars-box { display: flex; align-items: flex-end; justify-content: center; gap: 14px; height: 240px; }
.bar-wrap { display: flex; align-items: flex-end; }
.bar {
  width: 52px; border-radius: 10px 10px 4px 4px; background: var(--primary-light);
  color: #fff; font-weight: 800; text-align: center; padding-top: 6px;
  transition: height 0.45s ease, background 0.3s;
  &.hot { background: var(--accent); transform-origin: bottom; }
  &.sorted { background: var(--success); }
}

/* 神经网络 SVG */
.nn-svg { width: 100%; max-height: 320px; display: block; }
.nn-line { stroke: var(--border-color); stroke-width: 1.6; transition: stroke 0.3s; }
.nn-line.flow {
  stroke: var(--accent); stroke-width: 2.6;
  stroke-dasharray: 8 6;
  animation: nn-flow 0.8s linear infinite;
}
@keyframes nn-flow { to { stroke-dashoffset: -14; } }
.nn-node {
  fill: var(--bg-soft); stroke: var(--primary); stroke-width: 2.5; transition: fill 0.4s;
  &.lit { fill: var(--primary-light); }
}
.nn-label { fill: var(--text-sub); font-size: 14px; font-weight: 700; }

/* narration 与控制条 */
.narration {
  margin-top: 18px; text-align: center; font-size: calc(var(--font-base) + 2px);
  font-weight: 700; min-height: 34px;
}
.ctrl-bar { display: flex; justify-content: center; gap: 14px; margin-top: 14px; }
.ctrl-btn {
  height: var(--btn-height); padding: 0 24px; border: none; cursor: pointer;
  border-radius: var(--radius-sm); background: var(--primary); color: #fff;
  font-size: var(--font-base); font-weight: 800; box-shadow: var(--shadow);
  &:disabled { background: #ccc; cursor: not-allowed; box-shadow: none; }
}

/* 通用 steps 卡片 */
.step-card {
  background: var(--bg-soft); border-radius: var(--radius); padding: 34px;
  text-align: center; display: flex; flex-direction: column; gap: 14px; min-height: 240px;
  justify-content: center;
}
.step-no { color: var(--text-sub); font-weight: 700; }
.step-visual { font-size: 64px; }
.step-narration { font-size: calc(var(--font-base) + 4px); font-weight: 700; line-height: 1.6; }
.anim-ops { text-align: center; margin-top: 18px; }
</style>
