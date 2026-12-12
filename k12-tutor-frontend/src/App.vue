<!--
  应用根组件
  - 监听用户学段 stage, 在 body 上挂 theme-stage1..4 类, 实现全局主题切换
-->
<template>
  <router-view />
  <JuniorFirstTimeGuide v-if="showProfileGuide && (userStore.stage === 1 || userStore.stage === 2)" />
  <SeniorFirstTimeGuide v-if="showProfileGuide && (userStore.stage === 3 || userStore.stage === 4)" />
  <SeniorAssistant v-if="showAssistant && (userStore.stage === 3 || userStore.stage === 4)" />
</template>

<script setup>
import { computed, watch, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user'
import JuniorFirstTimeGuide from '@/components/JuniorFirstTimeGuide.vue'
import SeniorFirstTimeGuide from '@/components/SeniorFirstTimeGuide.vue'
import SeniorAssistant from '@/components/SeniorAssistant.vue'

const userStore = useUserStore()
const route = useRoute()
const showProfileGuide = computed(() =>
  userStore.isLogin &&
  !['/login', '/register'].includes(route.path)
)
const showAssistant = computed(() =>
  userStore.isLogin &&
  !['/login', '/register'].includes(route.path)
)

/** 根据 stage 切换 body 上的主题类 */
function applyTheme(stage) {
  const cls = document.body.classList
  ;['theme-stage1', 'theme-stage2', 'theme-stage3', 'theme-stage4'].forEach(c => cls.remove(c))
  cls.add(`theme-stage${stage || 1}`)
}

onMounted(() => {
  applyTheme(userStore.stage)
})
watch(() => userStore.stage, (s) => applyTheme(s))
</script>
