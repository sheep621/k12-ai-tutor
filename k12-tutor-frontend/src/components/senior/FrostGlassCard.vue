<!--
  通用卡片 — 根据学段自动切换风格
  - stage4 高中：磨砂玻璃 + 科技装饰括号 + 流光线
  - stage3 初中：手绘绿框 + 不规则圆角 + 微白底
-->
<template>
  <section
    class="frost-card"
    :class="{ clickable: props.clickable, 'junior-style': isJunior, 'projector-frame': isJunior && props.projectorFrame }"
    @click="$emit('click')"
  >
    <template v-if="!isJunior">
      <div class="border-text-frame" :class="subjectBorderClass" aria-hidden="true">
        <span class="border-text border-text-top">{{ borderTextFor(0) }}</span>
        <span class="border-text border-text-right">{{ borderTextFor(1) }}</span>
        <span class="border-text border-text-bottom">{{ borderTextFor(2) }}</span>
        <span class="border-text border-text-left">{{ borderTextFor(3) }}</span>
        <i class="border-corner border-corner-tl">·</i>
        <i class="border-corner border-corner-tr">·</i>
        <i class="border-corner border-corner-bl">·</i>
        <i class="border-corner border-corner-br">·</i>
      </div>
    </template>
    <slot />
  </section>
</template>

<script setup>
import { computed, getCurrentInstance } from 'vue'
import { useUserStore } from '@/stores/user'
import wanghaichaoText from '@/assets/senior-border/wanghaichao.txt?raw'
import chunjianghuayueyeText from '@/assets/senior-border/chunjianghuayueye.txt?raw'
import shudaonanText from '@/assets/senior-border/shudaonan.txt?raw'
import guoqinlunText from '@/assets/senior-border/guoqinlun.txt?raw'
import shishuoText from '@/assets/senior-border/shishuo.txt?raw'
import mathFormulaText from '@/assets/senior-border/math.txt?raw'
import physicsFormulaText from '@/assets/senior-border/physics.txt?raw'
import historyTimelineText from '@/assets/senior-border/history.txt?raw'
import artificialIntelligenceFormulaText from '@/assets/senior-border/artificial-intelligence.txt?raw'

const props = defineProps({
  clickable: { type: Boolean, default: false },
  projectorFrame: { type: Boolean, default: true }
})
defineEmits(['click'])

const userStore = useUserStore()
const isJunior = computed(() => userStore.stage === 3)

// Use Vue's stable instance id so each visible card gets a deterministic
// position in the source sequence after route changes and subject switches.
const borderCardIndex = getCurrentInstance()?.uid || 0

const cleanText = (text) => text.replace(/\s+/g, ' ').trim()
const lines = (text) => text
  .split(/\r?\n/)
  .map(line => cleanText(line))
  .filter(Boolean)

const chineseTexts = [
  wanghaichaoText,
  chunjianghuayueyeText,
  shudaonanText,
  guoqinlunText,
  shishuoText
].map(cleanText)

const englishTexts = [
  'Knowledge grows when you ask questions.',
  'Learn a little every day.',
  'Practice makes progress.',
  'Every idea can become a discovery.',
  'Read carefully and think deeply.',
  'Small steps lead to big goals.',
  'Curiosity opens the door to learning.',
  'Your effort changes what you can do.'
]

const pythonTexts = [
  'def sum_numbers(numbers): return sum(numbers)',
  'def average(numbers): return sum(numbers) / len(numbers)',
  'def is_even(number): return number % 2 == 0',
  'def factorial(n): return 1 if n <= 1 else n * factorial(n - 1)',
  'def find_max(numbers): return max(numbers)',
  'def count_words(text): return len(text.split())',
  'numbers = [1, 2, 3, 4]; print(sum_numbers(numbers))',
  'scores = [88, 92, 76]; print(average(scores))',
  'for number in range(1, 6): print(number * number)',
  'name = "Python"; print(f"Hello, {name}!")'
]

