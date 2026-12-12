<template>
  <nav ref="navRef" class="gooey-nav" :class="`gooey-nav--${theme}`" aria-label="页面导航">
    <svg class="gooey-nav__filter" aria-hidden="true">
      <defs>
        <filter :id="filterId" x="-40%" y="-80%" width="180%" height="260%" color-interpolation-filters="sRGB">
          <feGaussianBlur in="SourceGraphic" stdDeviation="4.2" result="blur" />
          <feColorMatrix in="blur" mode="matrix" values="1 0 0 0 0  0 1 0 0 0  0 0 1 0 0  0 0 0 20 -9" result="goo" />
          <feComposite in="SourceGraphic" in2="goo" operator="atop" />
        </filter>
      </defs>
    </svg>
    <span class="gooey-nav__goo-layer" :style="{ filter: `url(#${filterId})` }" aria-hidden="true">
      <span ref="activePillRef" class="gooey-nav__pill" :style="pillStyle" />
      <span ref="particleLayerRef" class="gooey-nav__particles" />
    </span>
    <RouterLink
      v-for="(item, index) in items"
      :key="item.path"
      :ref="element => setItemRef(element, index)"
      class="gooey-nav__item"
      :class="{ 'is-active': activeIndex === index }"
      :to="item.path"
      @click="handleSelect(index)"
    >
      <el-icon v-if="showIcons && item.icon" class="gooey-nav__icon">
        <component :is="item.icon" />
      </el-icon>
      <strong class="gooey-nav__label">{{ item.label }}</strong>
      <span v-if="theme === 'senior'" class="gooey-nav__line" aria-hidden="true" />
    </RouterLink>
  </nav>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  items: { type: Array, default: () => [] },
  activeIndex: { type: Number, default: 0 },
  particleCount: { type: Number, default: 15 },
  particleDistances: { type: Array, default: () => [62, 10] },
  particleR: { type: Number, default: 100 },
  animationTime: { type: Number, default: 600 },
  timeVariance: { type: Number, default: 220 },
  colors: { type: Array, default: () => [1, 2, 3, 1, 2, 3, 1, 4] },
  theme: { type: String, default: 'junior' },
  showIcons: { type: Boolean, default: false }
})

const emit = defineEmits(['select'])
const navRef = ref(null)
const activePillRef = ref(null)
const particleLayerRef = ref(null)
const itemRefs = ref([])
const pillStyle = ref({ opacity: 0 })
const filterId = `gooey-nav-filter-${Math.random().toString(36).slice(2, 9)}`
let resizeObserver
let cleanupTimer

function setItemRef(element, index) {
  // RouterLink 是组件实例；动效定位必须使用其实际渲染出的 <a> 元素。
  itemRefs.value[index] = element?.$el || element
}

function updatePill() {
  const nav = navRef.value
  const item = itemRefs.value[props.activeIndex]
  if (!nav || !item) return
  const navRect = nav.getBoundingClientRect()
  const itemRect = item.getBoundingClientRect()
  pillStyle.value = {
    opacity: 1,
    width: `${itemRect.width}px`,
    height: `${itemRect.height}px`,
    transform: `translate(${itemRect.left - navRect.left}px, ${itemRect.top - navRect.top}px)`
  }
}

function clearParticles() {
  if (cleanupTimer) clearTimeout(cleanupTimer)
  if (particleLayerRef.value) particleLayerRef.value.replaceChildren()
}

function noise(amount = 1) {
  return amount / 2 - Math.random() * amount
}

function getXY(distance, pointIndex, totalPoints) {
  const angle = ((360 + noise(8)) / totalPoints) * pointIndex * (Math.PI / 180)
  return [distance * Math.cos(angle), distance * Math.sin(angle)]
}

