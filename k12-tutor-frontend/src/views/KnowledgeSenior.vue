<template>
  <div class="knowledge-senior-page" :class="{ 'junior-knowledge-page': userStore.stage === 3 }">
    <FrostGlassCard class="tutor-combined-card">
      <section class="tutor-settings-panel">
      <section class="setting-section">
        <div class="section-title">
          <el-icon><Operation /></el-icon>
          <span>学习模式</span>
        </div>
        <div class="mode-grid">
          <button
            v-for="item in modes"
            :key="item.value"
            class="mode-card"
            :class="{ active: activeMode === item.value }"
            type="button"
            @click="activeMode = activeMode === item.value ? '' : item.value"
          >
            <span>{{ item.label }}</span>
            <small>{{ item.desc }}</small>
          </button>
        </div>
      </section>

      <section class="setting-section">
        <div class="section-title">
          <el-icon><SetUp /></el-icon>
          <span>讲解风格</span>
        </div>
        <div class="style-row">
          <button
            v-for="item in styles"
            :key="item"
            class="style-chip"
            :class="{ active: activeStyle === item }"
            type="button"
            @click="activeStyle = activeStyle === item ? '' : item"
          >
            {{ item }}
          </button>
        </div>
      </section>

      <section class="setting-section quick-section">
        <div class="section-title">
          <el-icon><ChatDotRound /></el-icon>
          <span>快速提问</span>
        </div>
        <button
          v-for="item in quickQuestions"
          :key="item"
          class="quick-card"
          type="button"
          @click="askQuick(item)"
        >
          {{ item }}
        </button>
      </section>

      </section>

      <section class="tutor-chat-panel">
      <AgentChatPanel
        ref="chatPanelRef"
        title="智能辅导"
        agent-type="tutor"
        :starter="starterText"
        hide-header
        hide-voice
        placeholder="请输入你的问题，如：这道题为什么要这样设未知数？"
      />
      </section>
    </FrostGlassCard>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ChatDotRound, Operation, SetUp } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import AgentChatPanel from '@/components/senior/AgentChatPanel.vue'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'
import { useStudyTimer } from '@/composables/useStudyTimer'

const userStore = useUserStore()
useStudyTimer('knowledge')

const chatPanelRef = ref(null)
const activeMode = ref('')
const activeStyle = ref('')

const modes = [
  { value: 'question', label: '问题答疑', desc: '先定位问题，再分步讲解' },
  { value: 'review', label: '错题复盘', desc: '找错因、补漏洞、练同类' },
  { value: 'topic', label: '专题学习', desc: '按知识链路系统梳理' },
  { value: 'sprint', label: '考前冲刺', desc: '抓重点、提效率、稳得分' }
]

const styles = ['分步引导', '严谨推导', '简洁总结', '同类迁移']

const quickQuestions = [
  '请讲解我正在卡住的知识点',
  '请帮我分析一道错题的原因',
  '请给我一个专题学习计划',
  '请总结这个题型的解题方法',
  '请用追问方式引导我思考'
]

const starterText = computed(() => {
  return `当前您选择的是“智能辅导”页面。

智能辅导是一个和智能体对话解决学习问题的页面。

在智能辅导中，您可以发送任何问题给智能体，智能体会为您详细解答。建议把问题说清楚：当前学科、题目条件、你已经想到哪一步、具体卡在哪里。`
})

function buildPrompt(text) {
  const context = []
  context.push(`当前学科：${userStore.currentSubject}`)
  if (activeMode.value) context.push(`学习模式：${modes.find(item => item.value === activeMode.value)?.label}`)
  if (activeStyle.value) context.push(`期望风格：${activeStyle.value}`)
  return `${context.join('；')}\n\n${text}`
}

function askQuick(text) {
  chatPanelRef.value?.send(buildPrompt(text))
}
</script>

<style scoped lang="scss">
.knowledge-senior-page :deep(.frost-card::before) {
  background: rgba(232, 244, 255, 0.3);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}

/* 高中智能辅导欢迎态仅保留图标与文案，不使用内部卡片容器。 */
.knowledge-senior-page:not(.junior-knowledge-page) :deep(.agent-starter) {
  padding: 0;
  border: 0;
  border-radius: 0;
  background: transparent;
}
.knowledge-senior-page {
  height: calc(100vh - 160px);
  padding: 0 16px 28px;
}

