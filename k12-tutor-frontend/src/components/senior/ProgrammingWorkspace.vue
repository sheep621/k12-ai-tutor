<template>
  <div class="programming-workspace" :class="{ 'is-junior': userStore.stage === 3 }">
    <aside class="workspace-pane problem-pane">
      <div class="pane-scroll">
        <div class="workspace-kicker">{{ cleanSectionTitle(task.chapter) || '当前教材章节' }}</div>
        <div class="problem-title-row">
          <h2>{{ cleanSectionTitle(task.title) || '编程任务' }}</h2>
          <el-tag size="small" :type="isPractice ? 'warning' : 'success'">
            {{ isPractice ? '编程练习' : '代码演示' }}
          </el-tag>
        </div>
        <p class="problem-description">{{ task.description || '请阅读题目要求，在中间编辑代码并在右侧查看运行结果。' }}</p>

        <section class="problem-section">
          <h3>题目要求</h3>
          <p>{{ problem.statement || task.description || '暂无题目说明' }}</p>
        </section>
        <section v-if="problem.inputFormat" class="problem-section">
          <h3>输入</h3>
          <p>{{ problem.inputFormat }}</p>
        </section>
        <section v-if="problem.outputFormat" class="problem-section">
          <h3>输出</h3>
          <p>{{ problem.outputFormat }}</p>
        </section>
        <section v-if="problem.examples?.length" class="problem-section">
          <h3>示例</h3>
          <article v-for="(example, index) in problem.examples" :key="index" class="example-block">
            <strong>示例 {{ index + 1 }}</strong>
            <code>输入：{{ example.input || '(空)' }}</code>
            <code>输出：{{ example.output || '(空)' }}</code>
            <p v-if="example.explanation">{{ example.explanation }}</p>
          </article>
        </section>
        <section v-if="isPractice && executableTests.length" class="problem-section">
          <h3>自动测试</h3>
          <p>运行后将自动核对 {{ executableTests.length }} 个标准输出测试用例。</p>
        </section>
        <section v-if="isPractice && task.hints?.length" class="problem-section hint-section">
          <h3>编程提示</h3>
          <p v-for="(hint, index) in task.hints" :key="index">{{ index + 1 }}. {{ hint }}</p>
        </section>
        <section v-if="!isPractice && task.adjustmentHint" class="problem-section hint-section">
          <h3>调整代码看效果</h3>
          <p>{{ task.adjustmentHint }}</p>
        </section>
      </div>
      <div class="pane-actions">
        <el-button v-if="referenceUrl" text type="primary" @click="openReference">查看参考题来源</el-button>
        <el-button @click="emit('back')">返回练习集合</el-button>
      </div>
    </aside>

    <section class="workspace-pane code-pane">
      <header class="pane-header">
        <div>
          <strong>代码编辑</strong>
          <span class="language-label">{{ displayLanguage }}</span>
        </div>
        <el-button text @click="copyCode">复制代码</el-button>
      </header>
      <div ref="editorViewport" class="editor-viewport">
        <pre class="highlight-layer" :style="highlightStyle"><code v-html="highlightedCode" /></pre>
        <textarea
          ref="editorInput"
          v-model="code"
          class="code-input"
          spellcheck="false"
          aria-label="代码编辑器"
          placeholder="# 在这里编写 Python 代码"
          @scroll="syncScroll"
          @keydown.tab.prevent="onTab"
        />
      </div>
      <div class="code-footer">
        <label class="stdin-label" for="program-stdin">标准输入</label>
        <el-input id="program-stdin" v-model="stdin" type="textarea" :rows="2" placeholder="程序 input() 读取的内容，多行用换行分隔" />
        <div class="code-actions">
          <el-button @click="resetCode">重置代码</el-button>
          <el-button type="primary" :loading="running" @click="run">运行代码</el-button>
        </div>
      </div>
    </section>

    <aside class="workspace-pane result-pane">
      <header class="pane-header">
        <div>
          <strong>运行结果</strong>
          <span v-if="output" class="run-status" :class="{ failed: output.exitCode !== 0 }">
            {{ output.exitCode === 0 ? '运行成功' : '运行失败' }} · {{ output.timeMs }}ms
          </span>
        </div>
        <span class="result-counter">{{ testResults.length }}/{{ executableTests.length }} 测试</span>
      </header>
      <div class="result-scroll">
        <div v-if="running" class="empty-result running-result">正在运行代码，请稍候...</div>
        <div v-else-if="!output && !testResults.length" class="empty-result">运行代码后，结果会显示在这里</div>
        <pre v-if="output?.stdout" class="stdout">{{ output.stdout }}</pre>
        <pre v-if="output?.stderr" class="stderr">{{ output.stderr }}</pre>
        <div v-if="output && !output.stdout && !output.stderr" class="empty-result">程序没有输出</div>
        <article v-for="(item, index) in testResults" :key="index" class="test-result" :class="{ passed: item.passed }">
          <strong>{{ item.passed ? '通过' : '未通过' }} · {{ item.name }}</strong>
          <span>期望：{{ item.expected || '(空输出)' }}</span>
          <span>实际：{{ item.actual || '(空输出)' }}</span>
        </article>
      </div>
      <el-button v-if="completed" class="completed-button" type="success" @click="emit('completed')">
        已完成，返回继续学习
      </el-button>
    </aside>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import hljs from 'highlight.js/lib/core'
