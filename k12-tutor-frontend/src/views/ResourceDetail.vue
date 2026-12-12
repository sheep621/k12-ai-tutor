<!--
  高中资源详情页
  - 对齐 ai-tutor 资源页签点开后的三栏结构: 大纲 / 主内容 / 信息与相关推荐
  - doc/ppt/storybook 使用幻灯片 + Markdown 阅读
  - video/animation 使用视频脚本/分镜式阅读
-->
<template>
  <component
    :is="detailFrameComponent"
    v-loading="loading"
    class="resource-detail-page"
    :class="{ 'junior-resource-detail': userStore.stage === 3, 'senior-resource-detail': userStore.stage === 4, 'mindmap-resource-detail': isMindmap }"
    :projector-frame="false"
  >
    <template v-if="res">
      <header class="detail-header senior-glass">
        <div>
          <div class="breadcrumb">
            <button type="button" @click="router.push('/resources')">资源集合</button>
            <span>/</span>
            <span>{{ typeLabel(res.type) }}</span>
          </div>
          <h1 class="detail-title senior-gradient-text">{{ res.title }}</h1>
          <p class="detail-sub">{{ res.topic || '中学专题学习资源' }}</p>
        </div>
        <div class="header-actions">
          <el-button v-if="userStore.stage < 3" @click="router.back()">返回</el-button>
          <el-button
            v-if="juniorPlanStep"
            type="success"
            :disabled="stage2VideoRequiresWatch && !stage2VideoCanPractice"
            @click="completeJuniorResource"
          >
            完成学习并去{{ juniorPracticeLabel }}
          </el-button>
          <el-button
            v-else-if="workflowResourceKey"
            :type="userStore.stage === 4 ? 'primary' : 'success'"
            @click="completeWorkflowResource"
          >
            完成学习并做练习
          </el-button>
          <el-button type="primary" :disabled="!downloadUrl" @click="downloadResource">下载资源</el-button>
        </div>
      </header>

      <section v-if="juniorPlanStep" class="junior-task-banner">
        <div>
          <span>当前优先级 {{ juniorPlanStep.priority }}</span>
          <h2>先学完这个资源，再完成{{ juniorPracticeLabel }}</h2>
          <p>{{ juniorPlanStep.topic }} · 学习完成后系统会记录进度，并带你进入下一步。</p>
        </div>
        <el-button
          type="success"
          size="large"
          :disabled="stage2VideoRequiresWatch && !stage2VideoCanPractice"
          @click="completeJuniorResource"
        >
          {{ stage2VideoRequiresWatch && !stage2VideoCanPractice ? '观看满三分之二后去练习' : '我学完了，去练习' }}
        </el-button>
      </section>

      <div class="detail-layout" :class="{ 'mindmap-detail-layout': isMindmap }">
        <aside class="side-card senior-glass outline-card">
          <div v-if="userStore.stage === 3" class="junior-resource-summary">
            <h3>资源信息</h3>
            <div class="junior-summary-row"><span>类型</span><strong>{{ typeLabel(res.type) }}</strong></div>
            <div class="junior-summary-row"><span>学科</span><strong>{{ res.subject || userStore.currentSubject || '全学科' }}</strong></div>
            <div class="junior-summary-row"><span>来源</span><strong>{{ sourceLabel(res.source) }}</strong></div>
          </div>
          <div v-if="userStore.stage === 4" class="senior-resource-summary">
            <h3>资源信息</h3>
            <div class="senior-summary-row"><span>类型</span><strong>{{ typeLabel(res.type) }}</strong></div>
            <div class="senior-summary-row"><span>学科</span><strong>{{ res.subject || userStore.currentSubject || '全学科' }}</strong></div>
            <div class="senior-summary-row"><span>来源</span><strong>{{ sourceLabel(res.source) }}</strong></div>
            <div class="senior-summary-row"><span>主题</span><strong>{{ res.topic || '未分类' }}</strong></div>
          </div>
          <div class="card-header">
            <h3>资源大纲</h3>
            <span>{{ outline.length }} 项</span>
          </div>
          <div class="outline-list">
            <button
              v-for="(item, index) in outline"
              :key="index"
              type="button"
              class="outline-item"
              :class="{ active: index === activeOutlineIndex }"
              @click="goOutline(index)"
            >
              <span>{{ String(index + 1).padStart(2, '0') }}</span>
              <strong>{{ item }}</strong>
            </button>
          </div>
        </aside>

        <main class="reader-card senior-glass">
          <div class="reader-toolbar">
            <div v-if="userStore.stage !== 3" class="reader-tabs">
              <button
                v-for="tab in readerTabs"
                :key="tab.value"
                type="button"
                :class="{ active: readerMode === tab.value }"
                @click="readerMode = tab.value"
              >
                {{ tab.label }}
              </button>
            </div>
            <div v-if="isDeckMode" class="slide-actions">
              <button type="button" :disabled="slideIdx === 0" @click="slideIdx--">上一页</button>
              <span>{{ slideIdx + 1 }} / {{ deckSlides.length }}</span>
              <button type="button" :disabled="slideIdx >= deckSlides.length - 1" @click="slideIdx++">下一页</button>
            </div>
          </div>

          <section v-if="isVideo" class="video-reader">
            <div class="video-player-shell">
              <iframe
                v-if="mediaVisible && bilibiliPlayerUrl"
                ref="bilibiliIframeRef"
                :key="bilibiliPlayerUrl"
                :src="bilibiliPlayerUrl"
                class="video-player"
                title="B站教学视频播放器"
                allow="autoplay; fullscreen; picture-in-picture"
                allowfullscreen
                @load="handleBilibiliPlayerLoad"
              />
              <div
                v-if="stage2VideoRequiresWatch && bilibiliPlayerUrl && !stage2VideoCanPractice"
                class="stage2-video-seek-lock"
                aria-label="视频进度锁定"
                @pointerdown.prevent.stop
                @click.prevent.stop
              />
              <video
                v-else-if="mediaVisible && directVideoUrl && !videoPlaybackFailed"
                ref="nativeVideoRef"
                :src="directVideoUrl"
                class="video-player"
                controls
                preload="metadata"
                playsinline
                @play="handleStage2VideoPlay"
                @pause="handleStage2VideoPause"
                @loadedmetadata="handleStage2VideoMetadata"
                @durationchange="handleStage2VideoMetadata"
                @timeupdate="handleStage2VideoTimeUpdate"
                @seeking="handleStage2VideoSeeking"
                @ended="handleStage2VideoEnded"
                @loadeddata="videoPlaybackFailed = false"
                @error="handleVideoError"
              />
              <div v-else class="video-unavailable">
                <div class="play-mark">▶</div>
                <h2>暂时无法在页面内加载该视频</h2>
                <p>{{ videoUnavailableText }}</p>
              </div>
            </div>
            <div class="video-meta-bar">
              <div><strong>{{ res.title }}</strong><span>{{ res.topic }}</span></div>
              <el-button v-if="externalVideoUrl" type="primary" plain @click="openVideoSource">{{ videoSourceButtonText }}</el-button>
            </div>
            <div v-if="bilibiliPlayerUrl && stage2VideoRequiresWatch && !stage2VideoCanPractice" class="stage2-watch-actions">
              <el-button
                type="success"
                size="small"
                @click="confirmBilibiliVideoWatched"
              >
                确认已观看三分之二，去练习
              </el-button>
            </div>
            <div v-if="script.length" class="video-notes">
              <h3>视频学习提要</h3>
              <ol><li v-for="(s, index) in script" :key="index"><strong>{{ s.scene || s.title }}</strong><span>{{ s.narration || s.content || s.text }}</span></li></ol>
            </div>
          </section>

          <section v-else-if="isAnimation" class="animation-reader">
            <template v-if="animationVideoUrl">
              <div class="video-player-shell animation-video-shell">
                <video
                  v-if="mediaVisible"
                  ref="nativeVideoRef"
                  :key="animationVideoUrl"
                  :src="animationVideoUrl"
                  class="video-player"
                  controls
                  muted
                  preload="metadata"
                  playsinline
                />
              </div>
              <div class="video-meta-bar animation-video-meta">
                <div>
                  <strong>{{ parsed?.title || res.title }}</strong>
                  <span>程序化教学动画 · {{ parsed?.durationSeconds ? `${Math.round(parsed.durationSeconds)} 秒` : 'MP4 正片' }}</span>
                </div>
              </div>
              <p v-if="parsed?.concept" class="animation-concept"><strong>核心概念</strong>{{ parsed.concept }}</p>
            </template>
            <template v-else-if="script.length">
              <div class="animation-stage" :class="{ playing: animationPlaying }">
                <div class="animation-stage-head">
                  <div>
                    <span>AI 动画讲解</span>
                    <h2>{{ parsed?.title || res.title }}</h2>
                  </div>
                  <strong>{{ animationStepIdx + 1 }} / {{ script.length }}</strong>
                </div>

                <div class="animation-canvas">
                  <div class="motion-rings" aria-hidden="true"><i></i><i></i><i></i></div>
                  <div class="demo-nodes" aria-hidden="true">
                    <span
                      v-for="node in animationNodes"
                      :key="node.index"
                      :class="{ active: node.active, passed: node.passed }"
                      :style="{ '--node-delay': `${node.index * 55}ms` }"
                    >{{ node.label }}</span>
                  </div>
                  <transition name="animation-scene" mode="out-in">
                    <div :key="animationStepIdx" class="scene-copy">
                      <span class="scene-badge">分镜 {{ animationStepIdx + 1 }}</span>
                      <p>{{ currentAnimationStep.visual || '正在演示当前知识步骤' }}</p>
                    </div>
                  </transition>
                </div>

                <div class="animation-narration">
                  <span class="narration-mark">旁白</span>
                  <p>{{ currentAnimationStep.narration || currentAnimationStep.content || currentAnimationStep.text }}</p>
                </div>

                <div class="animation-progress" aria-label="动画播放进度">
                  <button
                    v-for="(_, index) in script"
                    :key="index"
                    type="button"
                    :class="{ active: index === animationStepIdx, done: index < animationStepIdx }"
                    :aria-label="`跳转到分镜 ${index + 1}`"
                    @click="gotoAnimationStep(index)"
                  />
                </div>

                <div class="animation-controls">
                  <el-tooltip content="上一步" placement="top">
                    <button type="button" :disabled="animationStepIdx === 0" aria-label="上一步" @click="gotoAnimationStep(animationStepIdx - 1)">
                      <el-icon><ArrowLeft /></el-icon>
                    </button>
                  </el-tooltip>
                  <el-tooltip :content="animationPlaying ? '暂停动画' : (animationStepIdx === script.length - 1 ? '重新播放' : '播放动画')" placement="top">
                    <button type="button" class="animation-play-button" :aria-label="animationPlaying ? '暂停动画' : '播放动画'" @click="toggleAnimation">
                      <el-icon><VideoPause v-if="animationPlaying" /><RefreshRight v-else-if="animationStepIdx === script.length - 1" /><VideoPlay v-else /></el-icon>
                    </button>
                  </el-tooltip>
                  <el-tooltip content="下一步" placement="top">
                    <button type="button" :disabled="animationStepIdx >= script.length - 1" aria-label="下一步" @click="gotoAnimationStep(animationStepIdx + 1)">
                      <el-icon><ArrowRight /></el-icon>
                    </button>
                  </el-tooltip>
                </div>
              </div>
              <p v-if="parsed?.concept" class="animation-concept"><strong>核心概念</strong>{{ parsed.concept }}</p>
            </template>
            <div v-else class="md-body reader-markdown" v-html="renderMd(docContent || '动画分镜数据暂不可用')" />
          </section>

          <section v-else-if="isMindmap" class="mindmap-reader">
            <div ref="mindmapRef" class="mindmap-canvas" />
            <div class="mindmap-help">滚动缩放，拖动查看完整导图</div>
          </section>

          <section v-else-if="isPpt" class="ppt-file-reader">
            <div class="ppt-file-bar">
              <div class="ppt-file-name">
                <span class="ppt-file-icon">📊</span>
                <strong>{{ pptFileName }}</strong>
                <span>.pptx</span>
              </div>
              <span class="ppt-file-hint">真实 PPT 在线预览</span>
            </div>
            <div v-if="isPptFile" class="ppt-file-stage">
              <VueOfficePptx
                :key="pptSourceKey"
                :src="pptSource"
                class="ppt-file-viewer"
                @rendered="onPptRendered"
                @error="onPptError"
              />
              <div v-if="pptLoading" class="ppt-file-loading">正在加载 PPT…</div>
              <div v-if="pptError" class="ppt-file-error">{{ pptError }}</div>
            </div>
            <div v-else class="ppt-file-stage ppt-file-missing">
              <div class="ppt-file-error">该资源没有真实的 PPTX 文件，未使用 JSON 代替。请重新生成 PPT 资源。</div>
            </div>
          </section>

          <section v-else-if="isDeckMode" class="slide-deck">
            <transition name="slide-fade" mode="out-in">
              <article :key="slideIdx" class="slide-frame">
                <div class="slide-title-band">
                  <span class="slide-title-deco"></span>
                  <h2>{{ currentSlide.title }}</h2>
                  <span class="slide-title-counter">{{ slideIdx + 1 }}/{{ deckSlides.length }}</span>
                </div>
                <div class="slide-body">
                  <ul v-if="currentSlide.points?.length">
                    <li v-for="(p, i) in currentSlide.points" :key="i">{{ p }}</li>
                  </ul>
                  <div v-else class="md-body" v-html="currentSlide.html || renderMd(currentSlide.content || '')" />
                </div>
                <footer class="slide-footer">
                  <span>启智星航</span>
                  <span>{{ typeLabel(res.type) }}</span>
                </footer>
              </article>
            </transition>
          </section>

          <section v-else class="markdown-reader">
            <div class="md-body reader-markdown" v-html="renderMd(docContent || '暂无文档内容')" />
          </section>
        </main>

        <aside class="side-card senior-glass info-card">
          <div class="card-header">
            <h3>{{ userStore.stage >= 3 ? 'AI助手' : '资源信息' }}</h3>
          </div>
          <div v-if="userStore.stage !== 4" class="info-list">
            <div class="info-row">
              <span>类型</span>
              <strong>{{ typeLabel(res.type) }}</strong>
            </div>
            <div class="info-row">
              <span>学科</span>
              <strong>{{ res.subject || '全学科' }}</strong>
            </div>
            <div class="info-row">
              <span>来源</span>
              <strong>{{ sourceLabel(res.source) }}</strong>
            </div>
            <div class="info-row">
              <span>主题</span>
              <strong>{{ res.topic || '未分类' }}</strong>
            </div>
          </div>

          <div class="ai-box">
            <div v-if="userStore.stage < 3" class="box-title">AI 快捷动作</div>
            <button
              v-if="userStore.stage < 3"
              type="button"
              :disabled="stage2VideoRequiresWatch && !stage2VideoCanPractice"
              @click="goQuiz"
            >
              {{ stage2VideoRequiresWatch && !stage2VideoCanPractice ? '观看满三分之二后练习' : '生成配套练习' }}
            </button>
            <button type="button" @click="goEvaluation">进入学习评估</button>
            <button type="button" @click="goPath">查看学习路径</button>
          </div>

          <div class="related-box">
            <div class="box-title">{{ userStore.stage === 3 ? '相关推荐' : '相关推荐' }}</div>
            <div v-if="relatedLoading" class="related-empty">正在加载...</div>
            <div v-else-if="!relatedList.length" class="related-empty">暂无相关推荐</div>
            <template v-else>
              <button
                v-for="item in relatedList"
                :key="item.resourceId"
                type="button"
                class="related-item"
                @click="openRelated(item)"
              >
                <span v-if="userStore.stage < 3">{{ typeEmoji(item.type) }}</span>
                <strong>{{ item.title }}</strong>
              </button>
            </template>
          </div>
        </aside>
      </div>
    </template>
    <el-empty v-else-if="!loading" description="资源不存在" />
  </component>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, ArrowRight, RefreshRight, VideoPause, VideoPlay } from '@element-plus/icons-vue'
