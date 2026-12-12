<template>
  <teleport to="body">
    <transition name="assistant-pop">
      <div v-if="!guideVisible && !isAuthPage" class="senior-assistant" :class="{ 'junior-assistant': userStore.stage === 3 }" aria-live="polite">
        <div v-if="expanded" class="assistant-stack">
          <div class="assistant-bubble-slot">
            <section v-if="bubbleMode === 'greeting'" class="assistant-bubble greeting" role="status">
              <button class="bubble-close" type="button" title="关闭提示" @click="bubbleMode = null">×</button>
              <p>{{ userStore.stage === 3 ? '点我和AI对话，可以进行功课辅导哦！' : '系统使用问题可以直接点击我哦，我会帮您解答！' }}</p>
              <span class="bubble-tail" />
            </section>

            <section v-else-if="bubbleMode === 'intro'" class="assistant-bubble intro" role="dialog">
              <header class="intro-header">
                <strong>{{ activeGuide.label }}</strong>
                <button type="button" @click="bubbleMode = 'greeting'">结束对话</button>
              </header>
              <div class="intro-body">
                <p v-for="paragraph in activeGuide.content" :key="paragraph">{{ paragraph }}</p>
                <button
                  v-if="activeGuide.path && activeGuide.path !== route.path"
                  class="go-page"
                  type="button"
                  @click="goPage(activeGuide.path)"
                >前往“{{ activeGuide.label }}”页面</button>
              </div>
              <div class="intro-menu">
                <span>了解其他页面</span>
                <div>
                  <button
                    v-for="item in guideMenu"
                    :key="item.key"
                    type="button"
                    :class="{ active: activeKey === item.key }"
                    @click="activeKey = item.key"
                  >{{ item.label }}</button>
                </div>
              </div>
              <span class="bubble-tail" />
            </section>
          </div>

          <div class="assistant-figure-area">
            <button class="collapse-button" type="button" title="收起助手" @click="collapse">× 收起</button>
            <button class="assistant-figure" type="button" title="查看当前页面说明" @click="openIntro">
              <img :src="assistantImage" :alt="`${userStore.stage === 3 ? '初中' : '高中'}AI学习助手`" />
            </button>
          </div>
        </div>

        <button v-else class="assistant-launcher" type="button" title="展开学习助手" @click="expand">
          <img :src="assistantImage" :alt="`展开${userStore.stage === 3 ? '初中' : '高中'}AI学习助手`" />
          <span>?</span>
        </button>
      </div>
    </transition>
  </teleport>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import stage3AssistantImage from '@/assets/images/stage3-ai-guide.png'
import stage4AssistantImage from '@/assets/images/stage4-ai-guide.png'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const assistantImage = computed(() => userStore.stage === 3 ? stage3AssistantImage : stage4AssistantImage)
const isAuthPage = computed(() => ['/login', '/register'].includes(route.path))
const guideVisible = ref(document.body.classList.contains('senior-guide-open'))
const expanded = ref(localStorage.getItem('senior_assistant_expanded') !== 'false')
const bubbleMode = ref(expanded.value ? 'greeting' : null)
const activeKey = ref('home')
let observer = null

const guideMenu = [
  { key: 'system', label: '系统说明', path: '' },
  { key: 'home', label: '首页', path: '/' },
  { key: 'path', label: '学习路径', path: '/path' },
  { key: 'resources', label: '资源中心', path: '/resources' },
  { key: 'knowledge', label: '智能辅导', path: '/knowledge' },
  { key: 'quiz', label: '练习测试', path: '/quiz' },
  { key: 'evaluation', label: '学习评估', path: '/evaluation' }
]

const guides = {
  system: { label: '系统说明', path: '', content: ['系统会按当前学科独立保存画像、学习路径、章节资源、练习进度和评估结果。', '完成首次画像后，后台智能体会自动规划当前完整章节。请按资源顺序学习，完成练习后系统会自动评估并进入下一章。'] },
  home: { label: '首页', path: '/', content: ['首页展示当前学科的真实学习投入、作答情况、推荐资源和错题。切换学科后，页面会同步读取该学科自己的进度。'] },
  path: { label: '学习路径', path: '/path', content: ['学习路径根据当前学科画像和教材章节自动生成。画像更新后，路径和资源会在后台依次更新，无需手动生成。'] },
  resources: { label: '资源中心', path: '/resources', content: ['资源中心提供当前章节的PPT、思维导图、视频和动画。按顺序完成后会解锁练习测试。'] },
  knowledge: { label: '智能辅导', path: '/knowledge', content: ['智能辅导可以围绕当前学科和章节进行提问。你可以选择讲解模式，也可以直接输入具体问题。'] },
  quiz: { label: '练习测试', path: '/quiz', content: ['练习测试包含与本章学习资源强相关的习题。信息科技还会提供可在线运行和调试的编程任务。'] },
  evaluation: { label: '学习评估', path: '/evaluation', content: ['本章全部资源和练习完成后，评估智能体会自动生成当前学科报告，并据此更新画像和下一章节路径。'] }
}

function keyFromPath(path) {
  if (path.startsWith('/path')) return 'path'
  if (path.startsWith('/resources')) return 'resources'
  if (path.startsWith('/knowledge')) return 'knowledge'
  if (path.startsWith('/quiz') || path.startsWith('/codelab')) return 'quiz'
  if (path.startsWith('/evaluation')) return 'evaluation'
  return 'home'
}

const activeGuide = computed(() => guides[activeKey.value] || guides.home)