const subjectBorderClass = computed(() => {
  const subject = userStore.currentSubject || ''
  if (subject.includes('\u8bed\u6587')) return 'subject-border-chinese'
  if (subject.includes('\u6570\u5b66')) return 'subject-border-math'
  if (subject.includes('\u82f1\u8bed')) return 'subject-border-english'
  if (subject.includes('\u7269\u7406')) return 'subject-border-physics'
  if (subject.includes('\u5386\u53f2')) return 'subject-border-history'
  if (userStore.stage === 4 && subject.includes('\u4eba\u5de5\u667a\u80fd')) return 'subject-border-artificial-intelligence'
  if (subject.includes('\u4fe1\u606f\u79d1\u6280')) return 'subject-border-technology'
  return 'subject-border-default'
})

const borderItems = computed(() => {
  const subject = userStore.currentSubject || ''
  let items = ['K12 AI Tutor']
  if (subject.includes('\u8bed\u6587')) items = chineseTexts
  if (subject.includes('\u6570\u5b66')) items = lines(mathFormulaText)
  if (subject.includes('\u82f1\u8bed')) items = englishTexts
  if (subject.includes('\u7269\u7406')) items = lines(physicsFormulaText)
  if (subject.includes('\u5386\u53f2')) items = lines(historyTimelineText)
  if (userStore.stage === 4 && subject.includes('\u4eba\u5de5\u667a\u80fd')) items = lines(artificialIntelligenceFormulaText)
  if (subject.includes('\u4fe1\u606f\u79d1\u6280')) items = pythonTexts
  return items
})

const uniqueLines = (text) => [...new Set(lines(text))]

const shuffledFormulaEdges = computed(() => {
  const subject = userStore.currentSubject || ''
  if (subject.includes('\u6570\u5b66')) {
    const formulas = uniqueLines(mathFormulaText)
    return Array.from({ length: 4 }, () => shuffle(formulas).join('  ·  '))
  }
  if (subject.includes('\u7269\u7406')) {
    const formulas = uniqueLines(physicsFormulaText)
    return Array.from({ length: 4 }, () => shuffle(formulas).join('  ·  '))
  }
  if (userStore.stage === 4 && subject.includes('\u4eba\u5de5\u667a\u80fd')) {
    const formulas = uniqueLines(artificialIntelligenceFormulaText)
    return Array.from({ length: 4 }, () => shuffle(formulas).join('  ·  '))
  }
  return []
})

function shuffle(values) {
  const result = [...values]
  for (let i = result.length - 1; i > 0; i -= 1) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[result[i], result[j]] = [result[j], result[i]]
  }
  return result
}

function sequentialEdgeText(items, edgeOffset) {
  const start = (borderCardIndex * 4 + edgeOffset) % items.length
  const result = []
  let cursor = start
  let length = 0
  while (length < 900) {
    const item = cleanText(items[cursor])
    result.push(item)
    length += item.length + 3
    cursor = (cursor + 1) % items.length
  }
  return result.join('  ·  ')
}

const borderTextFor = (edgeOffset) => {
  const subject = userStore.currentSubject || ''
  if (subject.includes('\u6570\u5b66') || subject.includes('\u7269\u7406')) {
    return shuffledFormulaEdges.value[edgeOffset] || ''
  }
  return sequentialEdgeText(borderItems.value, edgeOffset)
}

</script>

<style scoped lang="scss">
.frost-card {
  position: relative;
  --border-text-depth: 12px;
  background: transparent;
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: none;
  border-radius: 14px;
  padding: 18px 20px;
  overflow: hidden;
  isolation: isolate;
  transition: all 0.3s ease;
  box-shadow: none;

  &:hover {
    box-shadow: 0 0 24px rgba(0, 174, 255, 0.22), 0 0 48px rgba(0, 174, 255, 0.08);
    transform: translateY(-2px);
  }
}