import VueOfficePptx from '@vue-office/pptx'
import * as echarts from 'echarts'
import { getResourceDetail, listResources } from '@/api/resource'
import { markJuniorProgress } from '@/api/junior'
import { renderMd } from '@/composables/useMarkdown'
import { useStudyTimer } from '@/composables/useStudyTimer'
import { useUserStore } from '@/stores/user'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'
import {
  getJuniorLearningPlan,
  getPracticeRouteForStep,
  markJuniorResourceLearned
} from '@/composables/useJuniorLearningPlan'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
useStudyTimer('resource')

const detailFrameComponent = computed(() => userStore.stage === 4 ? FrostGlassCard : 'div')

const loading = ref(false)
const relatedLoading = ref(false)
const res = ref(null)
const relatedList = ref([])
const slideIdx = ref(0)
const readerMode = ref('slide')
const juniorPlan = ref(null)
const mindmapRef = ref(null)
const nativeVideoRef = ref(null)
const bilibiliIframeRef = ref(null)
const mediaVisible = ref(true)
const videoPlaybackFailed = ref(false)
const stage2VideoDuration = ref(0)
const stage2VideoElapsed = ref(0)
// 当前播放位置用于页面进度条；累计有效观看位置用于防止跳过视频。
const stage2VideoWatchedElapsed = ref(0)
const stage2VideoStarted = ref(false)
const stage2VideoPlaying = ref(false)
const bilibiliVideoWatchConfirmed = ref(false)
const animationStepIdx = ref(0)
const animationPlaying = ref(false)
const pptLoading = ref(false)
const pptError = ref('')
const pptRenderSucceeded = ref(false)
let mindmapChart = null
let animationTimer = null
let pptTextObserver = null

const parsed = computed(() => {
  const c = res.value?.content
  if (c == null) return null
  if (typeof c === 'object') return c
  try { return JSON.parse(c) } catch { return c }
})

const docContent = computed(() => {
  if (typeof parsed.value === 'string') return parsed.value
  if (parsed.value?.markdown) return parsed.value.markdown
  if (parsed.value?.content) return parsed.value.content
  return ''
})

const script = computed(() => {
  if (Array.isArray(parsed.value?.script)) return parsed.value.script
  if (Array.isArray(parsed.value?.scenes)) return parsed.value.scenes
  if (Array.isArray(parsed.value?.steps)) return parsed.value.steps
  return []
})

const currentAnimationStep = computed(() => script.value[animationStepIdx.value] || {})

