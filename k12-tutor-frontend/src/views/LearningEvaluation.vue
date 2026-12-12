<template>
  <LearningEvaluationSenior v-if="userStore.stage >= 3" />
  <LearningEvaluationJunior v-else-if="userStore.stage === 1" />
  <Profile v-else />
</template>

<script setup>
import { useUserStore } from '@/stores/user'
import LearningEvaluationSenior from './LearningEvaluationSenior.vue'
import LearningEvaluationJunior from './LearningEvaluationJunior.vue'
import Profile from './Profile.vue'

const userStore = useUserStore()
</script>
