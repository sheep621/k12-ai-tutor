<template>
  <section
    v-bind="attrs"
    class="junior-card"
    :class="{ clickable, 'has-title': cardTitle }"
    @click="$emit('click')"
  >
    <span v-if="cardTitle" class="junior-card-title">{{ cardTitle }}</span>
    <svg
      ref="frame"
      class="junior-card-frame"
      :viewBox="`0 0 ${frameSize.width} ${frameSize.height}`"
      preserveAspectRatio="none"
      aria-hidden="true"
      focusable="false"
    >
      <path :d="framePath" />
    </svg>
    <span class="junior-card-edge" aria-hidden="true">
      <i class="edge-line edge-line-1"></i>
      <i class="edge-line edge-line-2"></i>
      <i class="edge-line edge-line-3"></i>
    </span>
    <div class="junior-card-body">
      <slot />
    </div>
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, useAttrs } from 'vue'

defineOptions({
  inheritAttrs: false
})

const attrs = useAttrs()
const cardTitle = computed(() => String(attrs['data-card-title'] || ''))
const frame = ref(null)
const frameSize = ref({ width: 1000, height: 160 })
let resizeObserver

// Keep the right-side offset identical on every card. The SVG viewBox is
// measured in CSS pixels, so this also keeps the connector at 45 degrees.
const edgeDiff = 14

const framePath = computed(() => {
  const width = frameSize.value.width
  const height = frameSize.value.height
  const cut = 14
  const cornerCut = 14
  const middle = Math.min(height - cut * 2, Math.max(cut * 2, height * 0.48))
  return [
    `M 0 0`,
    // The upper right edge is inset; one 45-degree connector moves it out
    // to the lower right edge.
    `H ${width - edgeDiff - cornerCut}`,
    `L ${width - edgeDiff} ${cornerCut}`,
    `V ${middle}`,
    `L ${width} ${middle + edgeDiff}`,
    `V ${height - cut}`,
    `L ${width - cut} ${height}`,
    `H ${cut}`,
    `L 0 ${height - cut}`,
    'Z'
  ].join(' ')
})

function measureFrame() {
  const rect = frame.value?.getBoundingClientRect()
  if (!rect || rect.width < 1 || rect.height < 1) return
  frameSize.value = { width: rect.width, height: rect.height }
}

onMounted(() => {
  nextTick(measureFrame)
  if (typeof ResizeObserver !== 'undefined' && frame.value) {
    resizeObserver = new ResizeObserver(measureFrame)
    resizeObserver.observe(frame.value)
  }
})

onBeforeUnmount(() => resizeObserver?.disconnect())

defineProps({
  clickable: { type: Boolean, default: false }
})
defineEmits(['click'])
</script>

<style scoped lang="scss">
.junior-card {
  position: relative;
  display: block;
  width: 100%;
  min-width: 0;
  min-height: 142px;
  background: transparent;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  padding: 58px 28px 26px;
  overflow: visible;
  isolation: isolate;
  transition: transform .20s ease;
  --junior-card-line: 2.5px;
  --junior-card-edge-diff: 14px;
  --junior-card-border: rgba(174, 235, 119, 0.70);
  --junior-card-border-strong: rgba(77, 152, 45, 0.88);
}

.junior-card.has-title {
  padding-top: 64px;
}

.junior-card-frame {
  position: absolute;
  top: 24px;
  right: 0;
  bottom: 0;
  left: 0;
  width: 100%;
  height: calc(100% - 24px);
  overflow: visible;
  pointer-events: none;
  z-index: 0;
}

.junior-card-frame path {
  fill: transparent;
  stroke: var(--junior-card-border);
  stroke-width: var(--junior-card-line);
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-dasharray: 1 0.7;
  vector-effect: non-scaling-stroke;
}

.junior-card-edge {
  position: absolute;
  right: calc(var(--junior-card-edge-diff) * -0.64);
  top: calc(24px + 30%);
  width: var(--junior-card-edge-diff);
  height: 52px;
  z-index: 1;
  pointer-events: none;
}

.edge-line {
  position: absolute;
  left: 0;
  display: block;
  width: var(--junior-card-edge-diff);
  height: 2px;
  transform: rotate(45deg);
  transform-origin: left center;
  background: #9bd956;
}

.edge-line-1 { top: 0; background: rgba(74, 148, 41, .86); }
.edge-line-2 { top: 17px; background: rgba(152, 215, 76, .62); }
.edge-line-3 { top: 34px; background: rgba(208, 242, 142, .48); }

.junior-card-title {
  position: absolute;
  top: 2px;
  left: 0;
  z-index: 2;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: auto;
  min-width: 112px;
  max-width: min(72%, 420px);
  min-height: 44px;
  padding: 0 28px;
  color: #fff;
  font-size: 18px;
  font-weight: 900;
  line-height: 1.15;
  text-align: center;
  white-space: normal;
  background: linear-gradient(180deg, #a8ed4e 0%, #79bd40 52%, #5f9736 100%);
  border: 0;
  border-radius: 4px;
  overflow-wrap: anywhere;
}

.junior-card-title::before {
  content: '';
  position: absolute;
  inset: -1px;
  border-radius: 4px;
  background:
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) left top / 20px var(--junior-card-line) no-repeat,
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) left top / var(--junior-card-line) 16px no-repeat,
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) right top / 20px var(--junior-card-line) no-repeat,
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) right top / var(--junior-card-line) 16px no-repeat,
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) left bottom / 20px var(--junior-card-line) no-repeat,
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) left bottom / var(--junior-card-line) 16px no-repeat,
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) right bottom / 20px var(--junior-card-line) no-repeat,
    linear-gradient(var(--junior-card-border-strong), var(--junior-card-border-strong)) right bottom / var(--junior-card-line) 16px no-repeat;
  pointer-events: none;
}

.junior-card-body {
  position: relative;
  z-index: 1;
}

.clickable {
  cursor: pointer;
}

.clickable:hover {
  transform: translateY(-2px);
}
</style>