const markdownSlides = computed(() => {
  const content = docContent.value
  if (!content) return []
  const chunks = content.split(/\n(?=#{1,2}\s+)/).filter(Boolean)
  return chunks.map((chunk, index) => {
    const title = (chunk.match(/^#{1,2}\s+(.+)$/m)?.[1] || `第 ${index + 1} 页`).trim()
    return { title, content: chunk }
  })
})

function cleanPptText(value) {
  const text = String(value ?? '').replace(/\s+/g, ' ').trim()
  if (!text || /<\/?(?:a|p|c|r|p14|a14):|<\?xml|xmlns:/i.test(text) || text.length > 2000) return ''
  return text
}

const deckSlides = computed(() => {
  if (Array.isArray(parsed.value?.slides) && parsed.value.slides.length) {
    const cleaned = parsed.value.slides.map((slide, index) => {
      const cleanTitle = cleanPptText(slide?.title)
      const points = Array.isArray(slide?.points)
        ? slide.points.map(cleanPptText).filter(point => point && point !== cleanTitle)
        : []
      const content = cleanPptText(slide?.content)
      return { ...slide, title: cleanTitle || `第 ${index + 1} 页`, points, content }
    }).filter(slide => slide.points.length || slide.content || !/^第 \d+ 页$/.test(slide.title))
    if (cleaned.length) return cleaned
    return [{ title: 'PPT 原文件', points: ['未提取到可展示的幻灯片文字，请点击右上角“下载资源”查看原文件。'] }]
  }
  return markdownSlides.value
})

const currentSlide = computed(() => deckSlides.value[slideIdx.value] || { title: '暂无内容', points: [] })
const isVideo = computed(() => res.value?.type === 'video')
const isAnimation = computed(() => res.value?.type === 'animation')
const isMindmap = computed(() => res.value?.type === 'mindmap')
const isPpt = computed(() => res.value?.type === 'ppt')
const pptFileUrl = computed(() => {
  if (res.value?.type !== 'ppt') return ''
  return String(res.value?.url || res.value?.fileUrl || '')
})
const pptSource = computed(() => pptFileUrl.value)
const pptSourceKey = computed(() => pptFileUrl.value)
const isPptFile = computed(() => res.value?.type === 'ppt' && !!pptSource.value)
const pptFileName = computed(() => {
  const urlName = pptFileUrl.value.split(/[\\/]/).pop()?.split('?')[0]?.replace(/\.pptx?$/i, '')
  return urlName || res.value?.title || '课程课件'
})
const isVideoLike = computed(() => isVideo.value || isAnimation.value)
const activeOutlineIndex = computed(() => isAnimation.value ? animationStepIdx.value : slideIdx.value)
const animationNodes = computed(() => {
  const binarySearch = /二分|折半|binary/i.test(`${res.value?.title || ''}${res.value?.topic || ''}`)
  const values = binarySearch ? [2, 4, 6, 8, 10, 12, 14, 16, 18, 20] : ['输入', '分析', '判断', '处理', '验证', '结果']
  const ratio = script.value.length > 1 ? animationStepIdx.value / (script.value.length - 1) : 0
  const narrowed = binarySearch ? Math.min(4, Math.floor(ratio * 5)) : 0
  const start = binarySearch ? narrowed : 0
  const end = binarySearch ? values.length - 1 - narrowed : values.length - 1
  const focus = binarySearch
    ? Math.max(start, Math.min(end, Math.floor((start + end) / 2)))
    : Math.min(values.length - 1, Math.floor(ratio * values.length))
  return values.map((label, index) => ({
    index,
    label,
    active: index === focus,
    passed: binarySearch ? (index < start || index > end) : index < focus
  }))
})
const isDeckMode = computed(() => !isVideoLike.value && !isMindmap.value && !isPpt.value && readerMode.value === 'slide' && deckSlides.value.length > 0)
const downloadUrl = computed(() => res.value?.url || res.value?.fileUrl || '')
const externalVideoUrl = computed(() => isVideo.value ? String(res.value?.url || '') : '')
const bilibiliPlayerUrl = computed(() => {
  const match = externalVideoUrl.value.match(/(?:video\/|bvid=)(BV[0-9A-Za-z]+)/i)
  return match ? `https://player.bilibili.com/player.html?bvid=${match[1]}&page=1&high_quality=1&autoplay=0` : ''
})
const directVideoUrl = computed(() => /\.(mp4|webm|ogg)(?:$|\?)/i.test(externalVideoUrl.value) ? externalVideoUrl.value : '')
const isUploadedVideo = computed(() => isVideo.value && res.value?.source === 'uploaded')
const videoSourceButtonText = computed(() => bilibiliPlayerUrl.value
  ? '播放有问题？前往B站'
  : (isUploadedVideo.value ? '下载原视频' : '打开视频来源'))
const videoUnavailableText = computed(() => isUploadedVideo.value
  ? '当前视频编码或格式不受浏览器支持，可下载原视频后播放。'
  : '可以前往视频来源页继续观看。')
const animationVideoUrl = computed(() => {
  if (!isAnimation.value) return ''
  const url = String(res.value?.url || parsed.value?.mediaUrl || '')
  return /\.(mp4|webm|ogg)(?:$|\?)/i.test(url) ? url : ''
})
const juniorPlanStep = computed(() => {
  if (![2, 3].includes(userStore.stage) || !route.query.planStep) return null
  return juniorPlan.value?.steps?.find(step => step.stepId === String(route.query.planStep)) || null
})
const workflowResourceKey = computed(() =>
  userStore.stage >= 3 && route.query.workflow && route.query.resourceKey
    ? String(route.query.resourceKey)
    : ''
)
const juniorPracticeLabel = computed(() =>
  userStore.stage === 2 ? '习题练习' : (juniorPlanStep.value?.practiceType === 'code' ? '编程练习' : '习题练习')
)
const stage2VideoRequiresWatch = computed(() =>
  userStore.stage === 2 && isVideo.value && !juniorPlanStep.value?.resourceDone
)
const stage2VideoCanPractice = computed(() => {
  if (!stage2VideoRequiresWatch.value) return true
  if (bilibiliPlayerUrl.value) return bilibiliVideoWatchConfirmed.value
  return stage2VideoDuration.value > 0 && stage2VideoWatchedElapsed.value >= stage2VideoDuration.value * 2 / 3
})
const readerTabs = computed(() => {
  if (isVideo.value) return [{ value: 'video', label: '在线播放' }]
  if (isAnimation.value) return [{ value: 'animation', label: '动画讲解' }]
  if (isMindmap.value) return [{ value: 'mindmap', label: '导图视图' }]
  if (isPpt.value) return [{ value: 'ppt', label: '原始 PPT' }]
  return [
    { value: 'slide', label: '幻灯片阅读' },
    { value: 'markdown', label: '原文阅读' }
  ]
})

function sanitizePptPreviewText() {
  const viewer = document.querySelector('.ppt-file-viewer')
  if (!viewer) return
  const walker = document.createTreeWalker(viewer, NodeFilter.SHOW_TEXT)
  let node = walker.nextNode()
  while (node) {
    if (node.nodeValue?.includes('undefined')) {
      node.nodeValue = node.nodeValue.replace(/undefined/g, '')
    }
    node = walker.nextNode()
  }
}

function observePptPreviewText() {
  pptTextObserver?.disconnect()
  const viewer = document.querySelector('.ppt-file-viewer')
  if (!viewer) return
  pptTextObserver = new MutationObserver(sanitizePptPreviewText)
  pptTextObserver.observe(viewer, { childList: true, subtree: true, characterData: true })
}

async function onPptRendered() {
  pptRenderSucceeded.value = true
  pptLoading.value = false
  pptError.value = ''
  await nextTick()
  sanitizePptPreviewText()
  observePptPreviewText()
}

function hasVisiblePptContent() {
  const viewer = document.querySelector('.ppt-file-viewer')
  if (!viewer) return false
  return !!viewer.querySelector('svg, canvas, img, [class*="slide"], [class*="page"]')
}

function onPptError() {
  pptLoading.value = false
  // 部分第三方模板的图片、字体或动画无法解析时会触发 error，
  // 但其余幻灯片仍已成功显示，不能用全屏错误层遮挡真实内容。
  window.setTimeout(() => {
    if (pptRenderSucceeded.value || hasVisiblePptContent()) {
      pptRenderSucceeded.value = true
      pptError.value = ''
      return
    }
    pptError.value = 'PPT 加载失败，请确认文件地址可访问且文件未损坏。'
  }, 800)
}

const outline = computed(() => {
  if (isAnimation.value && animationVideoUrl.value) return ['动画正片']
  if (isVideoLike.value && script.value.length) {
    return script.value.map((s, i) => s.scene || s.title || `分镜 ${i + 1}`)
  }
  if (deckSlides.value.length) return deckSlides.value.map((s, i) => s.title || `第 ${i + 1} 页`)
  return ['资源正文']
})

function typeEmoji(type) {
  return { doc: '📄', ppt: '📊', mindmap: '🧠', video: '🎞️', storybook: '📖', animation: '🎬' }[type] || '📦'
}

function typeLabel(type) {
  return { doc: '讲解文档', ppt: 'PPT讲义', mindmap: '思维导图', video: '教学视频', storybook: '图文资源', animation: '动画资源' }[type] || '学习资源'
}

function sourceLabel(source) {
  return { generated: 'AI生成', 'agent-generated': '资源生成智能体', uploaded: '上传', builtin: '内置' }[source] || source || '未知'
}

function goOutline(index) {
  if (isAnimation.value) {
    gotoAnimationStep(index)
    return
  }
  if (!isVideoLike.value && deckSlides.value.length) {
    readerMode.value = 'slide'
    slideIdx.value = index
  }
}

function clearAnimationTimer() {
  if (animationTimer) clearTimeout(animationTimer)
  animationTimer = null
}

function stopAnimation() {
  clearAnimationTimer()
  animationPlaying.value = false
}

function scheduleAnimationStep() {
  clearAnimationTimer()
  if (!animationPlaying.value) return
  animationTimer = setTimeout(() => {
    if (animationStepIdx.value >= script.value.length - 1) {
      stopAnimation()
      return
    }
    animationStepIdx.value += 1
    scheduleAnimationStep()
  }, 6500)
}

function toggleAnimation() {
  if (!script.value.length) return
  if (animationPlaying.value) {
    stopAnimation()
    return
  }
  if (animationStepIdx.value >= script.value.length - 1) animationStepIdx.value = 0
  animationPlaying.value = true
  scheduleAnimationStep()
}

function gotoAnimationStep(index) {
  if (!script.value.length) return
  animationStepIdx.value = Math.max(0, Math.min(index, script.value.length - 1))
  if (animationPlaying.value) scheduleAnimationStep()
}

function openVideoSource() {
  if (externalVideoUrl.value) window.open(externalVideoUrl.value, '_blank', 'noopener')
}

function handleVideoError() {
  nativeVideoRef.value?.pause?.()
  videoPlaybackFailed.value = true
}

function parseVideoDuration(value) {
  if (typeof value === 'number' && Number.isFinite(value) && value > 0) return value
  const text = String(value ?? '').trim()
  if (!text) return 0
  if (/^\d+(?:\.\d+)?$/.test(text)) return Number(text)
  const parts = text.split(':').map(Number)
  if (parts.some(part => !Number.isFinite(part))) return 0
  if (parts.length === 2) return parts[0] * 60 + parts[1]
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2]
  return 0
}

function resolveStage2VideoDuration(resource) {
  const rawContent = resource?.content
  const content = typeof rawContent === 'object'
    ? rawContent
    : (() => {
        try { return JSON.parse(rawContent || '{}') } catch { return {} }
      })()
  const duration = [
    resource?.durationSeconds,
    resource?.duration,
    resource?.metadata?.durationSeconds,
    resource?.metadata?.duration,
    content?.durationSeconds,
    content?.duration
  ].map(parseVideoDuration).find(value => value > 0)
  // B站 iframe 的默认时长不能用 180 秒代替，否则自定义进度条会明显偏离播放器。
  return duration > 0 ? duration : (bilibiliPlayerUrl.value ? 0 : 180)
}

function stage2VideoProgressStorageKey() {
  const resourceId = res.value?.resourceId || route.params.id
  if (!resourceId || !userStore.userId) return ''
  return `stage2_video_progress_${userStore.userId}_${userStore.currentSubject || 'all'}_${resourceId}`
}

function saveStage2VideoProgress() {
  const key = stage2VideoProgressStorageKey()
  if (!key || !stage2VideoElapsed.value) return
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '{}')
    localStorage.setItem(key, JSON.stringify({
      ...saved,
      elapsed: stage2VideoElapsed.value,
      watchedElapsed: stage2VideoWatchedElapsed.value,
      duration: stage2VideoDuration.value,
      bilibiliWatchConfirmed: bilibiliVideoWatchConfirmed.value,
      updatedAt: Date.now()
    }))
  } catch {
    // 浏览器禁用本地存储时，仍保留当前页面内的进度。
  }
}

function restoreStage2VideoProgress({ restorePosition = true } = {}) {
  const key = stage2VideoProgressStorageKey()
  if (!key) return
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '{}')
    bilibiliVideoWatchConfirmed.value = saved.bilibiliWatchConfirmed === true
    // B站 iframe 不会恢复到本地保存的播放位置，旧的估算值不能继续作为当前进度。
    if (!restorePosition) return
    const elapsed = Number(saved.elapsed)
    const watchedElapsed = Number(saved.watchedElapsed)
    const duration = Number(saved.duration)
    if (Number.isFinite(duration) && duration > 0) {
      stage2VideoDuration.value = duration
    }
    if (Number.isFinite(elapsed) && elapsed > 0) {
      stage2VideoElapsed.value = Math.min(elapsed, stage2VideoDuration.value || elapsed)
    }
    stage2VideoWatchedElapsed.value = Math.min(
      stage2VideoDuration.value || Number.POSITIVE_INFINITY,
      Number.isFinite(watchedElapsed) && watchedElapsed > 0 ? watchedElapsed : stage2VideoElapsed.value
    )
  } catch {
    // 忽略损坏的本地记录，从当前视频重新统计。
  }
}

