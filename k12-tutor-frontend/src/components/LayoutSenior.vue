<!--
  高学段布局 (stage3/4)
  - stage4: 使用高中新版布局 banner -> 菜单 -> 内容
  - stage3: 使用初中引导式布局 JuniorHeader -> JuniorTopMenu -> 内容
-->
<template>
  <div class="layout-senior" :class="[{ 'layout-senior--high': isHighSchool }, juniorSubjectClass]" :style="layoutStyle">
    <div v-if="!isHighSchool" class="junior-subject-background" aria-hidden="true"></div>
    <template v-if="isHighSchool">
      <SeniorHeader />
      <SeniorTopMenu />
      <main class="senior-main">
        <slot />
      </main>
    </template>

    <template v-else>
      <div ref="juniorNavShell" class="junior-nav-shell">
        <JuniorHeader />
        <JuniorTopMenu />
      </div>
      <main class="senior-main">
        <slot />
      </main>
    </template>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useUserStore } from '@/stores/user'
import SeniorHeader from '@/components/senior/SeniorHeader.vue'
import SeniorTopMenu from '@/components/senior/SeniorTopMenu.vue'
import JuniorHeader from '@/components/junior/JuniorHeader.vue'
import JuniorTopMenu from '@/components/junior/JuniorTopMenu.vue'

const userStore = useUserStore()
const juniorNavShell = ref(null)
const juniorNavHeight = ref(190)
let juniorNavObserver

const isHighSchool = computed(() => userStore.stage === 4)
const juniorSubjectClass = computed(() => {
  if (isHighSchool.value) return ''
  const names = {
    '人工智能通识': 'ai',
    '语文': 'chinese',
    '数学': 'math',
    '英语': 'english',
    '物理': 'physics',
    '历史': 'history',
    '信息科技': 'technology'
  }
  return names[userStore.currentSubject] ? `layout-senior--subject-${names[userStore.currentSubject]}` : ''
})
const layoutStyle = computed(() => ({
  '--junior-background-top': `${juniorNavHeight.value}px`
}))

const syncJuniorNavHeight = () => {
  if (juniorNavShell.value) {
    const juniorMenu = juniorNavShell.value.querySelector('.junior-menu')
    const menuBottom = juniorMenu?.getBoundingClientRect().bottom
    juniorNavHeight.value = Math.ceil(menuBottom || juniorNavShell.value.getBoundingClientRect().height)
  }
}

onMounted(async () => {
  await nextTick()
  syncJuniorNavHeight()
  if (typeof ResizeObserver !== 'undefined' && juniorNavShell.value) {
    juniorNavObserver = new ResizeObserver(syncJuniorNavHeight)
    juniorNavObserver.observe(juniorNavShell.value)
  }
})

onBeforeUnmount(() => {
  juniorNavObserver?.disconnect()
})
</script>

<style scoped lang="scss">
.layout-senior {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  position: relative;
  isolation: isolate;
}

.layout-senior--high {
  background: transparent;
}

.layout-senior:not(.layout-senior--high) {
  background: linear-gradient(160deg, #f7fff8 0%, #e8f8ef 100%);
}

.junior-subject-background {
  position: fixed;
  top: var(--junior-background-top, 190px);
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 0;
  pointer-events: none;
  opacity: .12;
  background-repeat: no-repeat;
  background-position: center center;
  background-size: contain;
}

.layout-senior--subject-chinese .junior-subject-background {
  background-image: url('@/assets/images/stage3-subject-chinese-calligraphy.jpg');
  background-size: 100% 100%;
  background-position: center top;
  background-repeat: no-repeat;
  filter: grayscale(1) sepia(.85) hue-rotate(68deg) saturate(1.65) brightness(1.32) contrast(.58);
  opacity: .08;
}
.layout-senior--subject-math .junior-subject-background {
  background-image: url('@/assets/images/stage3-subject-math-reference.png');
  background-size: 100% 100%;
  background-position: center top;
  opacity: .08;
}
.layout-senior--subject-english .junior-subject-background {
  background-image: url('@/assets/images/stage3-subject-english.svg');
  background-size: 100% 100%;
  background-position: center top;
}
.layout-senior--subject-physics .junior-subject-background {
  background-image: url('@/assets/images/stage3-subject-physics-reference.png');
  background-size: 100% 100%;
  background-position: center top;
}
.layout-senior--subject-history .junior-subject-background {
  background-image: url('@/assets/images/stage3-subject-history-reference.png');
  background-size: 100% 100%;
  background-position: center top;
  mix-blend-mode: multiply;
  filter: saturate(1.6) contrast(1.42) brightness(.96);
  opacity: .17;
}
.layout-senior--subject-ai .junior-subject-background {
  background-image: url('@/assets/images/stage3-subject-ai.svg');
  background-size: 100% 100%;
  background-position: center top;
  opacity: .13;
}
.layout-senior--subject-technology .junior-subject-background { background-image: url('@/assets/images/stage3-subject-technology-reference.png'); }

.junior-nav-shell {
  position: sticky;
  top: 0;
  z-index: 100;
  width: 100%;
  background: rgba(232, 248, 239, .46);
  border-bottom: 1px solid rgba(104, 181, 124, .24);
  box-shadow: 0 8px 24px rgba(46, 111, 78, .045);
  backdrop-filter: blur(18px) saturate(1.06);
  -webkit-backdrop-filter: blur(18px) saturate(1.06);
}

.senior-main {
  position: relative;
  z-index: 1;
  flex: 1;
  width: 100%;
  max-width: 1280px;
  margin: 0 auto;
  padding: 18px 24px 36px;
}

@media (max-width: 768px) {
  .junior-nav-shell {
    overflow: visible;
  }

  .senior-main {
    padding: 14px 14px 28px;
  }
}
</style>
