<template>
  <div class="evaluation-senior-page" :class="{ 'junior-evaluation-page': userStore.stage === 3 }">
    <component :is="userStore.stage === 4 ? 'div' : FrostGlassCard" class="evaluation-card" :projector-frame="userStore.stage !== 3">
      <component :is="userStore.stage === 4 ? FrostGlassCard : 'section'" class="evaluation-agent-column">
        <AgentChatPanel
          ref="agentPanelRef"
          title="效果评估智能体"
          agent-type="evaluation"
          :starter="starterText"
          hide-input
          hide-header
        />

        <nav class="analysis-actions" aria-label="学习评估操作">
          <button
            v-for="action in analysisActions"
            :key="action.mode"
            type="button"
            :class="{ active: activeMode === action.mode }"
            :disabled="Boolean(analysisLoading)"
            @click="runAnalysis(action)"
          >
            <el-icon><component :is="action.icon" /></el-icon>
            <span>{{ action.label }}</span>
            <small>{{ action.desc }}</small>
          </button>
        </nav>
        <div v-if="activeMode === 'wrong' && wrongAnalysisReady" class="wrong-practice-action">
          <el-button type="primary" :loading="practiceLoading" @click="generateWrongPracticeNow">
            <el-icon><EditPen /></el-icon>
            根据错题分析生成一批新习题
          </el-button>
          <span>该练习独立于当前学习路径，不会改变章节推进状态。</span>
        </div>
        <div v-if="pathEvaluation" class="path-score-summary">
          <strong>当前路径 {{ pathEvaluation.pathScore }} 分</strong>
          <span>学习完成度 {{ pathEvaluation.completionScore }}%</span>
          <span>题目正确率 {{ pathEvaluation.accuracyScore }}%</span>
          <b :class="pathEvaluation.passed ? 'passed' : 'retry'">{{ pathEvaluation.passed ? '进入下一章节' : '重新规划当前章节' }}</b>
        </div>
      </component>

      <component :is="userStore.stage === 4 ? FrostGlassCard : 'section'" class="student-profile-panel">
        <div class="profile-scroll-area">
          <header class="profile-head">
            <div>
              <h2>当前章节学生画像</h2>
              <p>{{ state?.chapterTitle || userStore.currentSubject }} · {{ state?.textbook || '人教版教材' }}</p>
            </div>
            <el-tag :type="profile ? 'success' : 'info'">{{ profile ? '画像已生成' : '画像生成中' }}</el-tag>
          </header>

          <div v-if="profileLoading" class="profile-loading" v-loading="true">正在读取当前学科画像</div>
          <div v-else-if="profile" class="profile-content">
            <div class="profile-overview-grid">
              <section v-if="profileDimensions.length" class="profile-radar-stage">
                <div ref="profileRadarRef" class="profile-radar-chart" />
              </section>
              <section class="profile-summary">
                <span>画像综述</span>
                <p>{{ profile.summary || '当前画像已生成，可通过左侧评估智能体继续分析学习情况。' }}</p>
              </section>
            </div>

            <section v-if="profile.interests?.length" class="profile-interests">
              <span>学习兴趣</span>
              <div><el-tag v-for="item in profile.interests" :key="item" effect="plain">{{ item }}</el-tag></div>
            </section>

            <section class="dimension-section">
              <header><h3>能力维度</h3><span>当前学科独立画像</span></header>
              <div v-if="profileDimensions.length" class="dimension-grid">
                <article v-for="item in profileDimensions" :key="item.name">
                  <div class="dimension-title"><strong>{{ item.name }}</strong><b>{{ item.score }}<small>分</small></b></div>
                  <el-progress :percentage="item.score" :show-text="false" :stroke-width="6" />
                  <p>{{ item.comment || '继续学习后，画像会结合评估结果动态更新。' }}</p>
                </article>
              </div>
              <div v-else class="dimension-empty">当前画像暂无结构化维度，请通过左侧“学习评估”生成最新诊断。</div>
            </section>
          </div>
          <div v-else class="profile-empty">
            <h3>当前学科画像尚未生成</h3>
            <p>请先完成首次画像引导，生成结果会在这里展示。</p>
          </div>
        </div>
      </component>
    </component>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Aim, DataAnalysis, DataLine, EditPen, Warning } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import * as echarts from 'echarts'
import { useUserStore } from '@/stores/user'
import { getJuniorState } from '@/api/junior'
import { getProfile } from '@/api/profile'
import { generateWrongPractice, previewEvaluation, runEvaluation } from '@/api/evaluation'
import AgentChatPanel from '@/components/senior/AgentChatPanel.vue'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'
import { normalizeProfileDimensions } from '@/constants/profileDimensions'

