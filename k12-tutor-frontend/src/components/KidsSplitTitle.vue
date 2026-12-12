<script setup lang="ts">
import { pinyin } from 'pinyin-pro'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

interface Props {
  text: string
  interval?: number
  delay?: number
  duration?: number
  showPinyin?: boolean
  color?: string
  pinyinColor?: string
}

const props = withDefaults(defineProps<Props>(), {
  interval: 10000,
  delay: 100,
  duration: 0.6,
  showPinyin: true,
  color: '#8e3e5b',
  pinyinColor: '#b85f80'
})

const unitRefs = ref<HTMLElement[]>([])
let replayTimer: number | null = null
let activeAnimations: Animation[] = []

const textUnits = computed(() => Array.from(props.text).map(character => ({
  character,
  pinyin: /[\u4e00-\u9fff]/.test(character)
    ? pinyin(character, { toneType: 'symbol', nonZh: 'consecutive' }).trim()
    : ''
})))

function setUnitRef(element: unknown, index: number) {
  if (element instanceof HTMLElement) unitRefs.value[index] = element
}

function play() {
  const targets = unitRefs.value.filter(Boolean)
  if (!targets.length) return
  activeAnimations.forEach(animation => animation.cancel())
  activeAnimations = []
  try {
    activeAnimations = targets.map((target, index) => target.animate(
      [
        { opacity: 0, transform: 'translateY(24px)' },
        { opacity: 1, transform: 'translateY(0)' }
      ],
      {
        duration: props.duration * 1000,
        delay: index * props.delay,
        easing: 'cubic-bezier(.22,1,.36,1)',
        fill: 'both'
      }
    ))
  } catch {
    targets.forEach(target => {
      target.style.opacity = '1'
      target.style.transform = 'none'
    })
  }
}

async function initialize() {
  if (replayTimer !== null) window.clearInterval(replayTimer)
  unitRefs.value = []
  await nextTick()
  play()
  if (props.interval > 0) replayTimer = window.setInterval(play, props.interval)
}

onMounted(initialize)
onBeforeUnmount(() => {
  if (replayTimer !== null) window.clearInterval(replayTimer)
  activeAnimations.forEach(animation => animation.cancel())
  activeAnimations = []
})
watch(() => props.text, initialize)
</script>

<template>
  <span class="kids-split-title" :aria-label="text" :style="{ '--title-color': color, '--pinyin-color': pinyinColor }">
    <span
      v-for="(unit, index) in textUnits"
      :key="`${unit.character}-${index}`"
      :ref="element => setUnitRef(element, index)"
      class="kids-split-title__unit"
      aria-hidden="true"
    >
      <span v-if="showPinyin" class="kids-split-title__pinyin">{{ unit.pinyin }}</span>
      <span class="kids-split-title__character">{{ unit.character }}</span>
    </span>
  </span>
</template>

<style scoped>
.kids-split-title {
  display:inline-flex;
  align-items:flex-end;
  justify-content:center;
  color:var(--title-color);
  font-size:48px;
  font-weight:800;
  line-height:1;
  white-space:nowrap;
}
.kids-split-title__unit {
  display:inline-flex;
  min-width:1em;
  flex-direction:column;
  align-items:center;
  justify-content:flex-end;
  will-change:transform,opacity;
}
.kids-split-title__pinyin {
  min-height:10px;
  color:var(--pinyin-color);
  font-family:"Microsoft YaHei",sans-serif;
  font-size:9px;
  font-weight:700;
  line-height:10px;
}
.kids-split-title__character { line-height:48px; }
</style>