.frost-card::before {
  content: '';
  position: absolute;
  inset: 0;
  z-index: 0;
  background: var(--senior-bg-glass-card, rgba(255, 255, 255, 0.30));
  backdrop-filter: blur(16px);
  -webkit-backdrop-filter: blur(16px);
  mask-image:
    linear-gradient(to bottom, transparent 0, #000 var(--border-text-depth), #000 calc(100% - var(--border-text-depth)), transparent 100%),
    linear-gradient(to right, transparent 0, #000 var(--border-text-depth), #000 calc(100% - var(--border-text-depth)), transparent 100%);
  mask-composite: intersect;
  -webkit-mask-image:
    linear-gradient(to bottom, transparent 0, #000 var(--border-text-depth), #000 calc(100% - var(--border-text-depth)), transparent 100%),
    linear-gradient(to right, transparent 0, #000 var(--border-text-depth), #000 calc(100% - var(--border-text-depth)), transparent 100%);
  -webkit-mask-composite: source-in;
  pointer-events: none;
}

.border-text-frame {
  position: absolute;
  inset: 0;
  z-index: 1;
  overflow: hidden;
  color: var(--senior-primary, #1689ff);
  opacity: .26;
  pointer-events: none;
  font-size: 9px;
  font-weight: 700;
  line-height: 1;
  letter-spacing: .02em;
}

.border-text {
  position: absolute;
  display: block;
  overflow: hidden;
  white-space: nowrap;
  max-width: calc(100% - (var(--border-text-depth) * 2));
}

.border-text-top,
.border-text-bottom {
  right: var(--border-text-depth);
  left: var(--border-text-depth);
  text-align: left;
  text-overflow: clip;
}

.border-text-top { top: 0; }
.border-text-bottom { bottom: 0; transform: rotate(180deg); }

.border-text-right,
.border-text-left {
  top: var(--border-text-depth);
  bottom: var(--border-text-depth);
  writing-mode: vertical-rl;
  text-orientation: mixed;
  text-align: start;
}

.border-text-right { right: 0; }
.border-text-left { left: 0; transform: rotate(180deg); }

.border-corner {
  position: absolute;
  display: grid;
  width: var(--border-text-depth);
  height: var(--border-text-depth);
  place-items: center;
  font-size: 12px;
  font-style: normal;
  line-height: 1;
}

.border-corner-tl { top: 0; left: 0; }
.border-corner-tr { top: 0; right: 0; }
.border-corner-bl { bottom: 0; left: 0; }
.border-corner-br { right: 0; bottom: 0; }

.border-text-frame.subject-border-chinese {
  font-family: 'FZCaoShu-S09S', 'STXingkai', 'FZShuTi', 'KaiTi', cursive;
  font-style: italic;
}

.border-text-frame.subject-border-physics {
  font-family: 'Segoe Print', 'Comic Sans MS', 'KaiTi', cursive;
}

.border-text-frame.subject-border-history {
  font-family: 'STKaiti', 'KaiTi', 'SimKai', serif;
}

.border-text-frame.subject-border-math,
.border-text-frame.subject-border-english,
.border-text-frame.subject-border-artificial-intelligence,
.border-text-frame.subject-border-technology {
  font-family: 'Segoe UI', 'Microsoft YaHei', sans-serif;
}

.frost-card > :not(.border-text-frame) {
  position: relative;
  z-index: 2;
}

// 初中手绘风格
.frost-card.junior-style {
  background: rgba(255, 255, 255, 0.30);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
  border: 0;
  border-radius: 0;
  box-shadow: none;
  isolation: isolate;
  overflow: visible;

  &::before { display: none; }

  &::after {
    position: absolute;
    inset: 0;
    z-index: 0;
    border: 2px solid rgba(82, 196, 26, 0.54);
    border-radius: 8px 11px 9px 13px / 11px 8px 13px 9px;
    content: '';
    pointer-events: none;
    transform: rotate(0.08deg);
  }

  &:hover {
    box-shadow: 0 4px 0 rgba(82, 196, 26, 0.10), 0 8px 20px rgba(82, 196, 26, 0.08);
    transform: translateY(-2px);
  }
}

// The junior resource page uses the two paper pages as its only outer frame.
.frost-card.junior-style.resource-shell {
  background: transparent;
  box-shadow: none;

  &::after { display: block; }
}

// 初中资源、辅导、练习和评估页使用投影幕布边框；路径页通过 projector-frame=false 保持原样。
.frost-card.junior-style.projector-frame::after {
  display: block;
  inset: 0;
  border: 0;
  border-radius: 0;
  background: url('@/assets/images/junior-projector-screen-frame.png') center / 100% 100% no-repeat;
  opacity: .54;
  transform: none;
}

// The projector roll and side rails are part of the visual frame, so the
// content needs a matching safe area instead of sitting underneath them.
.frost-card.junior-style.projector-frame {
  background: transparent;
  padding: 58px 7% 42px;
}

.frost-card.junior-style.projector-frame:hover {
  box-shadow: none;
  transform: none;
}


.clickable {
  cursor: pointer;
}

</style>
