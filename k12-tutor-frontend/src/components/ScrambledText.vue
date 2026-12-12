<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch, type CSSProperties } from 'vue'

interface Props {
  text: string
  duration?: number
  speed?: number
  scrambleChars?: string
  className?: string
  style?: CSSProperties
  autoInterval?: number
}

const props = withDefaults(defineProps<Props>(), {
  duration: 1.2,
  speed: 0.5,
  scrambleChars: '.:',
  className: '',
  style: () => ({}),
  autoInterval: 10000
})

type CharacterAnimation = {
  delayTimer: number
  updateTimer: number | null
  finishTimer: number | null
}

const characterRefs = ref<HTMLElement[]>([])
const activeAnimations = new Map<number, CharacterAnimation>()
let autoTimer: number | null = null
let initialTimer: number | null = null
let scanFinishTimer: number | null = null
let isScanning = false

function setCharacterRef(element: unknown, index: number) {
  if (element instanceof HTMLElement) characterRefs.value[index] = element
}

function randomScrambleCharacter() {
  const characters = Array.from(props.scrambleChars || '.:')
  return characters[Math.floor(Math.random() * characters.length)] || '.'
}

function stopCharacterAnimation(index: number, restore = true) {
  const animation = activeAnimations.get(index)
  if (animation) {
    window.clearTimeout(animation.delayTimer)
    if (animation.updateTimer !== null) window.clearInterval(animation.updateTimer)
    if (animation.finishTimer !== null) window.clearTimeout(animation.finishTimer)
    activeAnimations.delete(index)
  }
  if (restore && characterRefs.value[index]) {
    characterRefs.value[index].textContent = Array.from(props.text)[index] || ''
  }
}

function scrambleCharacter(index: number, duration = props.duration, delay = 0) {
  const element = characterRefs.value[index]
  const original = Array.from(props.text)[index]
  if (!element || !original) return

  stopCharacterAnimation(index, false)
  const animation: CharacterAnimation = {
    delayTimer: 0,
    updateTimer: null,
    finishTimer: null
  }
  animation.delayTimer = window.setTimeout(() => {
    const durationMs = Math.max(duration * 1000, 120)
    const updateMs = Math.max(28, 92 - props.speed * 100)
    element.textContent = randomScrambleCharacter()
    animation.updateTimer = window.setInterval(() => {
      element.textContent = randomScrambleCharacter()
    }, updateMs)
    animation.finishTimer = window.setTimeout(() => {
      if (animation.updateTimer !== null) window.clearInterval(animation.updateTimer)
      element.textContent = original
      activeAnimations.delete(index)
    }, durationMs)
  }, Math.max(delay * 1000, 0))
  activeAnimations.set(index, animation)
}

function scrambleAll() {
  Array.from(activeAnimations.keys()).forEach(index => stopCharacterAnimation(index))
  const characters = Array.from(props.text)
  if (!characters.length) return
  isScanning = true
  const gap = 0.04
  const characterDuration = Math.max((props.duration - gap * (characters.length - 1)) / characters.length, 0.22)
  characters.forEach((_, index) => {
    scrambleCharacter(index, characterDuration, index * (characterDuration + gap))
  })
  const totalDuration = characters.length * characterDuration + (characters.length - 1) * gap
  if (scanFinishTimer !== null) window.clearTimeout(scanFinishTimer)
  scanFinishTimer = window.setTimeout(() => {
    isScanning = false
    scanFinishTimer = null
  }, totalDuration * 1000 + 30)
}

function stopInteractions() {
  if (autoTimer !== null) window.clearInterval(autoTimer)
  if (initialTimer !== null) window.clearTimeout(initialTimer)
  if (scanFinishTimer !== null) window.clearTimeout(scanFinishTimer)
  autoTimer = null
  initialTimer = null
  scanFinishTimer = null
  isScanning = false
  Array.from(activeAnimations.keys()).forEach(index => stopCharacterAnimation(index))
}

async function initialize() {
  stopInteractions()
  await nextTick()
  initialTimer = window.setTimeout(scrambleAll, 500)
  if (props.autoInterval > 0) autoTimer = window.setInterval(scrambleAll, props.autoInterval)
}

onMounted(initialize)
onBeforeUnmount(stopInteractions)

watch(() => props.text, () => {
  characterRefs.value = []
  initialize()
})
</script>

<template>
  <span :class="['scrambled-text', className]" :style="style" :aria-label="text">
    <span
      v-for="(character, index) in Array.from(text)"
      :key="`${text}-${index}`"
      :ref="element => setCharacterRef(element, index)"
      class="scrambled-text__char"
      aria-hidden="true"
    >{{ character }}</span>
  </span>
</template>

<style scoped>
.scrambled-text { display:inline-block; }
.scrambled-text__char { display:inline-block; min-width:1em; text-align:center; will-change:contents; }
</style>