import python from 'highlight.js/lib/languages/python'
import 'highlight.js/styles/github-dark.css'
import { runCode, runCodeTests } from '@/api/code'
import { getResourceDetail } from '@/api/resource'
import { markJuniorProgress } from '@/api/junior'
import { markJuniorPracticeDone } from '@/composables/useJuniorLearningPlan'
import { useUserStore } from '@/stores/user'

hljs.registerLanguage('python', python)

const props = defineProps({
  task: { type: Object, default: () => ({}) },
  resourceId: { type: [String, Number], default: '' },
  workflow: { type: [Boolean, String, Number], default: false },
  resourceKey: { type: String, default: '' },
  planStep: { type: String, default: '' }
})
const emit = defineEmits(['back', 'completed'])
const userStore = useUserStore()

const task = ref({})
const code = ref('')
const initialCode = ref('')
const stdin = ref('')
const output = ref(null)
const running = ref(false)
const completed = ref(false)
const testResults = ref([])
const editorViewport = ref(null)
const editorScrollTop = ref(0)
const editorScrollLeft = ref(0)

const isPractice = computed(() => task.value.mode === 'practice')
const problem = computed(() => task.value.problem && typeof task.value.problem === 'object' ? task.value.problem : {})
const referenceUrl = computed(() => task.value.reference?.url || '')
const tests = computed(() => normalizeTests(task.value.tests))
// 演示任务中的 tests 描述的是“修改代码后可观察的场景”，不是对完整示例代码的判题用例。
const executableTests = computed(() => isPractice.value ? tests.value.filter(item => !item.informational) : [])
const language = computed(() => String(task.value.language || 'python').trim().toLowerCase())
const isPython = computed(() => language.value === 'python' || language.value === 'py')
const displayLanguage = computed(() => isPython.value ? 'python' : (task.value.language || '未知语言'))
const highlightedCode = computed(() => {
  try {
    return isPython.value
      ? hljs.highlight(code.value || '', { language: 'python' }).value
      : escapeHtml(code.value || '')
  } catch {
    return escapeHtml(code.value || '')
  }
})
const highlightStyle = computed(() => ({
  transform: 'translate(' + (-editorScrollLeft.value) + 'px, ' + (-editorScrollTop.value) + 'px)'
}))

function normalizeTests(raw) {
  if (!Array.isArray(raw)) return []
  return raw.map((item, index) => typeof item === 'string'
    ? { name: item, input: '', expectedOutput: '', informational: true }
    : {
        name: item.name || `测试 ${index + 1}`,
        input: String(item.input ?? ''),
        expectedOutput: String(item.expectedOutput ?? item.expected ?? ''),
        informational: item.expectedOutput == null && item.expected == null
      })
}