function onGuideVisibility(event) { guideVisible.value = Boolean(event.detail?.visible) }
function syncGuideState() { guideVisible.value = document.body.classList.contains('senior-guide-open') }
function openIntro() { activeKey.value = keyFromPath(route.path); bubbleMode.value = 'intro' }
function collapse() { expanded.value = false; bubbleMode.value = null; localStorage.setItem('senior_assistant_expanded', 'false') }
function expand() { expanded.value = true; bubbleMode.value = 'greeting'; localStorage.setItem('senior_assistant_expanded', 'true') }
function goPage(path) { if (path) router.push(path) }

watch(() => route.path, path => {
  activeKey.value = keyFromPath(path)
  if (bubbleMode.value === 'intro') bubbleMode.value = 'greeting'
})

onMounted(async () => {
  activeKey.value = keyFromPath(route.path)
  window.addEventListener('senior-guide-visibility', onGuideVisibility)
  observer = new MutationObserver(syncGuideState)
  observer.observe(document.body, { attributes: true, attributeFilter: ['class'] })
  await nextTick()
  syncGuideState()
})

onBeforeUnmount(() => {
  window.removeEventListener('senior-guide-visibility', onGuideVisibility)
  observer?.disconnect()
})
</script>

<style scoped lang="scss">
.senior-assistant { position: fixed; right: 18px; bottom: 12px; z-index: 2300; pointer-events: none; }
.assistant-stack { display: flex; align-items: flex-end; gap: 0; }
.assistant-bubble-slot { position: relative; width: min(410px, 34vw); min-height: 190px; margin-bottom: 28px; }
.assistant-bubble { position: absolute; right: 0; bottom: 0; width: 100%; color: #234c70; background: #f7fbff; border: 1px solid #8fc4e9; border-radius: 8px; box-shadow: 0 18px 48px rgba(28,84,132,.22); pointer-events: auto; }
.assistant-bubble p { margin: 0; line-height: 1.65; }
.assistant-bubble.greeting { width: 270px; padding: 18px 34px 18px 18px; transform: translateX(42px); }
.bubble-close { position: absolute; top: 7px; right: 8px; width: 24px; height: 24px; border: 0; color: #47718f; background: transparent; font-size: 20px; cursor: pointer; }
.bubble-tail { position: absolute; right: -8px; bottom: 28px; width: 14px; height: 14px; background: #f7fbff; border-top: 1px solid #8fc4e9; border-right: 1px solid #8fc4e9; transform: rotate(45deg); }
.intro-header { display: flex; align-items: center; justify-content: space-between; padding: 13px 15px; color: #174a75; border-bottom: 1px solid #d4e8f7; background: #eaf5fd; }
.intro-header button,.go-page,.intro-menu button { border: 1px solid #87bfe8; border-radius: 5px; color: #1c6fae; background: #fff; cursor: pointer; }
.intro-header button { padding: 5px 8px; }
.intro-body { max-height: 180px; overflow-y: auto; padding: 14px 16px; font-size: 13px; }
.intro-body p + p { margin-top: 8px; }
.go-page { margin-top: 12px; padding: 7px 10px; color: #fff; background: #2d86ca; }
.intro-menu { padding: 10px 14px 13px; border-top: 1px solid #d4e8f7; }
.intro-menu > span { display: block; margin-bottom: 7px; color: #63839d; font-size: 11px; }
.intro-menu > div { display: flex; flex-wrap: wrap; gap: 6px; }
.intro-menu button { padding: 5px 8px; font-size: 11px; }
.intro-menu button.active { color: #fff; border-color: #2d86ca; background: #2d86ca; }
.assistant-figure-area { position: relative; pointer-events: auto; }
.assistant-figure { width: 142px; height: 210px; padding: 0; border: 0; background: transparent; cursor: pointer; animation: assistantFloat 3.6s ease-in-out infinite; }
.assistant-figure img { width: 100%; height: 100%; object-fit: contain; filter: drop-shadow(0 14px 15px rgba(25,68,108,.25)); transition: transform .2s ease; }
.assistant-figure:hover img { transform: scale(1.04); }
.collapse-button { position: absolute; top: -28px; right: -8px; z-index: 1; padding: 4px 7px; border: 1px solid #8fc4e9; border-radius: 5px; color: #376887; background: rgba(247,251,255,.94); cursor: pointer; }
.assistant-launcher { position: relative; width: 64px; height: 64px; padding: 0; overflow: hidden; border: 2px solid #73b5e2; border-radius: 50%; background: #edf8ff; box-shadow: 0 10px 28px rgba(28,84,132,.25); cursor: pointer; pointer-events: auto; }
.assistant-launcher img { width: 100%; height: 150%; object-fit: cover; object-position: 50% 4%; }
.assistant-launcher span { position: absolute; right: 0; bottom: 0; width: 21px; height: 21px; border-radius: 50%; color: #fff; background: #2d86ca; font-weight: 800; }
.assistant-pop-enter-active,.assistant-pop-leave-active { transition: opacity .3s ease, transform .5s cubic-bezier(.2,.85,.25,1.12); }
.assistant-pop-enter-from,.assistant-pop-leave-to { opacity: 0; transform: translate(70px,80px) scale(.4); }
@keyframes assistantFloat { 0%,100% { transform: translateY(0); } 50% { transform: translateY(-9px); } }
@media (max-width: 820px) { .assistant-bubble-slot { display: none; }.assistant-figure { width: 90px; height: 135px; }.collapse-button { top: -24px; right: -4px; }.assistant-stack { gap: 0; } }
</style>