.tutor-combined-card {
  height: 100%;
  display: grid;
  grid-template-columns: 310px minmax(0, 1fr);
  gap: 18px;
  overflow: hidden;
}

.tutor-settings-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 0;
  overflow-y: auto;
  padding-right: 4px;
}

.tutor-chat-panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
  padding-left: 18px;
  border-left: 1px solid var(--senior-border-soft);
}

.tutor-chat-panel :deep(.agent-chat) {
  flex: 1;
  min-height: 0;
}

/* 智能辅导欢迎区保持无框展示，避免与外层大卡片形成双重边框。 */
.knowledge-senior-page:not(.junior-knowledge-page) .tutor-chat-panel :deep(.agent-starter) {
  border: 0;
}

.knowledge-senior-page:not(.junior-knowledge-page) .tutor-chat-panel :deep(.starter-logo-row) {
  justify-content: center;
  text-align: center;
  margin-top: 16px;
}

.knowledge-senior-page:not(.junior-knowledge-page) .tutor-chat-panel :deep(.starter-logo-row p) {
  display: none;
}

.knowledge-senior-page:not(.junior-knowledge-page) .tutor-chat-panel :deep(.agent-input-bar) {
  border-top: 0;
}

.junior-knowledge-page {
  height: calc(100vh - 160px);
  padding: 0;
}

.junior-knowledge-page .tutor-combined-card {
  padding-top: 30px !important;
}

.settings-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--senior-border-soft);
}

.settings-kicker {
  color: var(--senior-primary);
  font-size: 11px;
  font-weight: 900;
  letter-spacing: .04em;
}

.settings-head h2 {
  margin: 4px 0 6px;
  color: var(--senior-text-main);
  font-size: 22px;
}

.settings-head p {
  margin: 0;
  color: var(--senior-text-sub);
  font-size: 12px;
  line-height: 1.7;
}

.setting-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.section-title {
  display: flex;
  align-items: center;
  gap: 7px;
  color: var(--senior-text-main);
  font-size: 13px;
  font-weight: 900;
}

.section-title .el-icon {
  color: var(--senior-primary);
}

.subject-card {
  display: grid;
  grid-template-columns: auto 1fr;
  gap: 10px;
  align-items: center;
  padding: 12px;
  border-radius: 12px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
}

.subject-emoji {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--subject-color);
  box-shadow: 0 10px 24px rgba(22,137,255,0.16);
  font-size: 21px;
}

.subject-card strong {
  color: var(--senior-text-main);
  font-size: 15px;
}

.subject-card p {
  margin: 3px 0 0;
  color: var(--senior-text-sub);
  font-size: 11px;
  line-height: 1.5;
}

.mode-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.mode-card,
.quick-card,
.style-chip {
  border: 1px solid rgba(22,137,255,0.24);
  background: rgba(255,255,255,0.30);
  color: var(--senior-text-main);
  cursor: pointer;
  transition: all .18s ease;
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
}

.mode-card {
  min-height: 70px;
  border-radius: 12px;
  padding: 10px;
  text-align: left;
}

.mode-card span {
  display: block;
  font-weight: 900;
  font-size: 13px;
}

.mode-card small {
  display: block;
  margin-top: 5px;
  color: var(--senior-text-sub);
  font-size: 11px;
  line-height: 1.45;
}

.style-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.style-chip {
  border-radius: 999px;
  padding: 7px 11px;
  font-size: 12px;
  font-weight: 800;
}

.mode-card:hover,
.quick-card:hover,
.style-chip:hover,
.mode-card.active,
.style-chip.active {
  transform: translateY(-1px);
  border-color: var(--senior-border-glow);
  box-shadow: 0 8px 20px rgba(22,137,255,0.16);
  color: var(--senior-primary);
}

.quick-section {
  min-height: 0;
  overflow-y: auto;
  padding-right: 2px;
}

.quick-card {
  width: 100%;
  border-radius: 10px;
  padding: 10px 12px;
  text-align: left;
  font-size: 12px;
  font-weight: 800;
}

@media (max-width: 980px) {
  .knowledge-senior-page {
    height: auto;
  }

  .tutor-combined-card {
    grid-template-columns: 1fr;
    height: auto;
    min-height: 620px;
  }

  .tutor-chat-panel {
    min-height: 420px;
    padding: 18px 0 0;
    border-top: 1px solid var(--senior-border-soft);
    border-left: 0;
  }
}
</style>
