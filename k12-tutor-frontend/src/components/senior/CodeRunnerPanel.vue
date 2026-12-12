<!--
  在线编程环境组件
  - 从 CodeLab.vue 抽取
  - 左侧模板列表 + 中间代码编辑区 + 右侧输入输出区
  - 支持 mode="template" 和 mode="debug" 两种模式
-->
<template>
  <div class="code-runner">
    <!-- 左: 模板列表 -->
    <aside class="tpl-side">
      <div class="side-title">📋 代码模板</div>
      <div v-loading="tplLoading" class="tpl-list">
        <div v-for="t in templates" :key="t.templateId" class="tpl-item"
          :class="{ active: t.templateId === curTplId }" @click="useTemplate(t)">
          <div class="tpl-name">{{ t.title }}</div>
          <div class="tpl-desc k-sub">{{ t.desc }}</div>
        </div>
        <el-empty v-if="!tplLoading && !templates.length" description="暂无模板" :image-size="60" />
      </div>
    </aside>

    <!-- 中: 编辑区 -->
    <div class="editor-panel">
      <div class="panel-head">
        <span class="panel-title">代码 {{ modeLabel }}</span>
        <span class="mode-hint k-sub">{{ modeHint }}</span>
        <el-button type="primary" size="small" :loading="running" @click="run">▶ 运行</el-button>
      </div>
      <textarea ref="editorRef" v-model="code" class="code-editor" spellcheck="false"
        @keydown.tab.prevent="onTab" placeholder="# 在这里编写 Python 代码..." />
      <div class="stdin-row">
        <span class="stdin-label k-sub">标准输入(可选):</span>
        <el-input v-model="stdin" size="small" placeholder="程序 input() 读取的内容" type="textarea" :rows="2" />
      </div>
    </div>

    <!-- 右: 输出面板 -->
    <div class="output-panel">
      <div class="panel-head">
        <span class="panel-title">📤 运行输出</span>
        <span v-if="output" class="time-badge" :class="{ err: output.exitCode !== 0 }">
          {{ output.exitCode === 0 ? '✔ 成功' : '✘ 出错' }} · {{ output.timeMs }}ms
        </span>
      </div>
      <div class="output-box">
        <template v-if="output">
          <pre v-if="output.stdout" class="out-std">{{ output.stdout }}</pre>
          <pre v-if="output.stderr" class="out-err">{{ output.stderr }}</pre>
          <div v-if="!output.stdout && !output.stderr" class="k-sub">(无输出)</div>
        </template>
        <div v-else class="k-sub out-hint">点击"运行"查看结果</div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { runCode, getCodeTemplates } from '@/api/code'

const props = defineProps({
  mode: { type: String, default: 'debug' }
})

const modeLabel = computed(() => props.mode === 'template' ? '编程练习' : '在线调试')
const modeHint = computed(() => props.mode === 'template'
  ? '选择代码模板开始练习，或自行编写代码。'
  : '自由编写和调试代码，支持标准输入和运行输出。')

const userStore = useUserStore()

const templates = ref([])
const tplLoading = ref(false)
const curTplId = ref(null)
const code = ref('# 你好, 世界!\nprint("Hello, AI World!")\n')
const stdin = ref('')
const running = ref(false)
const output = ref(null)
const editorRef = ref(null)

function onTab(e) {
  const el = e.target
  const start = el.selectionStart
  const end = el.selectionEnd
  code.value = code.value.slice(0, start) + '  ' + code.value.slice(end)
  requestAnimationFrame(() => { el.selectionStart = el.selectionEnd = start + 2 })
}

function useTemplate(t) {
  curTplId.value = t.templateId
  code.value = t.code || ''
  output.value = null
}

async function run() {
  if (!code.value.trim()) {
    ElMessage.warning('请先编写代码')
    return
  }
  running.value = true
  output.value = null
  try {
    output.value = await runCode({ language: 'python', code: code.value, stdin: stdin.value })
  } catch (e) { /* 拦截器已提示 */ } finally {
    running.value = false
  }
}

async function loadTemplates() {
  tplLoading.value = true
  try {
    templates.value = (await getCodeTemplates({ stage: userStore.stage })) || []
  } catch (e) { /* 拦截器已提示 */ } finally {
    tplLoading.value = false
  }
}

onMounted(loadTemplates)
</script>

<style scoped lang="scss">
.code-runner {
  display: grid;
  grid-template-columns: 200px 1fr 320px;
  gap: 14px;
  min-height: 450px;
}

.tpl-side {
  overflow: hidden;
  display: flex;
  flex-direction: column;
  padding: 12px;
  border-radius: 14px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
}

.side-title {
  font-weight: 800;
  margin-bottom: 10px;
  color: var(--senior-text-main);
}

.tpl-list {
  overflow-y: auto;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.tpl-item {
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  cursor: pointer;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.16);
  transition: all .18s ease;

  &:hover {
    border-color: var(--senior-border-glow);
    box-shadow: 0 8px 18px rgba(22,137,255,0.12);
    transform: translateY(-1px);
  }

  &.active {
    border-color: var(--senior-primary);
    box-shadow: 0 0 0 2px rgba(22,137,255,0.10);
  }
}

.tpl-name {
  font-weight: 700;
  font-size: 14px;
}

.tpl-desc {
  font-size: 12px;
  margin-top: 2px;
}

.editor-panel,
.output-panel {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 12px;
  border-radius: 14px;
  background: rgba(255,255,255,0.30);
  border: 1px solid rgba(80,125,180,0.18);
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
  flex-wrap: wrap;
  gap: 8px;
}

.mode-hint {
  flex: 1 1 100%;
  font-size: 12px;
  margin-top: -4px;
  margin-bottom: 0;
}

.panel-title {
  font-weight: 800;
  color: var(--senior-text-main);
}

.code-editor {
  flex: 1;
  width: 100%;
  resize: none;
  border: none;
  outline: none;
  background: #1e1e2e;
  color: #cdd6f4;
  border-radius: 12px;
  border: 1px solid rgba(255,255,255,0.08);
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.18) inset;
  font-family: Consolas, 'Courier New', monospace;
  font-size: 14px;
  line-height: 1.6;
  padding: 14px;
  tab-size: 4;
  min-height: 250px;
}

.stdin-row {
  margin-top: 10px;
}

.stdin-label {
  display: block;
  margin-bottom: 4px;
  font-size: 12px;
}

.time-badge {
  font-size: 12px;
  font-weight: 700;
  color: var(--senior-success);

  &.err {
    color: var(--senior-danger);
  }
}

.output-box {
  flex: 1;
  background: #14141f;
  border-radius: 12px;
  border: 1px solid rgba(255,255,255,0.08);
  padding: 14px;
  overflow-y: auto;
  font-family: Consolas, monospace;
  font-size: 13px;
  min-height: 200px;
}

.out-std {
  color: #a6e3a1;
  margin: 0;
  white-space: pre-wrap;
}

.out-err {
  color: #f38ba8;
  margin: 8px 0 0;
  white-space: pre-wrap;
}

.out-hint {
  color: #6c7086 !important;
}

@media (max-width: 1000px) {
  .code-runner {
    grid-template-columns: 1fr;
  }

  .code-editor {
    min-height: 250px;
  }

  .output-box {
    min-height: 150px;
  }
}
</style>