async function loadBilibiliVideoMetadata() {
  const bvid = externalVideoUrl.value.match(/(?:video\/|bvid=)(BV[0-9A-Za-z]+)/i)?.[1]
  if (!bvid) return
  let duration = 0
  try {
    const response = await fetch(`https://api.bilibili.com/x/web-interface/view?bvid=${encodeURIComponent(bvid)}`)
    if (response.ok) {
      const payload = await response.json()
      duration = parseVideoDuration(payload?.data?.duration)
    }
  } catch {
    // 浏览器跨域限制时使用下面的 JSONP 兜底。
  }
  if (!duration) {
    duration = await loadBilibiliVideoDurationJsonp(bvid)
  }
  if (duration > 0) {
    stage2VideoDuration.value = duration
  }
}

function loadBilibiliVideoDurationJsonp(bvid) {
  return new Promise(resolve => {
    const callbackName = `__k12BilibiliDuration_${Date.now()}_${Math.random().toString(36).slice(2)}`
    const script = document.createElement('script')
    const cleanup = () => {
      window.clearTimeout(timer)
      delete window[callbackName]
      script.remove()
    }
    const timer = window.setTimeout(() => {
      cleanup()
      resolve(0)
    }, 8000)
    window[callbackName] = payload => {
      const duration = parseVideoDuration(payload?.data?.duration)
      cleanup()
      resolve(duration)
    }
    script.onerror = () => {
      cleanup()
      resolve(0)
    }
    script.src = `https://api.bilibili.com/x/web-interface/view?bvid=${encodeURIComponent(bvid)}&jsonp=jsonp&callback=${callbackName}`
    document.head.appendChild(script)
  })
}

function handleBilibiliPlayerLoad() {
  // B 站 iframe 的加载和获得焦点都不代表视频正在播放。
}

function handleBilibiliMessage(event) {
  if (!bilibiliPlayerUrl.value || !stage2VideoRequiresWatch.value) return
  if (!String(event.origin || '').includes('bilibili.com')) return
  let data = event.data
  if (typeof data === 'string') {
    try { data = JSON.parse(data) } catch { return }
  }
  if (!data || typeof data !== 'object') return
  const type = String(data.type || data.event || data.cmd || '').toLowerCase()
  const payload = data.data && typeof data.data === 'object' ? data.data : data
  if (/pause|stop/.test(type)) {
    stage2VideoPlaying.value = false
    return
  }
  if (/play|playing|start/.test(type)) {
    stage2VideoStarted.value = true
    stage2VideoPlaying.value = true
  }
  // B站消息有时使用 "00:04" / "39:44" 字符串，不能用 Number() 解析。
  const current = parseVideoDuration(payload.currentTime ?? payload.current ?? payload.position ?? payload.time)
  const duration = parseVideoDuration(payload.duration ?? payload.totalDuration ?? payload.videoDuration)
  if (duration > 0) stage2VideoDuration.value = duration
  if (Number.isFinite(current) && current >= 0) {
    stage2VideoStarted.value = true
    stage2VideoElapsed.value = Math.min(stage2VideoDuration.value || current, current)
    stage2VideoWatchedElapsed.value = Math.max(stage2VideoWatchedElapsed.value, current)
    saveStage2VideoProgress()
  }
}

function resetStage2VideoProgress() {
  stage2VideoDuration.value = 0
  stage2VideoElapsed.value = 0
  stage2VideoWatchedElapsed.value = 0
  stage2VideoStarted.value = false
  stage2VideoPlaying.value = false
  bilibiliVideoWatchConfirmed.value = false
}

function handleStage2VideoMetadata(event) {
  if (userStore.stage !== 2 || !isVideo.value) return
  const duration = Number(event?.target?.duration)
  if (Number.isFinite(duration) && duration > 0) stage2VideoDuration.value = duration
  const video = event?.target
  if (video && stage2VideoElapsed.value > 0 && Number(video.currentTime || 0) < 0.5) {
    video.currentTime = Math.min(stage2VideoElapsed.value, stage2VideoDuration.value || stage2VideoElapsed.value)
  }
}

function handleStage2VideoPlay() {
  stage2VideoStarted.value = true
  stage2VideoPlaying.value = true
}

function handleStage2VideoPause() {
  stage2VideoPlaying.value = false
  saveStage2VideoProgress()
}

function handleStage2VideoTimeUpdate(event) {
  if (userStore.stage !== 2 || !isVideo.value) return
  const current = Math.max(0, Number(event?.target?.currentTime || 0))
  const duration = Number(event?.target?.duration)
  if (Number.isFinite(duration) && duration > 0) stage2VideoDuration.value = duration
  // 进度条始终显示播放器当前时间，不能用累计观看时长替代。
  stage2VideoElapsed.value = current
  if (current <= stage2VideoWatchedElapsed.value + 0.5 || stage2VideoCanPractice.value) {
    stage2VideoWatchedElapsed.value = Math.max(stage2VideoWatchedElapsed.value, current)
  }
  stage2VideoStarted.value = true
  saveStage2VideoProgress()
}

function handleStage2VideoSeeking(event) {
  if (!stage2VideoRequiresWatch.value || stage2VideoCanPractice.value) return
  const video = event?.target
  if (!video) return
  if (Number(video.currentTime || 0) <= stage2VideoWatchedElapsed.value + 0.5) return
  video.currentTime = stage2VideoWatchedElapsed.value
  ElMessage.warning('视频学习完成三分之二前不能拖动进度条。')
}

function handleStage2VideoEnded(event) {
  if (userStore.stage !== 2 || !isVideo.value) return
  const duration = Number(event?.target?.duration || stage2VideoDuration.value)
  if (Number.isFinite(duration) && duration > 0) {
    stage2VideoDuration.value = duration
    stage2VideoElapsed.value = duration
    stage2VideoWatchedElapsed.value = duration
    stage2VideoPlaying.value = false
    saveStage2VideoProgress()
  }
}

