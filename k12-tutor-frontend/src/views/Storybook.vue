<!--
  互动绘本页
  - 输入主题 → POST /api/storybook/generate 生成绘本
  - 翻页阅读器: 每页 bgColor 背景 + 超大 emoji + 一句话文本, 大翻页按钮, 页码圆点
  - speechSynthesis 自动朗读当前页文本(能力检测, 不支持则静默)
  - 支持 ?resourceId= 读取内置/已生成绘本; ?topic=&auto=1 自动生成
-->
<template>
  <div class="storybook-page">
    <!-- 生成表单 -->
    <div v-if="!book" class="gen-card k-card">
      <div class="gen-emoji k-bounce">📖</div>
      <h2 class="gen-title">{{ userStore.isKids ? '想听什么故事呀?' : '生成主题绘本' }}</h2>
      <!-- 主题输入: placeholder 用当前学科的示例主题 -->
      <el-input v-model="topic" size="large" class="gen-input"
        :placeholder="inputPlaceholder" @keyup.enter="generate" />
      <button class="k-big-btn" :disabled="loading" @click="generate">
        {{ loading ? '✨ 正在画绘本...' : '✨ 开始生成' }}
      </button>
      <div v-if="loading" class="gen-loading">🎨 AI 正在为你创作绘本, 请稍等~</div>
    </div>

    <!-- 绘本阅读器 -->
    <div v-else class="reader">
      <h2 class="book-title">{{ book.title }}</h2>
      <div class="page-card" :class="`layout-${curPage.layout?.template || 'fullBleed'}`"
        :style="{ backgroundColor: curPage.bgColor || 'var(--bg-soft)' }">
        <div class="page-art" :class="{ illustrated: curPage.imageUrl }">
          <img v-if="curPage.imageUrl" :src="curPage.imageUrl" :alt="curPage.sceneDesc || book.title" />
          <div v-else class="page-emoji k-bounce">{{ curPage.emoji || '📖' }}</div>
        </div>
        <div class="page-copy" :class="[
          `copy-${curPage.layout?.textPosition || 'bottom'}`,
          `align-${curPage.layout?.textAlign || 'center'}`,
          `panel-${curPage.layout?.textPanel || 'paper'}`
        ]">
          <div class="page-text">{{ curPage.text }}</div>
          <div class="page-scene k-sub" v-if="curPage.sceneDesc">{{ curPage.sceneDesc }}</div>
        </div>
      </div>

      <!-- 翻页控制 -->
      <div class="pager">
        <button class="page-btn" :disabled="pageIdx === 0" @click="prevPage">⬅️ 上一页</button>
        <div class="dots">
          <span v-for="(p, i) in book.pages" :key="i" class="dot"
            :class="{ on: i === pageIdx }" @click="goPage(i)" />
        </div>
        <button class="page-btn" :disabled="pageIdx >= book.pages.length - 1" @click="nextPage">下一页 ➡️</button>
      </div>

      <div class="reader-ops">
        <el-button v-if="tts.supported" @click="tts.speak(curPage.text)">🔊 再读一遍</el-button>
        <el-button @click="reset">🔁 换一个故事</el-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { topicPlaceholder } from '@/config/subjects'
import { generateStorybook } from '@/api/storybook'
import { getResourceDetail } from '@/api/resource'
import { useSpeechSynthesis } from '@/composables/useSpeech'
import { useStudyTimer } from '@/composables/useStudyTimer'

const route = useRoute()
const userStore = useUserStore()
useStudyTimer('storybook') // 学习时长埋点

const topic = ref(String(route.query.topic || ''))
const loading = ref(false)
const book = ref(null)
const pageIdx = ref(0)
const tts = useSpeechSynthesis()

const curPage = computed(() => book.value?.pages?.[pageIdx.value] || {})

// 主题输入 placeholder: 优先当前学科的示例主题, 无则通用文案
const inputPlaceholder = computed(() =>
  topicPlaceholder(userStore.currentSubject, '输入绘本主题, 试试你喜欢的知识点'))

/** 朗读当前页(自动) */
function readCurrent() {
  if (tts.supported && curPage.value.text) tts.speak(curPage.value.text)
}