const userStore = useUserStore()
const router = useRouter()
const agentPanelRef = ref(null)
const state = ref(null)
const profile = ref(null)
const profileLoading = ref(false)
const analysisLoading = ref('')
const activeMode = ref('')
const wrongAnalysisReady = ref(false)
const practiceLoading = ref(false)
const pathEvaluation = ref(null)
const profileRadarRef = ref(null)
let profileRadarChart = null
let profileRadarObserver = null
let radarRenderTimer = null
let timer = null

const analysisActions = [
  { mode: 'progress', label: '进度分析', desc: '分析路径与任务完成情况', icon: DataLine, prompt: '请分析我当前章节的学习进度和未完成任务。' },
  { mode: 'wrong', label: '错题分析', desc: '诊断错因和高频薄弱点', icon: Warning, prompt: '请分析我当前学科的错题、错因和薄弱知识点。' },
  { mode: 'gap', label: '差距分析', desc: '比较现状与章节目标', icon: Aim, prompt: '请分析我的当前能力与本章节学习目标之间的差距。' },
  { mode: 'overall', label: '学习评估', desc: '生成正式综合评估报告', icon: DataAnalysis, prompt: '请对我当前章节的学习情况进行正式综合评估。' }
]

const profileDimensions = computed(() => {
  return normalizeProfileDimensions(profile.value?.dimensions)
})

async function renderProfileRadar() {
  await nextTick()
  await new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)))
  const container = profileRadarRef.value
  if (!container || !profileDimensions.value.length) return
  profileRadarObserver?.observe(container)

  // The profile section is recreated when a subject changes. Dispose a chart
  // still attached to the old DOM node before drawing into the current panel.
  if (profileRadarChart && profileRadarChart.getDom() !== container) {
    profileRadarChart.dispose()
    profileRadarChart = null
  }
  if (!profileRadarChart) profileRadarChart = echarts.getInstanceByDom(container) || echarts.init(container)
  const dimensions = profileDimensions.value
  const isJunior = userStore.stage === 3
  const primary = isJunior ? '#00b96b' : '#318bd3'
  const primaryRgb = isJunior ? '0,185,107' : '49,139,211'
  const accentRgb = isJunior ? '82,168,61' : '79,70,229'
  profileRadarChart.setOption({
    tooltip: {
      trigger: 'item',
      appendToBody: true,
      backgroundColor: 'rgba(240, 248, 255, .94)',
      borderColor: `rgba(${primaryRgb}, .28)`,
      textStyle: { color: '#17324d', fontSize: 12 }
    },
    radar: {
      indicator: dimensions.map(item => ({ name: item.name, max: 100 })),
      radius: '66%',
      splitLine: { lineStyle: { color: [0.08, 0.16, 0.24, 0.32].map(alpha => `rgba(${primaryRgb},${alpha})`) } },
      splitArea: { areaStyle: { color: [`rgba(${primaryRgb},.02)`, `rgba(${accentRgb},.04)`] } },
      axisLine: { lineStyle: { color: `rgba(${primaryRgb},.20)` } },
      axisName: { color: '#637895', fontSize: 10 }
    },
    series: [{
      type: 'radar',
      data: [{
        value: dimensions.map(item => item.score),
        name: '能力画像',
        areaStyle: { opacity: .38, color: `rgba(${primaryRgb},.26)` },
        lineStyle: { width: 2.5, color: primary },
        itemStyle: { color: primary, borderColor: '#fff', borderWidth: 2 }
      }]
    }]
  }, { notMerge: true, lazyUpdate: false })
  profileRadarChart.resize()
}

const starterText = computed(() => {
  const tasks = userStore.currentSubject === '信息科技' ? '全部学习资源、习题和编程任务' : '全部学习资源和习题'
  return `我是效果评估智能体。请使用下方四个操作选择评估类型，分析结果会直接在本对话框中展示。系统也会在你完成${userStore.currentSubject}当前完整章节的${tasks}后自动执行正式评估，并更新右侧学生画像。`
})

function reportText(value) {
  if (!value) return '暂时没有可展示的分析结果。'
  if (typeof value === 'string') return value
  const report = value.report || value.summary || value.result || JSON.stringify(value, null, 2)
  const suggestions = Array.isArray(value.suggestions) && value.suggestions.length
    ? `\n\n### 改进建议\n${value.suggestions.map(item => `- ${item}`).join('\n')}`
    : ''
  return `${report}${suggestions}`
}

