<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'

const props = defineProps({
  items: { type: Array, default: () => [] },
  defaultSelected: { type: Number, default: 0 },
  textColor: { type: String, default: '#7ba0bc' },
  activeColor: { type: String, default: '#176fae' },
  inactiveColor: { type: String, default: '' },
  side: { type: String, default: 'left' },
  orientation: { type: String, default: 'vertical' },
  fontSize: { type: Number, default: 1.1 },
  activeFontSize: { type: Number, default: 0 },
  spacing: { type: Number, default: 1.55 },
  curve: { type: Number, default: 0.7 },
  tilt: { type: Number, default: 7 },
  blur: { type: Number, default: 0.5 },
  fade: { type: Number, default: 0.18 },
  minOpacity: { type: Number, default: 0.22 },
  visibleSteps: { type: Number, default: Number.POSITIVE_INFINITY },
  smoothing: { type: Number, default: 180 },
  inset: { type: Number, default: 18 },
  itemMinWidth: { type: Number, default: 92 },
  itemPaddingX: { type: Number, default: 9 },
  centerGap: { type: Number, default: 0 },
  inactiveOffsetY: { type: Number, default: 0 },
  loop: { type: Boolean, default: false },
  draggable: { type: Boolean, default: true },
  dockMagnify: { type: Boolean, default: false }
})

const emit = defineEmits(['change'])
const rootRef = ref(null)
const itemRefs = ref([])
const selectedIndex = ref(Math.max(0, props.defaultSelected))
const isDragging = ref(false)
const rootFontSize = ref(16)
const rowHeight = computed(() => Math.max(props.fontSize * props.spacing * rootFontSize.value, 1))
const rootStyle = computed(() => ({
  '--ow-text-color': props.textColor,
  '--ow-active-color': props.activeColor,
  '--ow-inactive-color': props.inactiveColor || props.textColor,
  '--ow-font-size': `${props.fontSize}rem`,
  '--ow-active-font-size': `${props.activeFontSize || props.fontSize}rem`,
    '--ow-inset': `${props.inset}px`,
    '--ow-item-min-width': `${props.itemMinWidth}px`,
    '--ow-item-padding-x': `${props.itemPaddingX}px`
}))

let position = props.defaultSelected
let target = props.defaultSelected
let frameId = null
let lastFrame = 0
let wheelTimer = null
let drag = null
let dragMoved = false

function setItemRef(el, index) {
  itemRefs.value[index] = el
}

function runFrame(now) {
  const deltaSeconds = Math.min((now - lastFrame) / 1000, 0.05)
  lastFrame = now
  const smoothingSeconds = Math.max(props.smoothing, 1) / 1000
  const progress = 1 - Math.exp(-deltaSeconds / smoothingSeconds)
  let next = position + (target - position) * progress
  const settled = Math.abs(target - next) < 0.001
  if (settled) next = target
  position = next

  const itemCount = props.items.length
  const mirror = props.side === 'right' ? -1 : 1
  const tiltRadians = (props.tilt * Math.PI) / 180
  const radius = tiltRadians > 0.0005 ? rowHeight.value / tiltRadians : 0
  itemRefs.value.forEach((element, index) => {
    if (!element) return
    let distance = index - next
    if (props.loop && itemCount > 1) {
      distance = ((distance % itemCount) + itemCount) % itemCount
      if (distance > itemCount / 2) distance -= itemCount
    }
    const absoluteDistance = Math.abs(distance)
    element.style.visibility = absoluteDistance <= props.visibleSteps + 0.08 ? 'visible' : 'hidden'
    let x = props.orientation === 'horizontal' ? distance * rowHeight.value : 0
    let y = props.orientation === 'horizontal' ? 0 : distance * rowHeight.value
    let rotation = 0
    if (radius > 0) {
      const angle = Math.max(-Math.PI / 2, Math.min(Math.PI / 2, distance * tiltRadians))
      if (props.orientation === 'horizontal') {
        x = radius * Math.sin(angle)
        y = -mirror * radius * (1 - Math.cos(angle)) * props.curve
        rotation = (-mirror * angle * 180) / Math.PI * 0.22
      } else {
        y = radius * Math.sin(angle)
        x = -mirror * radius * (1 - Math.cos(angle)) * props.curve
        rotation = (mirror * angle * 180) / Math.PI
      }
    }
    if (props.orientation === 'horizontal' && absoluteDistance > 0 && props.centerGap > 0) {
      const centerGap = Math.min(absoluteDistance, 1) * props.centerGap
      x += Math.sign(distance) * centerGap
    }
    if (props.orientation === 'horizontal' && absoluteDistance > 0 && props.inactiveOffsetY > 0) {
      y += Math.min(absoluteDistance, 1) * props.inactiveOffsetY
    }
    element.style.transform = props.orientation === 'horizontal'
      ? `translate(calc(${x.toFixed(2)}px - 50%), calc(${y.toFixed(2)}px - 50%)) rotate(${rotation.toFixed(3)}deg)`
      : `translate(${x.toFixed(2)}px, calc(${y.toFixed(2)}px - 50%)) rotate(${rotation.toFixed(3)}deg)`
    element.style.opacity = String(Math.max(props.minOpacity, 1 - absoluteDistance * props.fade))
    element.style.filter = props.blur > 0 ? `blur(${(absoluteDistance * props.blur).toFixed(2)}px)` : 'none'
    element.style.setProperty('--ow-progress', Math.max(0, 1 - Math.min(absoluteDistance, 1)).toFixed(4))
  })

  frameId = settled ? null : requestAnimationFrame(runFrame)
}