function spawnParticles(index) {
  const nav = navRef.value
  const item = itemRefs.value[index]
  const layer = particleLayerRef.value
  if (!nav || !item || !layer) return
  clearParticles()
  const navRect = nav.getBoundingClientRect()
  const itemRect = item.getBoundingClientRect()
  const centerX = itemRect.left - navRect.left + itemRect.width / 2
  const centerY = itemRect.top - navRect.top + itemRect.height / 2
  const bubbleTime = props.animationTime * 2 + props.timeVariance
  for (let i = 0; i < props.particleCount; i += 1) {
    const start = getXY(Number(props.particleDistances[0] || 62), props.particleCount - i, props.particleCount)
    const end = getXY(Number(props.particleDistances[1] || 10) + noise(7), props.particleCount - i, props.particleCount)
    const duration = props.animationTime * 2 + noise(props.timeVariance * 2)
    const scale = 1 + noise(.2)
    const color = props.colors[Math.floor(Math.random() * props.colors.length)] || 1
    const rotateNoise = noise(props.particleR / 10)
    const rotate = rotateNoise > 0
      ? (rotateNoise + props.particleR / 20) * 10
      : (rotateNoise - props.particleR / 20) * 10
    const particle = document.createElement('i')
    const point = document.createElement('b')
    particle.className = 'gooey-nav__particle'
    particle.style.setProperty('--x', `${centerX}px`)
    particle.style.setProperty('--y', `${centerY}px`)
    particle.style.setProperty('--start-x', `${start[0]}px`)
    particle.style.setProperty('--start-y', `${start[1]}px`)
    particle.style.setProperty('--end-x', `${end[0]}px`)
    particle.style.setProperty('--end-y', `${end[1]}px`)
    particle.style.setProperty('--time', `${duration}ms`)
    particle.style.setProperty('--scale', `${scale}`)
    particle.style.setProperty('--rotate', `${rotate}deg`)
    particle.style.setProperty('--color', `var(--goo-color-${color}, var(--goo-pill, #52c41a))`)
    point.className = 'gooey-nav__point'
    particle.appendChild(point)
    layer.appendChild(particle)
  }
  layer.style.setProperty('--bubble-time', `${bubbleTime}ms`)
  cleanupTimer = setTimeout(clearParticles, bubbleTime + 120)
}

function handleSelect(index) {
  if (index === props.activeIndex) return
  emit('select', index)
  nextTick(() => {
    updatePill()
    spawnParticles(index)
  })
}

watch(() => props.activeIndex, () => nextTick(updatePill))

onMounted(() => {
  nextTick(updatePill)
  if (typeof ResizeObserver !== 'undefined' && navRef.value) {
    resizeObserver = new ResizeObserver(updatePill)
    resizeObserver.observe(navRef.value)
  }
  window.addEventListener('resize', updatePill)
})

onBeforeUnmount(() => {
  clearParticles()
  resizeObserver?.disconnect()
  window.removeEventListener('resize', updatePill)
})
</script>