function stateProfile(value) {
  if (!value) return null
  if (typeof value === 'object') return value
  try { return JSON.parse(value) } catch { return { summary: String(value), dimensions: [], interests: [] } }
}

async function load(refreshStoredProfile = false) {
  profileLoading.value = !profile.value
  try {
    state.value = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: userStore.stage })
    profile.value = stateProfile(state.value?.profile) || profile.value
    if (refreshStoredProfile) {
      try {
        const latest = await getProfile(userStore.userId, userStore.currentSubject)
        if (latest) profile.value = latest
      } catch { /* 首次正式评估前可能还没有画像历史，使用当前流程画像。 */ }
    }
  } finally {
    profileLoading.value = false
    renderProfileRadar()
  }
}

async function runAnalysis(action) {
  if (analysisLoading.value) return
  analysisLoading.value = action.mode
  activeMode.value = action.mode
  wrongAnalysisReady.value = false
  agentPanelRef.value?.appendExternalMessage('user', action.prompt)
  agentPanelRef.value?.setExternalSending(true)
  try {
    const result = action.mode === 'overall'
      ? await runEvaluation({ userId: userStore.userId, subject: userStore.currentSubject })
      : await previewEvaluation({ userId: userStore.userId, subject: userStore.currentSubject, mode: action.mode })
    agentPanelRef.value?.appendExternalMessage('assistant', `## ${action.label}\n\n${reportText(result)}`, result?.generation)
    wrongAnalysisReady.value = action.mode === 'wrong'
    pathEvaluation.value = action.mode === 'overall' && result?.pathScore != null ? result : null
    if (action.mode === 'overall') {
      await load(true)
      ElMessage.success('学习评估报告已生成，学生画像已同步更新')
    }
  } catch (error) {
    agentPanelRef.value?.appendExternalMessage('assistant', `${action.label}暂时未能完成，请稍后再试。`)
    ElMessage.error(error?.message || `${action.label}失败，请稍后重试`)
  } finally {
    analysisLoading.value = ''
    agentPanelRef.value?.setExternalSending(false)
  }
}

async function generateWrongPracticeNow() {
  if (practiceLoading.value) return
  practiceLoading.value = true
  try {
    const result = await generateWrongPractice({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      count: 8
    })
    const quiz = result?.quiz
    if (!quiz?.quizId) throw new Error('新习题生成结果为空')
    agentPanelRef.value?.appendExternalMessage('assistant', `### 错题专项新练习已生成\n\n${result.report || '请完成下面的新题，巩固刚才分析的知识点。'}`,
      result.analysisGeneration)
    router.push({ path: '/quiz', query: { quizId: quiz.quizId } })
  } catch (error) {
    ElMessage.error(error?.message || '错题专项练习生成失败，请稍后重试')
  } finally {
    practiceLoading.value = false
  }
}

watch(() => userStore.currentSubject, async () => {
  state.value = null
  profile.value = null
  activeMode.value = ''
  pathEvaluation.value = null
  await nextTick()
  agentPanelRef.value?.clearMessages()
  load()
})

const resizeRadar = () => {
  window.clearTimeout(radarRenderTimer)
  radarRenderTimer = window.setTimeout(() => renderProfileRadar(), 0)
}

onMounted(() => {
  load()
  timer = setInterval(() => load(false), 8000)
  window.addEventListener('resize', resizeRadar)
  profileRadarObserver = new ResizeObserver(resizeRadar)
  if (profileRadarRef.value) profileRadarObserver.observe(profileRadarRef.value)
})
onBeforeUnmount(() => {
  clearInterval(timer)
  window.clearTimeout(radarRenderTimer)
  window.removeEventListener('resize', resizeRadar)
  profileRadarObserver?.disconnect()
  profileRadarChart?.dispose()
})
</script>