function parseMindmap(markdown) {
  const lines = String(markdown || '').split(/\r?\n/).filter(line => line.trim())
  const titleLine = lines.find(line => /^#\s+/.test(line.trim()))
  const root = { name: titleLine?.replace(/^#\s+/, '').trim() || res.value?.topic || '章节知识导图', children: [] }
  const stack = [{ level: 0, node: root }]
  for (const line of lines) {
    if (/^#\s+/.test(line.trim())) continue
    const match = line.match(/^(\s*)[-*+]\s+(.+)$/)
    if (!match) continue
    const level = Math.floor(match[1].replace(/\t/g, '  ').length / 2) + 1
    const node = { name: match[2].replace(/\*\*/g, '').trim(), children: [] }
    while (stack.length && stack[stack.length - 1].level >= level) stack.pop()
    const parent = stack[stack.length - 1]?.node || root
    parent.children.push(node)
    stack.push({ level, node })
  }
  return root
}

async function renderMindmap() {
  if (!isMindmap.value) return
  await nextTick()
  await new Promise(resolve => requestAnimationFrame(resolve))
  if (!mindmapRef.value) return
  mindmapChart?.dispose()
  mindmapChart = echarts.init(mindmapRef.value)
  mindmapChart.setOption({
    tooltip: { trigger: 'item', formatter: params => params.name },
    series: [{
      type: 'tree', data: [parseMindmap(docContent.value)], top: '4%', left: '14%', bottom: '4%', right: '12%',
      symbol: 'roundRect', symbolSize: [13, 9], roam: true, expandAndCollapse: true,
      initialTreeDepth: -1, orient: 'LR',
      lineStyle: { color: '#79b9e8', width: 1.6, curveness: 0.5 },
      itemStyle: { color: '#2c91d5', borderColor: '#fff', borderWidth: 2 },
      label: { position: 'left', verticalAlign: 'middle', align: 'right', color: '#214b6c', fontSize: 12, backgroundColor: 'rgba(255,255,255,.88)', borderColor: '#b8daf1', borderWidth: 1, borderRadius: 4, padding: [5, 8], formatter: params => params.name.length > 14 ? `${params.name.slice(0, 14)}…` : params.name },
      leaves: { label: { position: 'right', align: 'left', formatter: params => params.name.length > 16 ? `${params.name.slice(0, 16)}…` : params.name } },
      emphasis: { focus: 'descendant' }, animationDuration: 450, animationDurationUpdate: 650
    }]
  })
  mindmapChart.resize()
}

function resizeMindmap() { mindmapChart?.resize() }

function routeFor(item) {
  if (['video', 'animation'].includes(item.type)) return `/resources/video/${item.resourceId}`
  if (item.type === 'mindmap') return `/resources/mindmap/${item.resourceId}`
  return `/resources/doc/${item.resourceId}`
}

function openRelated(item) {
  router.push(routeFor(item))
}

function goQuiz() {
  if (stage2VideoRequiresWatch.value && !stage2VideoCanPractice.value) {
    ElMessage.warning('请先观看视频总时长的三分之二，再进入练习。')
    return
  }
  router.push({ path: '/quiz', query: { topic: res.value?.topic || res.value?.title, auto: 1 } })
}

function goEvaluation() {
  router.push({ path: '/evaluation', query: { mode: 'overall' } })
}

function goPath() {
  router.push('/path')
}

function downloadResource() {
  if (!downloadUrl.value) return
  window.open(downloadUrl.value, '_blank')
}

function persistBilibiliWatchConfirmation() {
  const key = stage2VideoProgressStorageKey()
  if (!key) return
  try {
    const saved = JSON.parse(localStorage.getItem(key) || '{}')
    localStorage.setItem(key, JSON.stringify({
      ...saved,
      bilibiliWatchConfirmed: true,
      updatedAt: Date.now()
    }))
  } catch {
    // 本地存储不可用时仍保留当前页面内的确认状态。
  }
}

async function confirmBilibiliVideoWatched() {
  if (!bilibiliPlayerUrl.value || !stage2VideoRequiresWatch.value) return
  bilibiliVideoWatchConfirmed.value = true
  persistBilibiliWatchConfirmation()
  await completeJuniorResource()
}

async function completeJuniorResource() {
  if (!juniorPlanStep.value) return
  if (stage2VideoRequiresWatch.value && !stage2VideoCanPractice.value) {
    ElMessage.warning('请先观看视频总时长的三分之二，再进入练习。')
    return
  }
  const step = await markJuniorResourceLearned(userStore, juniorPlanStep.value.stepId)
  if (!step) return
  ElMessage.success('资源学习已完成，开始配套练习')
  if (userStore.stage === 2) {
    router.push({
      path: '/quiz',
      query: { topic: step.topic || step.title, auto: 1, planStep: step.stepId }
    })
    return
  }
  router.push(getPracticeRouteForStep(step))
}

async function completeWorkflowResource() {
  if (!workflowResourceKey.value || !res.value) return
  const state = await markJuniorProgress({
    userId: userStore.userId,
    stage: userStore.stage,
    subject: userStore.currentSubject,
    kind: res.value.type,
    resourceKey: workflowResourceKey.value
  })
  const current = (state?.resources || []).find(item => item.resourceKey === workflowResourceKey.value)
  const practice = (state?.resources || []).find(item =>
    item.pathNodeId && item.pathNodeId === current?.pathNodeId &&
    !item.completed && ['quiz', 'code'].includes(item.kind)
  )
  if (practice) {
    router.push({ path: '/quiz', query: { resourceKey: practice.resourceKey, type: practice.kind } })
    return
  }
  ElMessage.success('资源学习已完成，路径进度已同步')
  router.push('/resources')
}

async function load() {
  loading.value = true
  pptTextObserver?.disconnect()
  pptTextObserver = null
  stopAnimation()
  animationStepIdx.value = 0
  mediaVisible.value = false
  videoPlaybackFailed.value = false
  resetStage2VideoProgress()
  pptLoading.value = false
  pptError.value = ''
  pptRenderSucceeded.value = false
  nativeVideoRef.value?.pause?.()
  mindmapChart?.dispose()
  mindmapChart = null
  slideIdx.value = 0
  juniorPlan.value = getJuniorLearningPlan(userStore)
  try {
    res.value = await getResourceDetail(route.params.id)
    if (userStore.stage === 2 && res.value?.type === 'video') {
      stage2VideoDuration.value = resolveStage2VideoDuration(res.value)
      // iframe 每次从 0 秒开始播放，不能把 localStorage 中的累计观看值当成当前播放位置。
      restoreStage2VideoProgress({ restorePosition: !bilibiliPlayerUrl.value })
      if (bilibiliPlayerUrl.value) loadBilibiliVideoMetadata()
    }
    pptLoading.value = res.value?.type === 'ppt' && !!(res.value?.url || res.value?.fileUrl)
    if (res.value?.type === 'ppt' && !pptLoading.value) {
      pptError.value = '该资源没有真实的 PPTX 文件，未使用 JSON 代替。请重新生成 PPT 资源。'
    }
    readerMode.value = isPptFile.value ? 'ppt' : 'slide'
    mediaVisible.value = true
    await renderMindmap()
    await loadRelated()
  } finally {
    loading.value = false
  }
}

async function loadRelated() {
  if (!res.value) return
  relatedLoading.value = true
  try {
    const data = await listResources({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: res.value.subject || userStore.currentSubject
    })
    relatedList.value = (data || [])
      .filter(item => item.resourceId !== res.value.resourceId && !['quiz', 'code'].includes(item.type))
      .slice(0, 5)
  } catch {
    relatedList.value = []
  } finally {
    relatedLoading.value = false
  }
}

watch(() => route.params.id, () => load())
onMounted(() => {
  window.addEventListener('resize', resizeMindmap)
  window.addEventListener('message', handleBilibiliMessage)
  load()
})
onBeforeUnmount(() => {
  pptTextObserver?.disconnect()
  pptTextObserver = null
  stopAnimation()
  mediaVisible.value = false
  videoPlaybackFailed.value = false
  window.removeEventListener('message', handleBilibiliMessage)
  nativeVideoRef.value?.pause?.()
  if (nativeVideoRef.value) {
    nativeVideoRef.value.removeAttribute('src')
    nativeVideoRef.value.load?.()
  }
  mindmapChart?.dispose()
  window.removeEventListener('resize', resizeMindmap)
})
</script>

<style scoped lang="scss">
.resource-detail-page {
  max-width: 1480px;
  margin: 0 auto;
  padding: 0 18px 34px;
}

.detail-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 18px;
  padding: 18px 20px;
  margin-bottom: 16px;
}

.junior-task-banner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  margin: 0 0 16px;
  padding: 16px 18px;
  border-radius: 18px;
  border: 1px solid rgba(79,107,237,.22);
  background: linear-gradient(135deg, rgba(255,255,255,.96), rgba(238,244,255,.96));
  box-shadow: 0 10px 24px rgba(79, 107, 237, 0.12);
}

.junior-task-banner span {
  color: var(--primary);
  font-size: 12px;
  font-weight: 900;
}

.junior-task-banner h2 {
  margin: 5px 0;
  color: var(--text-main);
  font-size: 20px;
}

.junior-task-banner p {
  margin: 0;
  color: var(--text-sub);
  line-height: 1.6;
}

.breadcrumb {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--senior-text-sub);
  font-size: 12px;
}

.breadcrumb button {
  border: none;
  background: transparent;
  color: var(--senior-primary);
  cursor: pointer;
  font-weight: 800;
}

.detail-title {
  margin: 8px 0 4px;
  font-size: 24px;
  font-weight: 900;
}

.detail-sub {
  margin: 0;
  color: var(--senior-text-sub);
}

.header-actions {
  display: flex;
  gap: 10px;
  flex-shrink: 0;
}

.detail-layout {
  display: grid;
  grid-template-columns: 250px minmax(0, 1fr) 280px;
  gap: 16px;
  align-items: start;
}

.detail-layout.mindmap-detail-layout {
  grid-template-columns: 230px minmax(0, 1fr);
}

.mindmap-detail-layout .info-card {
  position: static;
  grid-column: 1 / -1;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.mindmap-detail-layout .info-card > .card-header {
  grid-column: 1 / -1;
  margin-bottom: 0;
}

.mindmap-detail-layout .ai-box,
.mindmap-detail-layout .related-box {
  margin-top: 0;
}

.side-card,
.reader-card {
  padding: 16px;
}

.outline-card,
.info-card {
  position: sticky;
  top: 12px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.card-header h3 {
  margin: 0;
  color: var(--senior-text-main);
  font-size: 15px;
}

.card-header span {
  color: var(--senior-text-sub);
  font-size: 12px;
}

.outline-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 620px;
  overflow-y: auto;
}

.outline-item,
.related-item,
.ai-box button {
  width: 100%;
  border: 1px solid rgba(80,125,180,0.18);
  background: rgba(255,255,255,0.30);
  border-radius: 10px;
  color: var(--senior-text-main);
  cursor: pointer;
  transition: all .18s ease;
}

.outline-item {
  display: grid;
  grid-template-columns: 34px 1fr;
  gap: 8px;
  text-align: left;
  padding: 9px 10px;
}

.outline-item span {
  color: var(--senior-primary);
  font-weight: 900;
}

.outline-item strong {
  font-size: 12px;
  line-height: 1.5;
}

.outline-item:hover,
.outline-item.active,
.related-item:hover,
.ai-box button:hover {
  border-color: var(--senior-border-glow);
  box-shadow: 0 8px 20px rgba(22,137,255,0.12);
  transform: translateY(-1px);
}

.reader-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
}

.reader-tabs {
  display: flex;
  gap: 8px;
}

.reader-tabs button,
.slide-actions button {
  border: 1px solid rgba(22,137,255,0.26);
  background: rgba(219,239,255,0.30);
  color: #176aa8;
  border-radius: 9px;
  padding: 7px 12px;
  cursor: pointer;
  font-weight: 800;
}

.reader-tabs button.active {
  border-color: rgba(22,137,255,0.58);
  background: rgba(201,231,255,0.30);
}

.slide-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--senior-text-sub);
  font-weight: 800;
}

