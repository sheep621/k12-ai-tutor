<!--
  高中横向菜单
  - 菜单项: 首页、学习路径、资源中心、智能辅导、练习测试、学习评估
  - 保留原菜单样式，点击时增加淡蓝色 Gooey 粒子效果
-->
<template>
  <nav class="senior-top-menu">
    <GooeyNav
      theme="senior"
      show-icons
      :items="menus"
      :active-index="activeIndex"
      :particle-count="15"
      :particle-distances="[66, 10]"
      :particle-r="100"
      :animation-time="600"
      :time-variance="240"
      :colors="[1, 2, 3, 1, 2, 3, 1, 4]"
    />
  </nav>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import GooeyNav from '@/components/GooeyNav.vue'

const route = useRoute()

const menus = [
  { path: '/', label: '首页', icon: 'House' },
  { path: '/path', label: '学习路径', icon: 'Promotion' },
  { path: '/resources', label: '资源中心', icon: 'Files' },
  { path: '/knowledge', label: '智能辅导', icon: 'Reading' },
  { path: '/quiz', label: '练习测试', icon: 'EditPen' },
  { path: '/evaluation', label: '学习评估', icon: 'DataAnalysis' }
]

const activeIndex = computed(() => Math.max(0, menus.findIndex(item => (
  item.path === '/' ? route.path === '/' : route.path.startsWith(item.path)
))))
</script>

<style scoped lang="scss">
.senior-top-menu {
  display: flex;
  align-items: center;
  padding: 10px 28px;
  background: transparent;
  overflow-x: auto;
  position: relative;
}

:deep(.gooey-nav) {
  width: 100%;
  gap: 6px;
}

:deep(.gooey-nav__item) {
  position: relative;
  flex: 1 1 0;
  min-width: 112px;
  height: 46px;
  border: none;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.30);
  backdrop-filter: blur(10px);
  -webkit-backdrop-filter: blur(10px);
  color: var(--senior-text-sub);
  font-weight: 700;
  transition: color 0.25s ease, background 0.25s ease, transform 0.25s ease;
}

:deep(.gooey-nav__pill) {
  display: none;
}

:deep(.gooey-nav__item:hover) {
  color: var(--senior-text-main);
  border-color: transparent;
  background: rgba(255, 255, 255, 0.30);
}

:deep(.gooey-nav__item:hover .gooey-nav__line) {
  transform: translateX(-50%) scaleX(0.55);
  opacity: 0.65;
}

:deep(.gooey-nav__item.is-active) {
  color: var(--senior-text-sub);
  background: linear-gradient(180deg, rgba(22, 137, 255, 0.12), rgba(79, 70, 229, 0.04), transparent);
}

:deep(.gooey-nav__item.is-active .gooey-nav__label) {
  background: var(--senior-gradient-text);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  font-weight: 800;
}

:deep(.gooey-nav__item.is-active .gooey-nav__icon) {
  color: var(--senior-primary);
  filter: drop-shadow(0 0 6px rgba(22, 137, 255, 0.65));
}

:deep(.gooey-nav__item.is-active .gooey-nav__line) {
  transform: translateX(-50%) scaleX(1);
  opacity: 1;
}

:deep(.gooey-nav__line) {
  position: absolute;
  left: 50%;
  bottom: 4px;
  width: 54px;
  height: 2px;
  transform: translateX(-50%) scaleX(0);
  transform-origin: center;
  opacity: 0;
  border-radius: 2px;
  background: linear-gradient(90deg, #1689ff, #4f46e5);
  box-shadow: 0 0 10px rgba(22, 137, 255, 0.65);
  transition: transform 0.3s ease, opacity 0.3s ease;
}

@media (max-width: 768px) {
  .senior-top-menu {
    padding: 8px 12px;
  }

  :deep(.gooey-nav__item) {
    min-width: 104px;
  }
}
</style>
