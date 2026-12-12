<!--
  首页分发器: stage1/2 儿童, stage3 初中, stage4 高中
-->
<template>
  <HomeKids v-if="userStore.isKids" />
  <HomeJunior v-else-if="userStore.stage === 3" />
  <HomeSenior v-else />
</template>

<script setup>
import { useUserStore } from '@/stores/user'
import HomeKids from './HomeKids.vue'
import HomeJunior from './HomeJunior.vue'
import HomeSenior from './HomeSenior.vue'

const userStore = useUserStore()
</script>