function startFrameLoop() {
  if (frameId !== null) return
  lastFrame = performance.now()
  frameId = requestAnimationFrame(runFrame)
}

function setTarget(value, snap) {
  const itemCount = props.items.length
  if (!itemCount) return
  let nextTarget = value
  if (!props.loop) nextTarget = Math.min(Math.max(nextTarget, 0), itemCount - 1)
  if (snap) nextTarget = Math.round(nextTarget)
  target = nextTarget
  const nextIndex = ((Math.round(nextTarget) % itemCount) + itemCount) % itemCount
  if (nextIndex !== selectedIndex.value) {
    selectedIndex.value = nextIndex
    emit('change', nextIndex, props.items[nextIndex])
  }
  startFrameLoop()
}

function onPointerDown(event) {
  if (!props.draggable) return
  drag = { axis: props.orientation === 'horizontal' ? event.clientX : event.clientY, start: target, id: event.pointerId }
  dragMoved = false
  isDragging.value = true
}

function onPointerMove(event) {
  if (!drag) return
  const delta = (props.orientation === 'horizontal' ? event.clientX : event.clientY) - drag.axis
  if (!dragMoved && Math.abs(delta) > 4) {
    dragMoved = true
    rootRef.value?.setPointerCapture(drag.id)
  }
  if (dragMoved) setTarget(drag.start - delta / rowHeight.value, false)
}

function onPointerEnd() {
  if (!drag) return
  drag = null
  isDragging.value = false
  if (dragMoved) setTarget(target, true)
}

function onItemClick(index) {
  if (dragMoved) return
  const itemCount = props.items.length
  let delta = index - (((target % itemCount) + itemCount) % itemCount)
  if (props.loop && itemCount > 1) {
    if (delta > itemCount / 2) delta -= itemCount
    else if (delta < -itemCount / 2) delta += itemCount
  }
  setTarget(target + delta, true)
}

function onKeydown(event) {
  const delta = ['ArrowUp', 'ArrowLeft'].includes(event.key) ? -1 : ['ArrowDown', 'ArrowRight'].includes(event.key) ? 1 : null
  if (delta === null) return
  event.preventDefault()
  setTarget(Math.round(target) + delta, true)
}

function onWheel(event) {
  event.preventDefault()
  const rawDelta = props.orientation === 'horizontal' && Math.abs(event.deltaX) > Math.abs(event.deltaY) ? event.deltaX : event.deltaY
  const delta = event.deltaMode === 1 ? rawDelta * 24 : rawDelta
  const step = Math.max(-1, Math.min(1, delta / rowHeight.value))
  setTarget(target + step, false)
  clearTimeout(wheelTimer)
  wheelTimer = setTimeout(() => setTarget(target, true), 140)
}