.ppt-file-reader {
  overflow: hidden;
  border: 1px solid rgba(80,125,180,0.18);
  border-radius: 14px;
  background: #fff;
}

.ppt-file-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 44px;
  padding: 8px 14px;
  color: #285b82;
  background: linear-gradient(90deg, rgba(22,137,255,0.10), rgba(79,70,229,0.06));
  border-bottom: 1px solid rgba(80,125,180,0.18);
}

.ppt-file-name {
  display: flex;
  align-items: center;
  min-width: 0;
  gap: 7px;
  font-size: 12px;
}

.ppt-file-name strong {
  max-width: 420px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ppt-file-name > span:last-child,
.ppt-file-hint {
  color: #7892a6;
  font-size: 10px;
}

.ppt-file-icon {
  font-size: 18px;
}

.ppt-file-stage {
  position: relative;
  height: min(72vh, 760px);
  min-height: 560px;
  overflow: hidden;
  background: #f4f7fb;
}

.ppt-file-viewer {
  width: 100%;
  height: 100%;
  overflow-x: hidden;
  overflow-y: auto;
}

.ppt-file-viewer :deep(> *) {
  width: 100% !important;
  min-height: 100%;
}

/* vue-office 的幻灯片会按阅读区宽度缩放；仅最外层负责纵向翻页。 */
.ppt-file-viewer :deep(.vue-office-pptx-main),
.ppt-file-viewer :deep(.pptx-preview-wrapper) {
  width: 100% !important;
  max-width: 100% !important;
  overflow-x: hidden !important;
}

.ppt-file-viewer :deep(.pptx-preview-slide-wrapper) {
  max-width: 100% !important;
}

.ppt-file-loading,
.ppt-file-error {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  padding: 24px;
  color: #52728a;
  background: rgba(244,247,251,.86);
  font-size: 12px;
  pointer-events: none;
}

.ppt-file-error {
  color: #b44756;
}

.slide-frame {
  min-height: 500px;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  border-radius: 14px;
  border: 1px solid rgba(80,125,180,0.18);
  background: rgba(255,255,255,0.30);
  display: flex;
  flex-direction: column;
}

.slide-title-band {
  display: grid;
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: 12px;
  padding: 18px 24px;
  background: linear-gradient(135deg, rgba(22,137,255,0.16), rgba(79,70,229,0.08));
  border-bottom: 1px solid rgba(80,125,180,0.16);
}

.slide-title-deco {
  width: 4px;
  height: 28px;
  border-radius: 4px;
  background: var(--senior-gradient-primary);
}

.slide-title-band h2 {
  margin: 0;
  color: var(--senior-text-main);
  font-size: 21px;
}

.slide-title-counter {
  color: var(--senior-primary);
  font-weight: 900;
}

.slide-body {
  flex: 1;
  padding: 26px 34px;
  overflow-y: auto;
}

.slide-body li {
  margin: 12px 0;
  line-height: 1.9;
  color: var(--senior-text-main);
  font-weight: 650;
}

.slide-footer {
  display: flex;
  justify-content: space-between;
  padding: 12px 24px;
  color: var(--senior-text-sub);
  border-top: 1px solid rgba(80,125,180,0.14);
  font-size: 12px;
}

.reader-markdown {
  min-height: 520px;
  padding: 24px 28px;
  border-radius: 14px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
}

.video-hero {
  min-height: 180px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 28px;
  background: linear-gradient(135deg, rgba(22,137,255,0.18), rgba(79,70,229,0.10)), rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
}

.video-player-shell {
  width: 100%;
  aspect-ratio: 16 / 9;
  position: relative;
  overflow: hidden;
  border: 1px solid rgba(80,125,180,.24);
  border-radius: 8px;
  background: #0b1724;
  box-shadow: 0 14px 34px rgba(25,73,110,.16);
}

.video-player {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
  object-fit: contain;
  background: #000;
}

.stage2-video-seek-lock {
  position: absolute;
  right: 170px;
  bottom: 0;
  left: 74px;
  z-index: 3;
  height: 24px;
  cursor: not-allowed;
  background: transparent;
}

.stage2-watch-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  margin-top: 10px;
}

.animation-video-shell {
  background: #e7f4fc;
}

.animation-video-meta {
  padding-inline: 4px;
}

.video-unavailable {
  display: flex;
  height: 100%;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #dcecff;
  text-align: center;
}

.video-unavailable h2 { margin: 18px 0 5px; font-size: 18px; }
.video-unavailable p { margin: 0; color: #9bb5cc; }

.video-meta-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 2px;
  border-bottom: 1px solid rgba(80,125,180,.15);
}

.video-meta-bar strong,
.video-meta-bar span { display: block; }
.video-meta-bar strong { color: var(--senior-text-main); font-size: 15px; }
.video-meta-bar span { margin-top: 4px; color: var(--senior-text-sub); font-size: 12px; }