/** 生成绘本 */
async function generate() {
  if (!topic.value.trim()) {
    ElMessage.warning('先告诉我故事主题吧~')
    return
  }
  loading.value = true
  try {
    // 携带当前学科, 生成对应学科的绘本内容
    const data = await generateStorybook({ userId: userStore.userId, topic: topic.value.trim(), stage: userStore.stage, subject: userStore.currentSubject })
    openBook(data)
  } catch (e) { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

/** 打开绘本并朗读第一页 */
function openBook(data) {
  if (!data || !Array.isArray(data.pages) || !data.pages.length) {
    ElMessage.warning('绘本内容为空')
    return
  }
  book.value = data
  pageIdx.value = 0
  readCurrent()
}

function prevPage() { if (pageIdx.value > 0) { pageIdx.value--; readCurrent() } }
function nextPage() { if (pageIdx.value < book.value.pages.length - 1) { pageIdx.value++; readCurrent() } }
function goPage(i) { pageIdx.value = i; readCurrent() }

/** 重置回生成表单 */
function reset() {
  tts.cancel()
  book.value = null
}

onMounted(async () => {
  // 从资源中心进入: 读已有绘本资源
  if (route.query.resourceId) {
    loading.value = true
    try {
      const res = await getResourceDetail(route.query.resourceId)
      // content 可能是 JSON 字符串
      const content = typeof res.content === 'string' ? JSON.parse(res.content) : res.content
      openBook({
        title: res.title,
        pages: content.pages || content,
        generation: content.generation || res.generation,
        source: res.source
      })
    } catch (e) {
      ElMessage.error('绘本加载失败')
    } finally {
      loading.value = false
    }
    return
  }
  // 从闯关地图/对话进入: 自动生成
  if (route.query.auto && topic.value) generate()
})
</script>

<style scoped lang="scss">
.storybook-page { max-width: 860px; margin: 0 auto; padding: 70px 16px 30px; }
.gen-card {
  text-align: center; padding: 44px 32px; display: flex; flex-direction: column;
  gap: 18px; align-items: center;
}
.gen-emoji { font-size: 72px; }
.gen-title { margin: 0; font-size: var(--font-title); }
.gen-input { max-width: 460px; }
.gen-loading { color: var(--text-sub); font-weight: 700; }

.book-title { text-align: center; font-size: var(--font-title); margin: 0 0 18px; }
.page-card {
  overflow: hidden; border-radius: var(--radius); min-height: 0; padding: 18px;
  display: flex; flex-direction: column; gap: 14px;
  box-shadow: var(--shadow); transition: background-color 0.5s;
}
.page-art { width: 100%; aspect-ratio: 16 / 9; display: grid; place-items: center; }
.page-art.illustrated { background: rgba(255, 255, 255, .16); }
.page-art img { width: 100%; height: 100%; object-fit: contain; }
.page-emoji { font-size: 132px; filter: drop-shadow(0 12px 8px rgba(61, 48, 32, .16)); }
.page-copy {
  width: min(620px, 100%); box-sizing: border-box; margin: 0 auto; padding: 14px 20px; border-radius: 18px;
  display: flex; flex-direction: column; gap: 8px; align-self: end;
}
.panel-paper { background: rgba(255, 255, 255, .9); box-shadow: 0 8px 24px rgba(61, 48, 32, .14); }
.panel-cream { background: rgba(255, 248, 224, .92); box-shadow: 0 8px 24px rgba(61, 48, 32, .14); }
.panel-none { background: rgba(255, 255, 255, .3); text-shadow: 0 1px 2px #fff; }
.align-left { text-align: left; align-items: flex-start; }
.align-center { text-align: center; align-items: center; }
.page-text {
  font-size: calc(var(--font-base) + 8px); font-weight: 800; line-height: 1.6; color: #3d3020;
}
.page-scene { font-style: italic; color: #6c5b48; }

.pager { display: flex; align-items: center; justify-content: space-between; margin-top: 20px; gap: 12px; }
.page-btn {
  height: var(--btn-height); padding: 0 24px; border: none; cursor: pointer;
  border-radius: var(--radius-sm); background: var(--primary); color: #fff;
  font-size: var(--font-base); font-weight: 800; box-shadow: var(--shadow);
  &:disabled { background: #ccc; cursor: not-allowed; box-shadow: none; }
}
.dots { display: flex; gap: 8px; flex-wrap: wrap; justify-content: center; }
.dot {
  width: 14px; height: 14px; border-radius: 50%; background: var(--border-color);
  cursor: pointer; transition: all 0.2s;
  &.on { background: var(--primary); transform: scale(1.3); }
}
.reader-ops { text-align: center; margin-top: 18px; }
@media (max-width: 640px) {
  .page-card { padding: 12px; }
}
</style>