watch(() => [props.items, props.fontSize, props.activeFontSize, props.textColor, props.activeColor, props.inactiveColor, props.spacing, props.curve, props.tilt, props.blur, props.fade, props.minOpacity, props.visibleSteps, props.side, props.orientation, props.loop, props.smoothing, props.centerGap, props.inactiveOffsetY], () => setTarget(target, false), { deep: true })
watch(() => props.defaultSelected, (index) => {
  const nextIndex = Math.max(0, Math.min(index, Math.max(props.items.length - 1, 0)))
  target = nextIndex
  selectedIndex.value = nextIndex
  startFrameLoop()
})

onMounted(() => {
  rootFontSize.value = parseFloat(getComputedStyle(document.documentElement).fontSize) || 16
  rootRef.value?.addEventListener('wheel', onWheel, { passive: false })
  setTarget(target, false)
})

onUnmounted(() => {
  if (frameId !== null) cancelAnimationFrame(frameId)
  rootRef.value?.removeEventListener('wheel', onWheel)
  clearTimeout(wheelTimer)
})
</script>

<template>
  <div
    ref="rootRef"
    class="option-wheel"
    :class="[`option-wheel--${side}`, `option-wheel--${orientation}`, { 'is-dragging': isDragging, 'is-dock-magnify': dockMagnify }]"
    :style="rootStyle"
    role="listbox"
    tabindex="0"
    aria-label="课程选项"
    @pointerdown="onPointerDown"
    @pointermove="onPointerMove"
    @pointerup="onPointerEnd"
    @pointercancel="onPointerEnd"
    @keydown="onKeydown"
  >
    <button
      v-for="(item, index) in items"
      :key="`${item}-${index}`"
      :ref="element => setItemRef(element, index)"
      class="option-wheel__item"
      :class="{ 'is-active': selectedIndex === index }"
      type="button"
      role="option"
      :aria-selected="selectedIndex === index"
      @click="onItemClick(index)"
    >
      <span class="option-wheel__label">{{ item }}</span>
    </button>
  </div>
</template>

<style scoped>
.option-wheel {
  position: relative;
  width: 100%;
  height: 100%;
  overflow: hidden;
  outline: none;
  touch-action: none;
  user-select: none;
  cursor: grab;
}
.option-wheel:focus-visible { outline: 2px solid rgba(22, 137, 255, .56); outline-offset: -2px; }
.option-wheel.is-dragging { cursor: grabbing; }
.option-wheel__item {
  position: absolute;
  top: 50%;
  min-width: var(--ow-item-min-width);
  padding: 4px var(--ow-item-padding-x);
  border: 0;
  color: color-mix(in srgb, var(--ow-active-color) calc(var(--ow-progress, 0) * 100%), var(--ow-text-color));
  background: transparent;
  cursor: pointer;
  font: 400 var(--ow-font-size)/1.25 "Microsoft YaHei", sans-serif;
  letter-spacing: 0;
  white-space: nowrap;
  will-change: transform, opacity, filter;
  pointer-events: none;
}
.option-wheel--left .option-wheel__item { left: var(--ow-inset); transform-origin: left center; text-align: left; }
.option-wheel--right .option-wheel__item { right: var(--ow-inset); transform-origin: right center; text-align: right; }
.option-wheel--horizontal .option-wheel__item { top:50%; right:auto; left:50%; transform-origin:center; text-align:center; }
.option-wheel__item.is-active { font-size: var(--ow-active-font-size); font-weight: 800; }
.option-wheel__item:not(.is-active) { color: var(--ow-inactive-color); }
.option-wheel.is-dock-magnify .option-wheel__label {
  display:inline-block;
  pointer-events:auto;
  cursor:pointer;
  scale: 1;
  transform-origin:center;
  transition: scale .32s cubic-bezier(.22, 1.35, .36, 1), translate .32s cubic-bezier(.22, 1.35, .36, 1);
}
.option-wheel.is-dock-magnify .option-wheel__item.is-active:hover .option-wheel__label,
.option-wheel.is-dock-magnify .option-wheel__item.is-active:focus-visible .option-wheel__label {
  scale: 1.18;
  translate: 0 -3px;
}
.option-wheel__item:focus-visible { outline: 0; text-decoration: underline; }
</style>