function escapeHtml(value) {
  return value.replace(/[&<>"']/g, character => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[character]))
}

function parseContent(resource) {
  let content = resource?.content || resource || {}
  try { content = typeof content === 'string' ? JSON.parse(content) : content } catch { content = {} }
  return {
    ...content,
    title: content.title || resource?.title || '',
    chapter: content.chapter || resource?.topic || '',
    description: content.description || resource?.topic || '',
    reference: content.reference || {}
  }
}

function cleanSectionTitle(value) {
  return String(value || '').trim().replace(/\s*[：:]\s*(?=\d+(?:\.\d+)*\b).*$/, '').trim()
}

function applyTask(raw) {
  const next = parseContent(raw || {})
  const mode = next.mode || (next.completeCode ? 'demo' : 'practice')
  const starter = mode === 'demo' ? (next.completeCode || next.starterCode || '') : (next.starterCode || '')
  task.value = { ...next, mode }
  code.value = starter
  initialCode.value = starter
  output.value = null
  testResults.value = []
  completed.value = false
}

async function loadResourceTask() {
  if (!props.resourceId) return
  try { applyTask(await getResourceDetail(props.resourceId)) } catch { /* 请求拦截器已提示 */ }
}

function normalizeOutput(value) { return String(value ?? '').replace(/\r\n/g, '\n').trim() }

function onTab(event) {
  const element = event.target
  const start = element.selectionStart
  const end = element.selectionEnd
  code.value = code.value.slice(0, start) + '  ' + code.value.slice(end)
  requestAnimationFrame(() => { element.selectionStart = element.selectionEnd = start + 2 })
}

function syncScroll() {
  // The transparent textarea owns scrolling; the highlighted layer follows it.
  const element = editorViewport.value?.querySelector('.code-input')
  if (element) {
    editorScrollTop.value = element.scrollTop
    editorScrollLeft.value = element.scrollLeft
  }
}

function resetCode() {
  code.value = initialCode.value
  stdin.value = ''
  output.value = null
  testResults.value = []
  completed.value = false
}

async function run() {
  if (!isPython.value) {
    ElMessage.warning('该历史资源不是 Python 编程资源，请重新生成后再运行')
    return
  }
  if (!code.value.trim()) {
    ElMessage.warning('请先编写代码')
    return
  }
  running.value = true
  output.value = null
  testResults.value = []
  try {
    const cases = executableTests.value
    if (cases.length) {
      const batchResults = await runCodeTests({
        language: language.value,
        code: code.value,
        tests: cases.map(test => ({ name: test.name, stdin: test.input }))
      })
      if (!Array.isArray(batchResults) || !batchResults.length) throw new Error('运行服务未返回测试结果')
      batchResults.forEach((item, index) => {
        const test = cases[index]
        const result = item?.result
        if (!result) throw new Error(`${item?.name || test?.name || '测试'}未返回执行结果`)
        const actual = normalizeOutput(result.stdout)
        const expected = normalizeOutput(test.expectedOutput)
        testResults.value.push({ name: item.name || test.name, actual, expected, passed: result.exitCode === 0 && actual === expected })
        output.value = result
      })
    } else {
      output.value = await runCode({ language: language.value, code: code.value, stdin: stdin.value })
    }
    const allPassed = output.value?.exitCode === 0 && (!cases.length || testResults.value.every(item => item.passed))
    if (cases.length) ElMessage[allPassed ? 'success' : 'warning'](allPassed ? '全部测试通过' : '还有测试未通过，请继续修改代码')
    if (allPassed && props.planStep) {
      completed.value = await markJuniorPracticeDone(userStore, props.planStep)
    } else if (allPassed && props.workflow && props.resourceKey) {
      await markJuniorProgress({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject, kind: 'code', resourceKey: props.resourceKey })
      completed.value = true
    }
  } catch (error) {
    output.value = {
      stdout: '',
      stderr: error?.message || '代码运行失败，请稍后重试',
      exitCode: -1,
      timeMs: 0
    }
  } finally {
    running.value = false
  }
}

async function copyCode() {
  if (!navigator.clipboard?.writeText) {
    ElMessage.warning('当前浏览器不支持一键复制')
    return
  }
  await navigator.clipboard.writeText(code.value)
  ElMessage.success('代码已复制')
}

function openReference() {
  window.open(referenceUrl.value, '_blank', 'noopener,noreferrer')
}

watch(() => props.task, value => applyTask(value), { deep: true, immediate: true })
watch(() => props.resourceId, loadResourceTask)
onMounted(loadResourceTask)
</script>

<style scoped lang="scss">
.programming-workspace {
  display: grid;
  grid-template-columns: minmax(280px, .95fr) minmax(420px, 1.3fr) minmax(280px, .95fr);
  gap: 12px;
  height: 100%;
  min-height: 560px;
  color: var(--senior-text-main, #254c69);
}

.workspace-pane {
  min-width: 0;
  min-height: 0;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  border: 1px solid rgba(49,139,211,.25);
  border-radius: 8px;
  background: rgba(255,255,255,.48);
}

.pane-scroll,
.result-scroll {
  min-height: 0;
  overflow-y: auto;
  padding: 16px;
}

.pane-scroll { flex: 1; }
.workspace-kicker { color: #6b8ba2; font-size: 12px; margin-bottom: 8px; }
.problem-title-row { display: flex; align-items: flex-start; gap: 8px; justify-content: space-between; }
.problem-title-row h2 { margin: 0; font-size: 19px; line-height: 1.35; color: #1e4f78; }
.problem-description, .problem-section p { color: #54748b; font-size: 13px; line-height: 1.7; white-space: pre-wrap; }
.problem-description { margin: 9px 0 14px; }
.problem-section { margin-top: 14px; padding-top: 12px; border-top: 1px solid rgba(49,139,211,.14); }
.problem-section h3 { margin: 0 0 7px; font-size: 14px; color: #2a638e; }
.problem-section p { margin: 0; }
.example-block { display: grid; gap: 5px; margin-top: 8px; padding: 9px; border-radius: 6px; background: rgba(49,139,211,.08); }
.example-block strong { font-size: 12px; color: #2a638e; }
.example-block code { color: #314e63; font: 12px/1.5 Consolas, monospace; white-space: pre-wrap; }
.example-block p { font-size: 12px; margin: 2px 0 0; }
.hint-section { background: rgba(249,177,76,.09); padding: 10px; border-radius: 6px; border-top: 0; }
.hint-section p + p { margin-top: 5px; }
.pane-actions { display: flex; gap: 6px; padding: 10px 12px; border-top: 1px solid rgba(49,139,211,.14); flex-wrap: wrap; }

.pane-header { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 12px 14px; border-bottom: 1px solid rgba(49,139,211,.14); }
.pane-header strong { color: #1e4f78; font-size: 15px; }
.language-label, .run-status, .result-counter { margin-left: 8px; color: #6c8ba1; font-size: 12px; }
.run-status.failed { color: #c95c68; }
.editor-viewport { position: relative; flex: 1; min-height: 0; overflow: hidden; background: #1e1e2e; font: 14px/1.65 Consolas, 'Courier New', monospace; }
.highlight-layer { position: absolute; top: 0; left: 0; min-width: 100%; min-height: 100%; margin: 0; padding: 16px; box-sizing: border-box; white-space: pre; pointer-events: none; font: inherit; line-height: inherit; color: #f3f6fb; }
.highlight-layer code { color: inherit; font: inherit; }
.code-input { position: absolute; inset: 0; width: 100%; height: 100%; margin: 0; padding: 16px; box-sizing: border-box; resize: none; overflow: auto; border: 0; outline: 0; background: transparent; color: transparent; caret-color: #f5f7ff; font: inherit; line-height: inherit; white-space: pre; tab-size: 4; }
.code-input::selection { background: rgba(137,180,250,.35); }
:deep(.highlight-layer .hljs) { display: block; min-height: 100%; padding: 0; overflow: visible; color: #f3f6fb; background: transparent; }
:deep(.hljs-subst), :deep(.hljs-operator), :deep(.hljs-punctuation) { color: #d9e2f0; }
:deep(.hljs-meta), :deep(.hljs-meta .hljs-string) { color: #f38ba8; }
:deep(.hljs-type), :deep(.hljs-class .hljs-title), :deep(.hljs-title.class_) { color: #89dceb; }
:deep(.hljs-keyword), :deep(.hljs-selector-tag), :deep(.hljs-built_in) { color: #cba6f7; }
:deep(.hljs-string), :deep(.hljs-attr) { color: #a6e3a1; }
:deep(.hljs-number), :deep(.hljs-literal) { color: #fab387; }
:deep(.hljs-comment) { color: #7f849c; }
:deep(.hljs-title), :deep(.hljs-function) { color: #89b4fa; }
:deep(.hljs-variable), :deep(.hljs-params) { color: #f9e2af; }
.code-footer { padding: 10px 12px 12px; border-top: 1px solid rgba(49,139,211,.14); background: rgba(255,255,255,.52); }
.stdin-label { display: block; margin-bottom: 5px; color: #66849a; font-size: 12px; }
.code-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 8px; }

.result-pane { color: var(--senior-text-main, #254c69); }
.result-scroll {
  flex: 1;
  background: #1e1e2e;
  color: #dce7f4;
  font: 14px/1.65 Consolas, 'Courier New', monospace;
}
.empty-result { min-height: 120px; display: grid; place-items: center; color: #8294aa; text-align: center; }
.stdout, .stderr { margin: 0 0 10px; white-space: pre-wrap; overflow-wrap: anywhere; }
.stdout { color: #a6e3a1; }
.stderr { color: #f38ba8; }
.test-result { display: grid; gap: 4px; padding: 10px; margin-top: 8px; border-left: 3px solid #e06c75; background: rgba(224,108,117,.12); }
.test-result.passed { border-color: #98c379; background: rgba(152,195,121,.12); }
.test-result strong { color: #f1f5f9; }
.test-result span { color: #a9b8c9; white-space: pre-wrap; overflow-wrap: anywhere; }
.completed-button { margin: 0 12px 12px; }

/* 初中编程页保持三栏留白，避免代码编辑区与两侧内容视觉粘连。 */
.programming-workspace.is-junior {
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.45fr) minmax(0, 1fr);
  gap: 10px;
  overflow: hidden;
  background: rgba(248, 255, 248, .22);
}

.programming-workspace.is-junior .workspace-pane {
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
}

.programming-workspace.is-junior .pane-header,
.programming-workspace.is-junior .pane-actions,
.programming-workspace.is-junior .code-footer,
.programming-workspace.is-junior .problem-section {
  border-color: rgba(82, 168, 61, .22);
}

.programming-workspace.is-junior .pane-scroll,
.programming-workspace.is-junior .result-scroll {
  padding: 14px 16px;
  overscroll-behavior: contain;
}

.programming-workspace.is-junior .workspace-kicker,
.programming-workspace.is-junior .problem-section h3,
.programming-workspace.is-junior .pane-header strong {
  color: #368b31;
}

.programming-workspace.is-junior .problem-title-row h2 {
  color: var(--text-main);
}

.programming-workspace.is-junior .problem-description,
.programming-workspace.is-junior .problem-section p {
  color: var(--text-sub);
}

.programming-workspace.is-junior .result-pane {
  background: rgba(17, 24, 39, .96);
}

.programming-workspace.is-junior .code-pane .pane-header,
.programming-workspace.is-junior .result-pane .pane-header {
  background: #f8fff8;
  border-bottom-color: rgba(82, 168, 61, .22);
}

.programming-workspace.is-junior .result-pane .pane-header strong,
.programming-workspace.is-junior .result-pane .result-counter {
  color: #368b31;
}

.programming-workspace.is-junior .code-footer {
  background: rgba(248, 255, 248, .38);
}

@media (max-width: 1100px) {
  .programming-workspace { grid-template-columns: minmax(230px, .9fr) minmax(340px, 1.2fr) minmax(230px, .9fr); }
}
@media (max-width: 850px) {
  .programming-workspace { grid-template-columns: 1fr; height: auto; min-height: 0; }
  .workspace-pane { min-height: 360px; }
  .editor-viewport { min-height: 420px; }
  .result-pane { min-height: 300px; }
}
</style>