.video-notes { margin-top: 14px; }
.video-notes h3 { margin: 0 0 10px; color: var(--senior-text-main); font-size: 15px; }
.video-notes ol { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; margin: 0; padding: 0; list-style: none; }
.video-notes li { padding: 11px 13px; border-left: 3px solid #318bd3; background: rgba(255,255,255,.44); }
.video-notes li strong,
.video-notes li span { display: block; }
.video-notes li strong { color: #285b82; font-size: 12px; }
.video-notes li span { margin-top: 4px; color: #66849a; font-size: 11px; line-height: 1.55; }

.animation-reader {
  min-width: 0;
}

.animation-stage {
  overflow: hidden;
  border: 1px solid rgba(60, 133, 206, .28);
  border-radius: 8px;
  background: rgba(247, 252, 255, .62);
  box-shadow: 0 16px 38px rgba(34, 102, 166, .12);
}

.animation-stage-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 17px 20px;
  border-bottom: 1px solid rgba(80, 125, 180, .18);
  background: rgba(230, 244, 255, .66);
}

.animation-stage-head span {
  color: #1689ff;
  font-size: 11px;
  font-weight: 800;
}

.animation-stage-head h2 {
  margin: 4px 0 0;
  color: var(--senior-text-main);
  font-size: 18px;
}

.animation-stage-head strong {
  flex: 0 0 auto;
  color: #276eaa;
  font-size: 13px;
}

.animation-canvas {
  position: relative;
  min-height: 330px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 28px;
  overflow: hidden;
  padding: 38px 32px;
  background-color: rgba(221, 240, 255, .42);
  background-image: radial-gradient(rgba(42, 134, 213, .15) 1px, transparent 1px);
  background-size: 22px 22px;
}

.motion-rings {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.motion-rings i {
  position: absolute;
  border: 1px solid rgba(46, 137, 214, .16);
  border-radius: 50%;
}

.motion-rings i:nth-child(1) { width: 240px; height: 240px; left: -92px; top: -82px; }
.motion-rings i:nth-child(2) { width: 320px; height: 320px; right: -160px; bottom: -210px; }
.motion-rings i:nth-child(3) { width: 90px; height: 90px; right: 12%; top: 14%; }

.animation-stage.playing .motion-rings i:nth-child(1) { animation: ring-turn 8s linear infinite; }
.animation-stage.playing .motion-rings i:nth-child(2) { animation: ring-turn 11s linear infinite reverse; }
.animation-stage.playing .motion-rings i:nth-child(3) { animation: ring-pulse 2.1s ease-in-out infinite; }

.demo-nodes {
  position: relative;
  z-index: 1;
  width: min(100%, 650px);
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(44px, 1fr));
  align-items: center;
  gap: 7px;
}

.demo-nodes span {
  min-width: 0;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(40, 124, 196, .34);
  border-radius: 6px;
  background: rgba(255, 255, 255, .78);
  color: #2a648f;
  font-size: 12px;
  font-weight: 800;
  transition: transform .45s ease, opacity .45s ease, background .45s ease, box-shadow .45s ease;
  transition-delay: var(--node-delay);
}

.demo-nodes span.passed {
  opacity: .28;
  transform: scale(.88);
}

.demo-nodes span.active {
  color: #fff;
  border-color: #1689ff;
  background: linear-gradient(135deg, #1689ff, #4659ef);
  box-shadow: 0 0 0 6px rgba(22, 137, 255, .12), 0 10px 24px rgba(22, 106, 196, .25);
  transform: translateY(-6px) scale(1.06);
}

.animation-stage.playing .demo-nodes span.active {
  animation: active-node 1.25s ease-in-out infinite;
}

.scene-copy {
  position: relative;
  z-index: 1;
  width: min(100%, 680px);
  text-align: center;
}

.scene-badge {
  display: inline-flex;
  padding: 4px 10px;
  border: 1px solid rgba(22, 137, 255, .28);
  border-radius: 4px;
  background: rgba(255, 255, 255, .72);
  color: #1689ff;
  font-size: 11px;
  font-weight: 800;
}

.scene-copy p {
  margin: 10px 0 0;
  color: #214b6c;
  font-size: 14px;
  font-weight: 650;
  line-height: 1.8;
}

.animation-narration {
  display: grid;
  grid-template-columns: auto 1fr;
  align-items: start;
  gap: 12px;
  min-height: 88px;
  padding: 16px 20px 10px;
}

.narration-mark {
  margin-top: 2px;
  padding: 3px 7px;
  border-radius: 4px;
  color: #fff;
  background: #1689ff;
  font-size: 10px;
  font-weight: 800;
}

.animation-narration p {
  margin: 0;
  color: #41647d;
  font-size: 13px;
  line-height: 1.75;
}

.animation-progress {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(18px, 1fr));
  gap: 5px;
  padding: 4px 20px 10px;
}

.animation-progress button {
  height: 4px;
  border: 0;
  border-radius: 2px;
  background: #c5d8e6;
  cursor: pointer;
}

.animation-progress button.done { background: #75baf0; }
.animation-progress button.active { background: #1689ff; box-shadow: 0 0 8px rgba(22, 137, 255, .48); }

.animation-controls {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  padding: 4px 20px 18px;
}

.animation-controls button {
  width: 38px;
  height: 38px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(22, 137, 255, .3);
  border-radius: 50%;
  color: #1680d4;
  background: rgba(255, 255, 255, .86);
  cursor: pointer;
}

.animation-controls button:disabled { opacity: .34; cursor: not-allowed; }
.animation-controls .animation-play-button {
  width: 50px;
  height: 50px;
  border: 0;
  color: #fff;
  background: linear-gradient(135deg, #1689ff, #4659ef);
  box-shadow: 0 9px 24px rgba(32, 108, 210, .26);
}

.animation-controls .el-icon { font-size: 18px; }
.animation-play-button .el-icon { font-size: 21px; }

.animation-concept {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 12px;
  margin: 12px 0 0;
  padding: 13px 16px;
  border-left: 3px solid #1689ff;
  background: rgba(255, 255, 255, .46);
  color: #54748b;
  font-size: 12px;
  line-height: 1.7;
}

.animation-concept strong { color: #176aa8; white-space: nowrap; }

.animation-scene-enter-active,
.animation-scene-leave-active { transition: opacity .35s ease, transform .35s ease; }
.animation-scene-enter-from { opacity: 0; transform: translateX(24px); }
.animation-scene-leave-to { opacity: 0; transform: translateX(-24px); }

@keyframes active-node {
  0%, 100% { transform: translateY(-6px) scale(1.06); }
  50% { transform: translateY(-10px) scale(1.09); }
}

@keyframes ring-turn {
  to { transform: rotate(360deg); }
}

@keyframes ring-pulse {
  0%, 100% { transform: scale(.9); opacity: .45; }
  50% { transform: scale(1.12); opacity: 1; }
}

.mindmap-reader { position: relative; }
.mindmap-canvas {
  width: 100%;
  height: min(70vh, 680px);
  min-height: 520px;
  border: 1px solid rgba(80,125,180,.2);
  border-radius: 8px;
  background-color: rgba(255,255,255,.56);
  background-image: radial-gradient(rgba(49,139,211,.17) 1px, transparent 1px);
  background-size: 18px 18px;
}
.mindmap-help { position: absolute; right: 12px; bottom: 10px; padding: 5px 8px; color: #66849a; background: rgba(255,255,255,.88); border: 1px solid #c4dff2; border-radius: 4px; font-size: 10px; }

.play-mark {
  width: 70px;
  height: 70px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: var(--senior-gradient-primary);
  box-shadow: 0 0 28px rgba(22,137,255,0.24);
}

.video-hero h2 {
  margin: 0 0 8px;
  color: var(--senior-text-main);
}

.video-hero p {
  margin: 0;
  color: var(--senior-text-sub);
}

.script-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 14px;
}

.script-item {
  padding: 16px 18px;
  border-radius: 12px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
}

.scene-no {
  color: var(--senior-primary);
  font-weight: 900;
  font-size: 12px;
}

.script-item h3 {
  margin: 6px 0;
  color: var(--senior-text-main);
}

.script-item p {
  margin: 0;
  color: var(--senior-text-sub);
  line-height: 1.8;
}

.info-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.info-row {
  padding: 10px;
  border-radius: 10px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.14);
}

.info-row span {
  display: block;
  color: var(--senior-text-sub);
  font-size: 12px;
  margin-bottom: 4px;
}

.info-row strong {
  color: var(--senior-text-main);
}

.ai-box,
.related-box {
  margin-top: 14px;
}

.box-title {
  color: var(--senior-text-main);
  font-weight: 900;
  margin-bottom: 9px;
}

.ai-box {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.ai-box button {
  padding: 10px 12px;
  text-align: left;
  font-weight: 800;
}

.related-box {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.related-item {
  display: grid;
  grid-template-columns: 30px 1fr;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
  text-align: left;
}

.related-item strong {
  font-size: 12px;
  line-height: 1.45;
}

.related-empty {
  color: var(--senior-text-sub);
  font-size: 13px;
  padding: 10px;
}

/* Junior resource details use the same projected-screen language as the
 * tutoring page.  This stays under the stage class so senior detail pages
 * keep their glass-card layout unchanged. */
.junior-resource-detail {
  max-width: min(1560px, calc(100vw - 28px));
  box-sizing: border-box;
  min-height: min(880px, calc(100vh - 170px));
  overflow: visible;
  padding: 56px 5.8% 44px;
  background: rgba(246, 255, 247, .18) url('@/assets/images/junior-projector-screen-frame.png') center / 100% 100% no-repeat;
  color: #243c59;
}

.junior-resource-detail .detail-header {
  box-sizing: border-box;
  position: relative;
  min-height: 0;
  margin: 0;
  padding: 0 2% 14px;
  overflow: visible;
  background: rgba(255, 255, 255, .20);
  border: 0;
  border-bottom: 1px solid rgba(119, 137, 151, .46);
  border-radius: 0;
  box-shadow: none;
}

.junior-resource-detail .detail-header::before {
  display: none;
}

.junior-resource-detail .detail-header > * {
  position: relative;
  z-index: 1;
}

.junior-resource-detail .detail-title,
.junior-resource-detail .breadcrumb button {
  color: #3e9b35;
}

.junior-resource-detail .detail-title {
  margin-top: 6px;
  font-size: 25px;
  background: none;
  -webkit-text-fill-color: currentColor;
}

.junior-resource-detail .detail-sub,
.junior-resource-detail .breadcrumb {
  color: #6f8297;
}

.junior-resource-detail .header-actions .el-button--primary {
  --el-button-bg-color: #57b537;
  --el-button-border-color: #57b537;
  --el-button-hover-bg-color: #4aa22e;
  --el-button-hover-border-color: #4aa22e;
}

.junior-resource-detail .junior-task-banner {
  position: relative;
  z-index: 2;
  margin: 0 7% 8px;
  padding: 9px 14px;
  border: 1px solid rgba(117, 183, 72, .32);
  border-radius: 0;
  background: rgba(247, 255, 247, .64);
  box-shadow: none;
}

.junior-resource-detail .junior-task-banner h2 { font-size: 15px; }
.junior-resource-detail .junior-task-banner p { font-size: 12px; }

.junior-resource-detail .detail-layout {
  box-sizing: border-box;
  position: relative;
  display: grid;
  grid-template-columns: minmax(185px, .92fr) minmax(440px, 2.05fr) minmax(185px, .92fr);
  gap: 0;
  align-items: stretch;
  min-height: 650px;
  height: auto;
  margin: 0;
  padding: 22px 0 0;
  overflow: visible;
  isolation: isolate;
}

.junior-resource-detail .detail-layout::before {
  display: none;
}

.junior-resource-detail .detail-layout::after {
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  z-index: -1;
  height: 1px;
  content: '';
  background: var(--border-color);
}

.junior-resource-detail .detail-layout.mindmap-detail-layout {
  grid-template-columns: minmax(185px, .92fr) minmax(440px, 2.05fr) minmax(185px, .92fr);
}

.junior-resource-detail .mindmap-detail-layout .info-card {
  display: block;
  grid-column: auto;
}

.junior-resource-detail .side-card,
.junior-resource-detail .reader-card {
  min-width: 0;
  min-height: 0;
  padding: 24px 22px 10px;
  overflow: visible;
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

.junior-resource-detail .outline-card,
.junior-resource-detail .info-card {
  position: static;
}

.junior-resource-detail .outline-card {
  border-right: 1px solid var(--border-color);
}

.junior-resource-detail .info-card {
  border-left: 1px solid var(--border-color);
}

.junior-resource-detail .reader-card {
  display: flex;
  flex-direction: column;
  padding-right: 26px;
  padding-left: 26px;
}

.junior-resource-detail .card-header {
  min-height: 28px;
  margin: 0 0 9px;
}

.junior-resource-detail .card-header h3,
.junior-resource-detail .junior-resource-summary h3,
.junior-resource-detail .box-title {
  color: #2b435e;
  font-size: 17px;
}

.junior-resource-detail .junior-resource-summary {
  margin-bottom: 18px;
}

.junior-resource-detail .junior-resource-summary h3 {
  margin: 0 0 11px;
}

.junior-resource-detail .junior-summary-row {
  display: grid;
  gap: 3px;
  padding: 8px 0;
  border-bottom: 1px solid rgba(119, 137, 151, .30);
}

.junior-resource-detail .junior-summary-row span {
  color: #788b9b;
  font-size: 11px;
}

.junior-resource-detail .junior-summary-row strong {
  overflow: hidden;
  color: #30445d;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.junior-resource-detail .outline-list {
  gap: 5px;
  max-height: none;
  overflow: visible;
}

.junior-resource-detail .outline-item {
  grid-template-columns: 25px minmax(0, 1fr);
  gap: 5px;
  min-height: 34px;
  padding: 6px 7px;
  border: 0;
  border-bottom: 1px solid rgba(119, 137, 151, .26);
  border-radius: 0;
  background: transparent;
}

.junior-resource-detail .outline-item strong {
  display: -webkit-box;
  overflow: hidden;
  font-size: 11px;
  line-height: 1.35;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.junior-resource-detail .outline-item:hover,
.junior-resource-detail .outline-item.active {
  color: #317c3c;
  background: rgba(216, 248, 197, .32);
  box-shadow: none;
  transform: none;
}

.junior-resource-detail .reader-toolbar {
  display: none;
}

.junior-resource-detail .reader-tabs button,
.junior-resource-detail .slide-actions button {
  border-color: rgba(80, 166, 98, .36);
  border-radius: 5px;
  color: #287d45;
  background: rgba(242, 255, 242, .62);
}

.junior-resource-detail .reader-tabs button.active {
  color: #fff;
  border-color: #58ac4a;
  background: #58ac4a;
}

.junior-resource-detail .video-reader,
.junior-resource-detail .animation-reader,
.junior-resource-detail .mindmap-reader,
.junior-resource-detail .ppt-file-reader,
.junior-resource-detail .slide-deck,
.junior-resource-detail .markdown-reader {
  min-height: 0;
  overflow: visible;
}

.junior-resource-detail .video-player-shell {
  max-height: none;
  box-shadow: none;
}

.junior-resource-detail .ppt-file-reader,
.junior-resource-detail .slide-frame,
.junior-resource-detail .reader-markdown,
.junior-resource-detail .animation-stage {
  border-color: var(--border-color);
  border-radius: 4px;
  box-shadow: none;
}

.junior-resource-detail .ppt-file-stage {
  height: min(70vh, 760px);
  min-height: 560px;
}

.junior-resource-detail .ppt-file-viewer { overflow-x:hidden; overflow-y:auto; }

.junior-resource-detail .slide-frame { min-height: 500px; height: auto; }
.junior-resource-detail .slide-body { overflow: visible; padding: 17px 22px; }
.junior-resource-detail .slide-body li { margin: 7px 0; line-height: 1.65; }
.junior-resource-detail .reader-markdown { min-height: 520px; height: auto; overflow: visible; padding: 17px 20px; }

.junior-resource-detail .mindmap-reader { display: flex; flex-direction: column; }
.junior-resource-detail .mindmap-canvas { min-height: 560px; height: 560px; }
.junior-resource-detail .mindmap-help { display: none; }

.junior-resource-detail .info-list,
.junior-resource-detail .ai-box .box-title { display: none; }
.junior-resource-detail .ai-box,
.junior-resource-detail .related-box { margin-top: 0; }
.junior-resource-detail .related-box { margin-top: 22px; }
.junior-resource-detail .ai-box button,
.junior-resource-detail .related-item {
  padding: 7px 5px;
  border: 0;
  border-bottom: 1px solid rgba(119, 137, 151, .30);
  border-radius: 0;
  background: transparent;
  box-shadow: none;
}

.junior-resource-detail .ai-box button { color: #2e7440; font-size: 12px; }
.junior-resource-detail .related-item strong {
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.junior-resource-detail .related-item {
  display: block;
}

/* High-school details use one FrostGlassCard frame, matching the tutoring
 * page. All inner regions are transparent so the subject border remains the
 * only large frame. */
.senior-resource-detail {
  box-sizing: border-box;
  width: min(1480px, calc(100vw - 40px));
  min-height: max(760px, calc(100vh - 126px));
  margin: 0 auto;
  padding: 22px 30px 24px;
  overflow: visible;
  color: var(--senior-text-main);
}

.senior-resource-detail > .detail-header {
  min-height: 0;
  margin: 0;
  padding: 12px 0 18px;
  border-bottom: 1px solid var(--senior-border-soft);
  background: transparent;
  border: 0;
  box-shadow: none;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

.senior-resource-detail > .detail-header::before {
  display: none;
}

.senior-resource-detail .detail-title {
  margin: 7px 0 4px;
  color: var(--senior-primary);
  background: none;
  -webkit-text-fill-color: currentColor;
}

.senior-resource-detail .breadcrumb,
.senior-resource-detail .detail-title,
.senior-resource-detail .detail-sub {
  padding-left: 0;
}

.senior-resource-detail .detail-layout {
  grid-template-columns: minmax(220px, .82fr) minmax(420px, 1.8fr) minmax(220px, .82fr);
  gap: 0;
  min-height: 650px;
  height: auto;
  margin: 0;
  padding: 20px 0 0;
  overflow: visible;
}

.senior-resource-detail .detail-layout::after {
  top: 0;
  right: 0;
  left: 0;
  height: 1px;
  background: var(--senior-border-soft);
}

.senior-resource-detail .detail-layout.mindmap-detail-layout {
  grid-template-columns: minmax(220px, .82fr) minmax(420px, 1.8fr) minmax(220px, .82fr);
}

.senior-resource-detail .mindmap-detail-layout .info-card {
  display: block;
  grid-column: auto;
}

.senior-resource-detail .mindmap-detail-layout .info-card > .card-header {
  display: flex;
  margin-bottom: 12px;
}

.senior-resource-detail .side-card,
.senior-resource-detail .reader-card {
  min-width: 0;
  min-height: 0;
  padding: 12px 20px 0;
  overflow: visible;
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

.senior-resource-detail .outline-card {
  border-right: 1px solid var(--senior-border-soft);
}

.senior-resource-detail .info-card {
  position: static;
  border-left: 1px solid var(--senior-border-soft);
}

.senior-resource-detail .outline-list {
  max-height: none;
  overflow: visible;
}

.senior-resource-detail .outline-item,
.senior-resource-detail .related-item,
.senior-resource-detail .ai-box button,
.senior-resource-detail .info-row,
.senior-resource-detail .ppt-file-reader,
.senior-resource-detail .slide-frame,
.senior-resource-detail .reader-markdown,
.senior-resource-detail .animation-stage {
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
}

.senior-resource-detail .outline-item,
.senior-resource-detail .related-item,
.senior-resource-detail .ai-box button {
  border-bottom: 1px solid var(--senior-border-soft);
}

.senior-resource-detail .outline-item:hover,
.senior-resource-detail .outline-item.active,
.senior-resource-detail .related-item:hover,
.senior-resource-detail .ai-box button:hover {
  border-color: var(--senior-border-soft);
  background: rgba(255, 255, 255, .18);
  box-shadow: none;
  transform: none;
}

.senior-resource-detail .reader-card {
  display: flex;
  flex-direction: column;
}

.senior-resource-detail .reader-toolbar {
  flex: 0 0 auto;
  margin-bottom: 10px;
}

.senior-resource-detail .video-reader,
.senior-resource-detail .animation-reader,
.senior-resource-detail .mindmap-reader,
.senior-resource-detail .ppt-file-reader,
.senior-resource-detail .slide-deck,
.senior-resource-detail .markdown-reader {
  min-height: 0;
  overflow: visible;
}

.senior-resource-detail .video-player-shell {
  max-height: min(48vh, 450px);
}

.senior-resource-detail .ppt-file-stage {
  height: min(70vh, 760px);
  min-height: 560px;
}

.senior-resource-detail .ppt-file-viewer { overflow-x:hidden; overflow-y:auto; }

.senior-resource-detail .slide-frame {
  min-height: 500px;
  height: auto;
}

.senior-resource-detail .slide-body,
.senior-resource-detail .reader-markdown {
  overflow: visible;
}

.senior-resource-detail .mindmap-reader {
  display: flex;
  flex-direction: column;
  min-height: 650px;
}

.senior-resource-detail .mindmap-canvas {
  min-height: 700px;
  height: 700px;
  width: 100%;
}

.senior-resource-detail .mindmap-help {
  display: none;
}

.senior-resource-detail .senior-resource-summary {
  margin-bottom: 22px;
}

.senior-resource-detail .senior-resource-summary h3 {
  margin: 0 0 12px;
  color: var(--senior-text-main);
  font-size: 15px;
}

.senior-resource-detail .senior-summary-row {
  display: grid;
  gap: 4px;
  padding: 9px 0;
  border-bottom: 1px solid var(--senior-border-soft);
}

.senior-resource-detail .senior-summary-row span {
  color: var(--senior-text-sub);
  font-size: 12px;
}

.senior-resource-detail .senior-summary-row strong {
  color: var(--senior-text-main);
  font-size: 14px;
  line-height: 1.45;
}

.senior-resource-detail .related-item {
  display: block;
}

.senior-resource-detail .card-header h3,
.senior-resource-detail .senior-resource-summary h3,
.senior-resource-detail .box-title,
.senior-resource-detail .related-box > .box-title {
  font-size: 15px;
}

body.theme-stage4 .senior-resource-detail {
  background-color: rgba(255, 255, 255, .10);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

.senior-resource-detail::before {
  background: rgba(255, 255, 255, .10);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

.senior-resource-detail .related-box {
  margin-top: 30px;
}

.senior-resource-detail.mindmap-resource-detail {
  min-height: 940px;
}

.senior-resource-detail.mindmap-resource-detail .detail-layout {
  min-height: 820px;
}

.junior-resource-detail .related-item:hover,
.junior-resource-detail .ai-box button:hover {
  color: #23753a;
  background: rgba(216, 248, 197, .32);
  box-shadow: none;
  transform: none;
}

.junior-resource-detail :deep(.senior-glass::before) { display: none; }

.junior-resource-detail .detail-layout::after,
.junior-resource-detail .outline-card,
.junior-resource-detail .info-card,
.junior-resource-detail .junior-summary-row,
.junior-resource-detail .outline-item,
.junior-resource-detail .ai-box button,
.junior-resource-detail .related-item {
  border-color: var(--border-color);
}

.slide-fade-enter-active,
.slide-fade-leave-active {
  transition: opacity .22s ease, transform .22s ease;
}

.slide-fade-enter-from {
  opacity: 0;
  transform: translateY(8px);
}

.slide-fade-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

@media (max-width: 1180px) {
  .detail-layout {
    grid-template-columns: 1fr;
  }

  .outline-card,
  .info-card {
    position: static;
  }

  .mindmap-detail-layout .info-card {
    display: block;
  }

  .mindmap-detail-layout .ai-box,
  .mindmap-detail-layout .related-box {
    margin-top: 14px;
  }

  .junior-task-banner {
    flex-direction: column;
    align-items: stretch;
  }

  .video-notes ol { grid-template-columns: 1fr; }
}
</style>