<style scoped lang="scss">
.gooey-nav {
  --goo-color-1:#52c41a;
  --goo-color-2:#73d13d;
  --goo-color-3:#95de64;
  --goo-color-4:#36a654;
  --goo-pill:#52c41a;
  --goo-pill-shadow:rgba(82,196,26,.30);
  --goo-glow-shadow:rgba(82,196,26,.18);
  --goo-border:rgba(82,196,26,.50);
  --goo-border-hover:rgba(82,196,26,.72);
  --goo-item-bg:rgba(255,255,255,.30);
  --goo-item-shadow:rgba(82,196,26,.08);
  --goo-focus:rgba(82,196,26,.22);
  --goo-hover-text:#389e0d;
  --goo-active-text:#fff;
  position:relative;
  display:flex;
  align-items:center;
  gap:24px;
  isolation:isolate;
}
.gooey-nav--senior {
  --goo-color-1:#69b7ff;
  --goo-color-2:#8bc9ff;
  --goo-color-3:#b7deff;
  --goo-color-4:#57a7ed;
  --goo-pill:#86c8ff;
  --goo-pill-shadow:rgba(75,160,231,.34);
  --goo-glow-shadow:rgba(68,153,226,.24);
  --goo-border:rgba(90,169,235,.40);
  --goo-border-hover:rgba(66,151,222,.68);
  --goo-item-bg:rgba(248,252,255,.30);
  --goo-item-shadow:rgba(47,130,199,.08);
  --goo-focus:rgba(89,171,238,.24);
  --goo-hover-text:#2878b8;
  --goo-active-text:#17324d;
}
.gooey-nav__filter { position:absolute; width:0; height:0; overflow:hidden; }
.gooey-nav__goo-layer { position:absolute; z-index:0; inset:0; overflow:visible; pointer-events:none; }
.gooey-nav--senior .gooey-nav__goo-layer { z-index:2; }
.gooey-nav__pill { position:absolute; border-radius:18px 16px 20px 15px / 16px 19px 14px 18px; background:var(--goo-pill); box-shadow:0 2px 0 var(--goo-pill-shadow), 0 7px 16px var(--goo-glow-shadow); transition:transform .42s cubic-bezier(.2,.95,.25,1.08), width .42s cubic-bezier(.2,.95,.25,1.08), height .42s cubic-bezier(.2,.95,.25,1.08), opacity .18s ease; }
.gooey-nav__particles { position:absolute; inset:0; overflow:visible; pointer-events:none; }
:deep(.gooey-nav__particle), :deep(.gooey-nav__point) { display:block; width:18px; height:18px; border-radius:50%; transform-origin:center; }
:deep(.gooey-nav__particle) { position:absolute; left:calc(var(--x) - 9px); top:calc(var(--y) - 9px); opacity:0; animation:gooey-particle var(--time) ease 1 -350ms; }
:deep(.gooey-nav__point) { background:var(--color); opacity:1; animation:gooey-point var(--time) ease 1 -350ms; }
.gooey-nav__item { position:relative; z-index:1; display:inline-flex; align-items:center; justify-content:center; gap:8px; min-height:38px; padding:7px 15px; border:1.8px solid var(--goo-border); border-radius:18px 16px 20px 15px / 16px 19px 14px 18px; outline:none; color:var(--text-sub, var(--senior-text-sub)); background:var(--goo-item-bg); box-shadow:0 2px 0 var(--goo-item-shadow); font-size:14px; white-space:nowrap; text-decoration:none; transition:color .2s ease, border-color .2s ease, transform .2s ease; }
.gooey-nav__item:hover { color:var(--goo-hover-text); border-color:var(--goo-border-hover); transform:translateY(-1px); }
.gooey-nav__item:focus-visible { box-shadow:0 0 0 3px var(--goo-focus); }
.gooey-nav__item.is-active { color:var(--goo-active-text); border-color:transparent; background:transparent; box-shadow:none; }
.gooey-nav__icon { flex:0 0 auto; font-size:18px; }
@keyframes gooey-particle { 0% { opacity:1; transform:rotate(0deg) translate(var(--start-x),var(--start-y)); animation-timing-function:cubic-bezier(.55,0,1,.45); } 70% { opacity:1; transform:rotate(calc(var(--rotate) * .5)) translate(calc(var(--end-x) * 1.2),calc(var(--end-y) * 1.2)); animation-timing-function:ease; } 85% { opacity:1; transform:rotate(calc(var(--rotate) * .66)) translate(var(--end-x),var(--end-y)); } 100% { opacity:1; transform:rotate(calc(var(--rotate) * 1.2)) translate(calc(var(--end-x) * .5),calc(var(--end-y) * .5)); } }
@keyframes gooey-point { 0% { opacity:0; transform:scale(0); animation-timing-function:cubic-bezier(.55,0,1,.45); } 25% { transform:scale(calc(var(--scale) * .25)); } 38% { opacity:1; } 65%,85% { opacity:1; transform:scale(var(--scale)); } 100% { opacity:0; transform:scale(0); } }
</style>
