<!--
  带标题栏的图表卡片, 内部放 ECharts
-->
<template>
  <FrostGlassCard class="chart-card">
    <header class="chart-head">
      <div>
        <h3>{{ title }}</h3>
        <p v-if="subtitle">{{ subtitle }}</p>
      </div>
      <slot name="actions" />
    </header>
    <div class="chart-body">
      <slot />
    </div>
  </FrostGlassCard>
</template>

<script setup>
import FrostGlassCard from './FrostGlassCard.vue'

defineProps({
  title: { type: String, required: true },
  subtitle: { type: String, default: '' }
})
</script>

<style scoped lang="scss">
.chart-card {
  min-height: 176px;
  display: flex;
  flex-direction: column;
}

.chart-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
  flex-shrink: 0;
}

.chart-head h3 {
  margin: 0;
  font-size: 15px;
  color: var(--senior-text-main);
}

.chart-head p {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--senior-text-sub);
}

.chart-body {
  flex: 1;
  min-height: 0;
}
</style>
