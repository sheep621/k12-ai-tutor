<!--
  练习测试路由分发器
  - stage3/4: QuizSenior
  - stage1/2: QuizBase
-->
<template>
  <QuizSenior v-if="userStore.stage >= 3" />
  <QuizBase v-else />
</template>

<script setup>
import { useUserStore } from '@/stores/user'
import QuizSenior from './QuizSenior.vue'
import QuizBase from './QuizBase.vue'

const userStore = useUserStore()
</script>
