<!--
  资源中心路由分发器
  - stage3/4: ResourcesSenior
  - stage1/2: ResourcesBase
-->
<template>
  <ResourcesSenior v-if="userStore.stage >= 3" />
  <ResourcesBase v-else />
</template>

<script setup>
import { useUserStore } from '@/stores/user'
import ResourcesSenior from './ResourcesSenior.vue'
import ResourcesBase from './ResourcesBase.vue'

const userStore = useUserStore()
</script>
