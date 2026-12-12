<template>
  <div ref="rootRef" class="letter-glitch" aria-hidden="true">
    <canvas ref="canvasRef" />
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

interface Props {
  glitchColors?: string[]
  glitchSpeed?: number
  smooth?: boolean
  maskText?: string
  maskFontSize?: number
}

const props = withDefaults(defineProps<Props>(), {
  glitchColors: () => ['#0d5fa8', '#238bd7', '#8ed6ff'],
  glitchSpeed: 90,
  smooth: true,
  maskText: '',
  maskFontSize: 32
})

const rootRef = ref<HTMLDivElement | null>(null)
const canvasRef = ref<HTMLCanvasElement | null>(null)
const glyphs = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789@#$&*+-=<>[]{}'
let context: CanvasRenderingContext2D | null = null
let animationFrame: number | null = null
let resizeObserver: ResizeObserver | null = null
let lastUpdate = 0
let columns = 0
let rows = 0
let cells: { char: string; color: string; target: string; progress: number }[] = []

function randomGlyph() {
  return glyphs[Math.floor(Math.random() * glyphs.length)]
}

function randomColor() {
  return props.glitchColors[Math.floor(Math.random() * props.glitchColors.length)]
}

function interpolateHex(start: string, end: string, progress: number) {
  const parse = (color: string) => {
    const value = color.replace('#', '')
    return [0, 2, 4].map(offset => Number.parseInt(value.slice(offset, offset + 2), 16))
  }
  const [sr, sg, sb] = parse(start)
  const [er, eg, eb] = parse(end)
  return `rgb(${Math.round(sr + (er - sr) * progress)}, ${Math.round(sg + (eg - sg) * progress)}, ${Math.round(sb + (eb - sb) * progress)})`
}

function resize() {
  const root = rootRef.value
  const canvas = canvasRef.value
  if (!root || !canvas || !context) return
  const rect = root.getBoundingClientRect()
  const width = Math.max(Math.round(rect.width), 1)
  const height = Math.max(Math.round(rect.height), 1)
  const ratio = window.devicePixelRatio || 1
  canvas.width = width * ratio
  canvas.height = height * ratio
  canvas.style.width = `${width}px`
  canvas.style.height = `${height}px`
  context.setTransform(ratio, 0, 0, ratio, 0, 0)
  const cellWidth = props.maskText ? 1.67 : 9
  const cellHeight = props.maskText ? 2.33 : 14
  columns = Math.ceil(width / cellWidth)
  rows = Math.ceil(height / cellHeight)
  cells = Array.from({ length: columns * rows }, () => ({ char: randomGlyph(), color: randomColor(), target: randomColor(), progress: 1 }))
  draw()
}

function applyTextMask(width: number, height: number) {
  if (!context || !props.maskText) return
  const horizontalPadding = 4
  let fontSize = Math.min(props.maskFontSize, height * 0.92)
  context.save()
  context.globalCompositeOperation = 'destination-in'
  context.textAlign = 'center'
  context.textBaseline = 'middle'
  context.font = `900 ${fontSize}px "Microsoft YaHei", "PingFang SC", sans-serif`
  const measuredWidth = context.measureText(props.maskText).width
  if (measuredWidth > width - horizontalPadding * 2) {
    fontSize *= (width - horizontalPadding * 2) / measuredWidth
    context.font = `900 ${fontSize}px "Microsoft YaHei", "PingFang SC", sans-serif`
  }
  context.fillStyle = '#fff'
  context.fillText(props.maskText, width / 2, height / 2)
  context.restore()
}

function draw() {
  const canvas = canvasRef.value
  if (!canvas || !context) return
  const { width, height } = canvas.getBoundingClientRect()
  context.clearRect(0, 0, width, height)
  const cellWidth = props.maskText ? 1.67 : 9
  const cellHeight = props.maskText ? 2.33 : 14
  context.font = props.maskText
    ? '700 2.33px ui-monospace, SFMono-Regular, Consolas, monospace'
    : '700 10px ui-monospace, SFMono-Regular, Consolas, monospace'
  context.textBaseline = 'top'
  cells.forEach((cell, index) => {
    context.fillStyle = cell.color
    context.fillText(cell.char, (index % columns) * cellWidth, Math.floor(index / columns) * cellHeight)
  })
  applyTextMask(width, height)
}

function animate(timestamp: number) {
  if (timestamp - lastUpdate >= props.glitchSpeed) {
    const count = Math.max(1, Math.floor(cells.length * 0.11))
    for (let index = 0; index < count; index += 1) {
      const cell = cells[Math.floor(Math.random() * cells.length)]
      if (!cell) continue
      cell.char = randomGlyph()
      cell.target = randomColor()
      cell.progress = props.smooth ? 0 : 1
      if (!props.smooth) cell.color = cell.target
    }
    lastUpdate = timestamp
  }
  let changed = false
  if (props.smooth) {
    cells.forEach(cell => {
      if (cell.progress >= 1) return
      cell.progress = Math.min(cell.progress + 0.12, 1)
      cell.color = interpolateHex(cell.color, cell.target, cell.progress)
      changed = true
    })
  }
  if (changed || timestamp - lastUpdate < 20) draw()
  animationFrame = requestAnimationFrame(animate)
}

function restart() {
  if (animationFrame !== null) cancelAnimationFrame(animationFrame)
  animationFrame = requestAnimationFrame(animate)
}

onMounted(() => {
  context = canvasRef.value?.getContext('2d') || null
  resize()
  resizeObserver = new ResizeObserver(resize)
  if (rootRef.value) resizeObserver.observe(rootRef.value)
  restart()
})

onBeforeUnmount(() => {
  if (animationFrame !== null) cancelAnimationFrame(animationFrame)
  resizeObserver?.disconnect()
})

watch(() => [props.glitchSpeed, props.smooth, props.glitchColors], restart, { deep: true })
watch(() => [props.maskText, props.maskFontSize], resize)
</script>

<style scoped>
.letter-glitch { position:absolute; inset:0; overflow:hidden; pointer-events:none; }
canvas { display:block; width:100%; height:100%; }
</style>
