<template>
  <nav class="junior-menu">
    <GooeyNav
      :items="menus"
      :active-index="activeIndex"
      :particle-count="15"
      :particle-distances="[62, 10]"
      :particle-r="100"
      :animation-time="600"
      :time-variance="220"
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
  { path: '/', label: '首页' },
  { path: '/path', label: '学习路径' },
  { path: '/resources', label: '资源中心' },
  { path: '/knowledge', label: '智能辅导' },
  { path: '/quiz', label: '练习测试' },
  { path: '/evaluation', label: '学习评估' }
]

const activeIndex = computed(() => Math.max(0, menus.findIndex(m => m.path === '/' ? route.path === '/' : route.path.startsWith(m.path))))
</script>

<style scoped lang="scss">
.junior-menu {
  position: relative;
  box-sizing: border-box;
  flex: 0 0 auto;
  width: 100%;
  min-height: 58px;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 10px 24px;
  margin: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  overflow-x: auto;
}

:deep(.gooey-nav) { max-width:100%; }

@media (max-width: 768px) {
  .junior-menu {
    min-height: 54px;
    justify-content: flex-start;
    gap: 10px;
    padding: 8px 12px;
  }

  :deep(.gooey-nav) { gap:10px; }
  :deep(.gooey-nav__item) { flex:0 0 auto; }
}
</style>