<style scoped lang="scss">
.evaluation-senior-page :deep(.frost-card::before) {
  background: rgba(232, 244, 255, 0.3);
  backdrop-filter: none;
  -webkit-backdrop-filter: none;
}
.evaluation-senior-page { height:calc(100vh - 160px);min-height:0; }
.evaluation-card { width:100%;height:100%;min-height:0;display:grid;grid-template-columns:minmax(360px,.82fr) minmax(520px,1.18fr);gap:16px;overflow:hidden }
.evaluation-agent-column { min-height:0;display:flex;flex-direction:column;overflow:hidden }
.evaluation-agent-column :deep(.agent-chat) { flex:1;min-height:0 }
.analysis-actions { flex-shrink:0;display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin-top:12px;padding-top:12px;border-top:0 }
.analysis-actions button { min-width:0;padding:10px;border:1px solid var(--senior-border-soft);border-radius:7px;color:#426984;background:rgba(255,255,255,.34);text-align:left;cursor:pointer;transition:.18s ease }
.analysis-actions button:hover:not(:disabled),.analysis-actions button.active { border-color:#318bd3;background:rgba(229,244,255,.68);box-shadow:0 7px 16px rgba(49,139,211,.1) }
.analysis-actions button:disabled { cursor:wait;opacity:.58 }.analysis-actions .el-icon{color:#318bd3;font-size:17px;vertical-align:middle}.analysis-actions span{margin-left:5px;color:#285b82;font-size:12px;font-weight:900}.analysis-actions small{display:block;margin:5px 0 0 22px;color:var(--senior-text-sub);font-size:9px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.wrong-practice-action { display:flex; align-items:center; gap:10px; flex-wrap:wrap; margin-top:10px; padding:10px; border:1px dashed rgba(49,139,211,.45); background:rgba(229,244,255,.36); color:var(--senior-text-sub); font-size:10px; }
.path-score-summary { display:flex; align-items:center; gap:10px; flex-wrap:wrap; margin-top:10px; padding:10px 11px; border-left:3px solid #318bd3; background:rgba(229,244,255,.28); color:var(--senior-text-sub); font-size:10px; }
.path-score-summary strong { color:#285b82; font-size:13px; }.path-score-summary b { margin-left:auto; color:#b76d2c; }.path-score-summary b.passed { color:#31805d; }.path-score-summary b.retry { color:#b76d2c; }
.student-profile-panel { min-width:0;overflow:hidden }
.evaluation-senior-page:not(.junior-evaluation-page) .evaluation-agent-column,.evaluation-senior-page:not(.junior-evaluation-page) .student-profile-panel { height:100%;box-sizing:border-box;padding-top:30px!important; }
.evaluation-senior-page:not(.junior-evaluation-page) .student-profile-panel .profile-scroll-area { height:100%;box-sizing:border-box;padding-right:8px;overflow-x:hidden;overflow-y:auto;scrollbar-gutter:stable; }
.evaluation-senior-page:not(.junior-evaluation-page) .evaluation-agent-column :deep(.agent-starter) { padding:0 0 12px;border:0;border-radius:0;background:transparent; }
.evaluation-senior-page:not(.junior-evaluation-page) .evaluation-agent-column :deep(.starter-logo-row) { justify-content:center;margin:18px 0 12px;padding-top:10px;overflow:visible;text-align:center; }
.evaluation-senior-page:not(.junior-evaluation-page) .evaluation-agent-column :deep(.starter-icon-wrap) { overflow:visible; }
.evaluation-senior-page:not(.junior-evaluation-page) .evaluation-agent-column :deep(.starter-logo-row p) { display:none; }
.profile-head { display:flex;justify-content:space-between;gap:14px;align-items:flex-start;padding-bottom:12px;border-bottom:1px solid var(--senior-border-soft) }
.profile-head h2 { margin:0;color:var(--senior-text-main);font-size:18px }.profile-head p{margin:5px 0 0;color:var(--senior-text-sub);font-size:11px}
.profile-loading,.profile-empty { min-height:360px;display:flex;flex-direction:column;align-items:center;justify-content:center;text-align:center;color:var(--senior-text-sub) }.profile-empty h3{color:var(--senior-text-main)}
.profile-content { padding-top:12px }.profile-overview-grid{display:grid;grid-template-columns:minmax(210px,.9fr) minmax(260px,1.1fr);gap:10px;align-items:stretch}.profile-radar-stage{height:210px;margin:0;border:1px solid var(--senior-border-soft);border-radius:7px;background:rgba(255,255,255,.3)}.profile-radar-chart{width:100%;height:100%}.profile-summary,.profile-interests,.dimension-section { padding:13px 14px;border:1px solid var(--senior-border-soft);border-radius:7px;background:rgba(255,255,255,.3) }.profile-summary{min-height:210px;box-sizing:border-box}.profile-summary>span,.profile-interests>span{color:#247fc5;font-size:10px;font-weight:900}.profile-summary p{margin:7px 0 0;color:var(--senior-text-main);font-size:11px;line-height:1.75}.profile-interests{display:flex;align-items:center;gap:12px;margin-top:9px}.profile-interests>div{display:flex;flex-wrap:wrap;gap:6px}
.dimension-section { margin-top:9px }.dimension-section>header{display:flex;align-items:center;justify-content:space-between;gap:10px}.dimension-section h3{margin:0;color:var(--senior-text-main);font-size:13px}.dimension-section>header span{color:var(--senior-text-sub);font-size:9px}.dimension-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin-top:10px}.dimension-grid article{min-width:0;padding:9px;border-left:2px solid rgba(49,139,211,.36);background:rgba(236,247,255,.34)}.dimension-title{display:flex;align-items:center;justify-content:space-between;gap:8px}.dimension-title strong{color:#285b82;font-size:10px}.dimension-title b{color:#247fc5;font-size:15px}.dimension-title small{font-size:8px}.dimension-grid .el-progress{margin-top:6px}.dimension-grid p{margin:6px 0 0;color:var(--senior-text-sub);font-size:9px;line-height:1.5}.dimension-empty{padding:30px 12px;text-align:center;color:var(--senior-text-sub);font-size:10px}
@media(max-width:900px){.evaluation-senior-page{height:auto}.evaluation-card{height:auto;grid-template-columns:1fr}.evaluation-agent-column{min-height:520px}.student-profile-panel{padding:18px 0 0;border-left:0;border-top:1px solid var(--senior-border-soft)}.profile-overview-grid{grid-template-columns:1fr}.profile-summary{min-height:0}}
@media(max-width:560px){.analysis-actions,.dimension-grid{grid-template-columns:1fr}}

.junior-evaluation-page { height:calc(100vh - 160px);min-height:0; }
.junior-evaluation-page .evaluation-card { height:100%;min-height:0;padding:0!important;gap:16px;overflow:visible;background:transparent!important;box-shadow:none!important; }
.junior-evaluation-page :deep(.evaluation-card::before),.junior-evaluation-page :deep(.evaluation-card::after) { display:none!important; }
.junior-evaluation-page .evaluation-agent-column,.junior-evaluation-page .student-profile-panel { position:relative;z-index:0;height:100%;box-sizing:border-box;padding:30px 7% 42px;border:0;overflow:hidden;isolation:isolate; }
.junior-evaluation-page .evaluation-agent-column::before,.junior-evaluation-page .student-profile-panel::before { position:absolute;inset:0;z-index:-1;background:url('@/assets/images/junior-projector-screen-frame.png') center / 100% 100% no-repeat;content:'';pointer-events:none; }
.junior-evaluation-page .student-profile-panel { display:block;min-height:0;max-height:100%;padding:0;overflow:hidden; }
.junior-evaluation-page .profile-scroll-area { position:absolute;top:30px;right:7%;bottom:42px;left:7%;box-sizing:border-box;padding-right:8px;overflow-x:hidden;overflow-y:scroll;scrollbar-gutter:stable; }
.junior-evaluation-page .profile-content { min-height:0;padding:0 0 4px; }
.junior-evaluation-page .profile-overview-grid { display:grid;grid-template-columns:minmax(220px,.9fr) minmax(250px,1.1fr);gap:10px;align-items:stretch; }
.junior-evaluation-page .profile-radar-stage { height:210px;margin:0; }
.junior-evaluation-page .profile-summary { min-height:210px;box-sizing:border-box; }
.junior-evaluation-page .dimension-section { margin-top:8px; }
.junior-evaluation-page .dimension-grid { padding-bottom:3px; }
.junior-evaluation-page .evaluation-agent-column :deep(.agent-starter) { padding:0;border:0;border-radius:0;background:transparent; }
.junior-evaluation-page .evaluation-agent-column :deep(.starter-logo-row) { justify-content:center;margin:18px 0 12px; }
.junior-evaluation-page .evaluation-agent-column :deep(.starter-logo-row p) { display:none; }
.junior-evaluation-page .analysis-actions { border-top:0;padding-top:0; }
.junior-evaluation-page .profile-head { padding-top:2px; }
.junior-evaluation-page .profile-radar-stage { background:rgba(255,255,255,.38); }
@media(max-width:900px){.junior-evaluation-page{height:auto}.junior-evaluation-page .evaluation-card{height:auto}.junior-evaluation-page .evaluation-agent-column,.junior-evaluation-page .student-profile-panel{min-height:520px}.junior-evaluation-page .profile-overview-grid{grid-template-columns:1fr}.junior-evaluation-page .profile-summary{min-height:0}}
</style>
