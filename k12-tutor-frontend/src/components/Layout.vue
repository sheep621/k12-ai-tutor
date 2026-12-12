<!--
  布局分发器
  - stage1/2 使用 LayoutKids(无顶部菜单, 悬浮助手)
  - stage3/4 使用 LayoutSenior(顶部横排菜单)
  - 切换学段时自动切换布局
-->
<template>
  <component :is="layoutComp">
    <router-view />
  </component>
</template>

<script setup>
import { computed } from 'vue'
import { useUserStore } from '@/stores/user'
import LayoutKids from './LayoutKids.vue'
import LayoutSenior from './LayoutSenior.vue'

const userStore = useUserStore()
// 根据学段选择布局组件
const layoutComp = computed(() => (userStore.isKids ? LayoutKids : LayoutSenior))
</script>
