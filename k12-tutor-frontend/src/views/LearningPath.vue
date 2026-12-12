<template>
  <LearningPathSenior v-if="userStore.stage >= 3" />
  <LearningPathJunior v-else-if="userStore.stage === 1" />
  <Profile v-else />
</template>

<script setup>
import { useUserStore } from '@/stores/user'
import LearningPathSenior from './LearningPathSenior.vue'
import LearningPathJunior from './LearningPathJunior.vue'
import Profile from './Profile.vue'

const userStore = useUserStore()
</script>
