<template>
  <div class="resources-senior-page" :class="{ 'junior-resources-page': userStore.stage === 3 }">
    <FrostGlassCard class="resource-shell" :projector-frame="false">
      <header v-if="userStore.stage < 3" class="page-head">
        <div>
          <h2>资源中心</h2>
          <p>{{ state?.textbook || '人教版教材' }} · {{ state?.chapterTitle || '当前章节' }}</p>
        </div>
        <el-tag :type="statusType">{{ state?.workflowMessage || '正在读取资源状态' }}</el-tag>
      </header>

      <section v-if="userStore.stage >= 3" class="flip-book-workbench" :class="bookBorderClass" aria-label="资源生成工作台翻书视图">
        <div v-if="userStore.stage === 4" class="shared-book-frame" :class="bookBorderClass" aria-hidden="true">
          <span class="book-border-text book-border-top">{{ bookBorderTexts[0] }}</span>
          <span class="book-border-text book-border-right">{{ bookBorderTexts[1] }}</span>
          <span class="book-border-text book-border-bottom">{{ bookBorderTexts[2] }}</span>
          <span class="book-border-text book-border-left">{{ bookBorderTexts[3] }}</span>
          <span class="shared-border-text shared-border-top">def find_max(numbers): return max(numbers) · def count_words(text): return len(text.split()) · numbers = [1, 2, 3, 4] · print(sum_numbers(numbers)) · for number in range(1, 6): print(number * number) · name = "Python" · print(f"Hello, {name}!") · def average(numbers): return sum(numbers) / len(numbers) · def is_even(number): return number % 2 == 0 · def find_max(numbers): return max(numbers) · def count_words(text): return len(text.split()) · numbers = [1, 2, 3, 4] · print(sum_numbers(numbers)) · for number in range(1, 6): print(number * number) · name = "Python" · print(f"Hello, {name}!") · def average(numbers): return sum(numbers) / len(numbers) · def is_even(number): return number % 2 == 0</span>
          <span class="shared-border-text shared-border-right">def find_max(numbers): return max(numbers) · def count_words(text): return len(text.split()) · numbers = [1, 2, 3, 4] · print(sum_numbers(numbers))</span>
          <span class="shared-border-text shared-border-bottom">def average(numbers): return sum(numbers) / len(numbers) · def is_even(number): return number % 2 == 0 · def factorial(n): return 1 if n &lt;= 1 else n * factorial(n - 1) · def find_max(numbers): return max(numbers) · def count_words(text): return len(text.split()) · for number in range(1, 6): print(number * number) · def average(numbers): return sum(numbers) / len(numbers) · def is_even(number): return number % 2 == 0 · def factorial(n): return 1 if n &lt;= 1 else n * factorial(n - 1) · def find_max(numbers): return max(numbers) · def count_words(text): return len(text.split()) · for number in range(1, 6): print(number * number)</span>
          <span class="shared-border-text shared-border-left">for number in range(1, 6): print(number * number) · name = "Python" · print(f"Hello, {name}!") · def sum_numbers(numbers): return sum(numbers)</span>
          <span class="shared-frame-corner shared-frame-corner-tl">·</span>
          <span class="shared-frame-corner shared-frame-corner-tr">·</span>
          <span class="shared-frame-corner shared-frame-corner-bl">·</span>
          <span class="shared-frame-corner shared-frame-corner-br">·</span>
        </div>
        <div v-if="userStore.stage === 4" class="flip-book-spine" aria-hidden="true">
          <i class="book-spine-join book-spine-join-top-left">{{ bookJoinTexts[0] }}</i>
          <i class="book-spine-join book-spine-join-top-right">{{ bookJoinTexts[1] }}</i>
          <i class="book-spine-join book-spine-join-bottom-left">{{ bookJoinTexts[2] }}</i>
          <i class="book-spine-join book-spine-join-bottom-right">{{ bookJoinTexts[3] }}</i>
          <span class="book-spine-text">{{ bookSpineText }}</span>
          <i class="spine-join spine-join-top-left">sum(numbers)</i>
          <i class="spine-join spine-join-top-right">is_even(n)</i>
          <i class="spine-join spine-join-bottom-left">factorial(n)</i>
          <i class="spine-join spine-join-bottom-right">find_max(nums)</i>
          <span class="spine-text">def find_max(numbers): return max(numbers) · def average(numbers): return sum(numbers) / len(numbers)</span>
        </div>
        <component :is="userStore.stage === 4 ? FrostGlassCard : 'article'" :key="`left-${bookPage}-${agentPage}`" :projector-frame="false" :class="['flip-book-page', 'flip-book-left', turnDirection === 'next' ? 'turn-next' : 'no-turn']">
          <template v-if="bookPage === 'agent'">
            <template v-if="agentPage === 1">
              <span class="book-page-label">资源使用顺序</span>
              <h3>本章资源学习顺序</h3>
              <ol class="resource-order-list">
                <li v-for="(item, index) in planItems" :key="`order-${item.type}-${index}`">
                  <b>{{ index + 1 }}</b>
                  <span>{{ stepDescription(item, index) }}</span>
                </li>
              </ol>
            </template>
            <template v-else>
              <span class="book-page-label">资源策划结果</span>
              <header class="agent-book-header">
                <div>
                  <h3>本章节资源方案</h3>
                  <p>第 {{ agentPage }} / {{ agentPageCount }} 页</p>
                </div>
                <el-button text @click="bookPage = 'front'">返回方案</el-button>
              </header>
              <div class="agent-book-result">
                <article v-for="(item, index) in visibleLeftBookItems" :key="`left-book-item-${item.type}-${index}`" class="agent-book-item">
                  <div class="agent-book-item-head">
                    <b>No. {{ bookItemNumber(leftResultPageIndex, index) }}</b>
                    <span>{{ item.destination || '当前资源' }}</span>
                  </div>
                  <div class="agent-book-item-meta">
                    <span class="resource-stage">{{ resourceStage(item) }}</span>
                    <span class="resource-kind">{{ typeMeta(item.type).label }}</span>
                    <span v-if="item.source === 'uploaded'" class="resource-kind">用户上传资料 · 匹配 {{ Math.round(item.uploadedMatchScore || 0) }} 分</span>
                    <span class="recommendation-score" :style="recommendationStyle(item, bookItemNumber(leftResultPageIndex, index) - 1)">
                      推荐度 {{ recommendationScore(item, bookItemNumber(leftResultPageIndex, index) - 1) }}%
                    </span>
                  </div>
                  <h4>{{ item.title || item.topic || '章节学习资源' }}</h4>
                  <p><strong>推荐理由：</strong>{{ recommendationReason(item) }}</p>
                  <small>子智能体任务：{{ item.objective || item.subAgentTask || item.agentName || '根据本章节知识点生成并校验资源内容' }}</small>
                </article>
              </div>
            </template>
          </template>
          <template v-else>
            <span class="book-page-label">学习上下文</span>
            <h3>当前学习位置</h3>
            <dl class="book-context-list">
              <div><dt>当前学科</dt><dd>{{ userStore.currentSubject || '未选择' }}</dd></div>
              <div><dt>教材版本</dt><dd>{{ state?.textbook || '人教版教材' }}</dd></div>
              <div><dt>完整章节</dt><dd>{{ state?.chapterTitle || '等待路径规划' }}</dd></div>
              <div><dt>当前路径</dt><dd>#{{ state?.pathId || '-' }}</dd></div>
            </dl>
          </template>
        </component>

        <component :is="userStore.stage === 4 ? FrostGlassCard : 'article'" :key="`${bookPage}-${agentPage}`" :projector-frame="false" :class="['flip-book-page', 'flip-book-right', turnDirection === 'previous' ? 'turn-previous' : 'no-turn']">
          <template v-if="bookPage === 'front'">
            <span class="book-page-label">资源策划方案</span>
            <template v-if="!plan">
              <div class="book-empty-state">
                <el-icon><MagicStick /></el-icon>
                <h3>还没有资源策划方案</h3>
                <p>智能体将结合当前画像、教材章节和学习路径，规划本章节所需资源。</p>
                <el-button type="primary" size="large" :loading="planning" :disabled="workflowRunning" @click="generatePlan">
                  <el-icon><MagicStick /></el-icon>生成资源策划方案
                </el-button>
              </div>
            </template>
            <template v-else>
              <div class="book-generated-state">
                <div class="book-status-banner" :class="`is-${String(plan.status).toLowerCase()}`">
                  <el-icon v-if="plan.status === 'FAILED'"><CircleClose /></el-icon>
                  <el-icon v-else><CircleCheck /></el-icon>
                  <div>
                    <strong>{{ bookStatusTitle }}</strong>
                    <p>{{ bookStatusText }}</p>
                  </div>
                </div>
                <div class="book-actions">
                  <el-button v-if="['COMPLETED', 'FAILED'].includes(plan.status)" type="primary" :disabled="workflowRunning" @click="regeneratePlan">
                    <el-icon><Refresh /></el-icon>重新生成资源
                  </el-button>
                  <el-button v-if="plan.status === 'DRAFT'" type="primary" :loading="confirming" @click="confirmPlan">
                    <el-icon><CircleCheck /></el-icon>确认生成新资源
                  </el-button>
                  <el-button v-if="planItems.length" plain @click="openAgentBookPage">
                    <el-icon><ChatLineSquare /></el-icon>查看策划结果
                  </el-button>
                  <el-button plain :disabled="!learningResources.length" @click="showCurrentResources">
                    <el-icon><View /></el-icon>查看当前资源
                  </el-button>
                </div>
              </div>
            </template>
          </template>

          <template v-else-if="visibleRightBookItems.length">
            <span class="book-page-label">资源策划结果</span>
            <header class="agent-book-header">
              <div>
                <h3>本章节资源方案</h3>
                <p>第 {{ agentPage }} / {{ agentPageCount }} 页</p>
              </div>
              <el-button text @click="bookPage = 'front'">返回方案</el-button>
            </header>
            <div class="agent-book-result">
              <article v-for="(item, index) in visibleRightBookItems" :key="`book-item-${item.type}-${index}`" class="agent-book-item">
                <div class="agent-book-item-head">
                  <b>No. {{ bookItemNumber(rightResultPageIndex, index) }}</b>
                  <span>{{ item.destination || '当前资源' }}</span>
                </div>
                <div class="agent-book-item-meta">
                    <span class="resource-stage">{{ resourceStage(item) }}</span>
                    <span class="resource-kind">{{ typeMeta(item.type).label }}</span>
                    <span v-if="item.source === 'uploaded'" class="resource-kind">用户上传资料 · 匹配 {{ Math.round(item.uploadedMatchScore || 0) }} 分</span>
                  <span class="recommendation-score" :style="recommendationStyle(item, bookItemNumber(rightResultPageIndex, index) - 1)">
                    推荐度 {{ recommendationScore(item, bookItemNumber(rightResultPageIndex, index) - 1) }}%
                  </span>
                </div>
                <h4>{{ item.title || item.topic || '章节学习资源' }}</h4>
                <p><strong>推荐理由：</strong>{{ recommendationReason(item) }}</p>
                <small>子智能体任务：{{ item.objective || item.subAgentTask || item.agentName || '根据本章节知识点生成并校验资源内容' }}</small>
              </article>
            </div>
          </template>
          <template v-else>
            <div class="blank-book-page" aria-hidden="true"></div>
          </template>
        </component>
        <button class="book-arrow book-arrow-left" type="button" :disabled="!canGoBackBook" aria-label="向前翻页" @click="goPreviousBookPage">‹</button>
        <button class="book-arrow book-arrow-right" type="button" :disabled="!canGoNextBook" aria-label="向后翻页" @click="goNextBookPage">›</button>
      </section>

      <section v-else class="plan-workbench" aria-label="资源策划工作台">
        <header class="workbench-head">
          <div>
            <span>资源生成工作台</span>
            <h3>智能体策划并生成当前章节资源</h3>
          </div>
          <div class="workbench-status">
            <b :class="planStatusClass">{{ planStatusLabel }}</b>
            <el-button
              v-if="plan && ['COMPLETED', 'FAILED'].includes(plan.status)"
              type="primary"
              :disabled="workflowRunning"
              @click="regeneratePlan"
            >
              <el-icon><Refresh /></el-icon>生成新一批资源
            </el-button>
            <el-button v-if="plan?.status === 'COMPLETED'" plain @click="showCurrentResources">
              <el-icon><View /></el-icon>查看当前资源
            </el-button>
            <el-button
              v-else-if="plan?.status === 'DRAFT'"
              type="primary"
              :loading="confirming"
              @click="confirmPlan"
            >
              <el-icon><CircleCheck /></el-icon>确认生成新资源
            </el-button>
          </div>
        </header>

        <nav class="plan-tabs" role="tablist">
          <button type="button" :class="{ active: planTab === 'plan' }" @click="planTab = 'plan'">
            <el-icon><Setting /></el-icon>资源策划方案
          </button>
          <button type="button" :class="{ active: planTab === 'agent' }" @click="planTab = 'agent'">
            <el-icon><ChatLineSquare /></el-icon>智能体返回
            <i v-if="planItems.length">{{ planItems.length }}</i>
          </button>
        </nav>

        <div v-if="planTab === 'plan'" class="plan-panel">
          <div v-if="planning" class="panel-loading" v-loading="true">
            <strong>资源策划智能体正在分析当前画像与学习路径</strong>
            <span>策划完成后会先展示方案，不会立即替换现有资源。</span>
          </div>

          <template v-else>
            <div class="plan-context">
              <span>当前学科<strong>{{ userStore.currentSubject }}</strong></span>
              <span>教材版本<strong>{{ state?.textbook || '人教版教材' }}</strong></span>
              <span>完整章节<strong>{{ state?.chapterTitle || '等待路径规划' }}</strong></span>
              <span>当前路径<strong>#{{ state?.pathId || '-' }}</strong></span>
            </div>

            <div v-if="!plan" class="plan-empty">
              <el-icon><MagicStick /></el-icon>
              <h4>还没有资源策划方案</h4>
              <p>智能体会依据当前学科画像、教材章节和已有学习路径，先生成一份可确认的资源方案。</p>
              <el-button type="primary" size="large" :disabled="workflowRunning" @click="generatePlan">
                <el-icon><MagicStick /></el-icon>让智能体策划资源方案
              </el-button>
            </div>

            <div v-else class="plan-summary">
              <div class="plan-banner" :class="`is-${String(plan.status).toLowerCase()}`">
                <el-icon v-if="plan.status === 'DRAFT'"><Warning /></el-icon>
                <el-icon v-else-if="plan.status === 'FAILED'"><CircleClose /></el-icon>
                <el-icon v-else><CircleCheck /></el-icon>
                <div>
                  <strong>{{ planBannerTitle }}</strong>
                  <p>{{ planBannerText }}</p>
                </div>
              </div>

              <dl class="plan-details">
                <div><dt>课程与章节</dt><dd>{{ plan.courseName }}</dd></div>
                <div><dt>目标知识点</dt><dd>{{ plan.targetKnowledgePoints }}</dd></div>
                <div><dt>学习目标</dt><dd>{{ plan.learningObjectives }}</dd></div>
                <div><dt>资源数量</dt><dd>{{ planItems.length }} 项</dd></div>
              </dl>

              <div class="plan-actions">
                <template v-if="plan.status === 'DRAFT'">
                  <el-button type="primary" size="large" :loading="confirming" @click="confirmPlan">
                    <el-icon><CircleCheck /></el-icon>是，生成新资源
                  </el-button>
                  <el-button size="large" :disabled="confirming" @click="regeneratePlan">否，重新策划</el-button>
                </template>
                <el-button v-else-if="plan.status !== 'CONFIRMED'" type="primary" :disabled="workflowRunning" @click="regeneratePlan">
                  <el-icon><Refresh /></el-icon>{{ plan.status === 'COMPLETED' ? '生成新一批资源' : '重新策划资源方案' }}
                </el-button>
                <el-button plain @click="planTab = 'agent'">查看智能体返回</el-button>
              </div>
            </div>
          </template>
        </div>

        <div v-else class="agent-panel">
          <div v-if="!plan" class="plan-empty compact">
            <el-icon><ChatLineSquare /></el-icon>
            <h4>还没有智能体返回内容</h4>
            <el-button type="primary" @click="planTab = 'plan'">去策划资源方案</el-button>
          </div>
          <template v-else>
            <div class="agent-return">
              <h4>智能体策划说明</h4>
              <pre>{{ plan.rawResult || '智能体已按高中标准资源组合完成策划。' }}</pre>
            </div>
            <div class="plan-item-grid">
              <article v-for="(item, index) in planItems" :key="`${item.type}-${index}`">
                <div class="item-no">{{ String(index + 1).padStart(2, '0') }}</div>
                <el-icon><component :is="typeMeta(item.type).component" /></el-icon>
                <div>
                  <span>{{ typeMeta(item.type).label }} · {{ item.destination }}</span>
                  <h5>{{ item.title }}</h5>
                  <p>{{ item.topic }}</p>
                </div>
              </article>
            </div>
            <section v-if="planItems.some(item => item.generationStatus)" class="generation-trace">
              <header>
                <h4>资源生成智能体调用记录</h4>
                <span>{{ completedCallCount }} / {{ planItems.length }} 已完成</span>
              </header>
              <article v-for="(item, index) in planItems" :key="`call-${item.type}-${index}`">
                <b :class="`call-${String(item.generationStatus || 'QUEUED').toLowerCase()}`">{{ callStatusLabel(item.generationStatus) }}</b>
                <div>
                  <strong>{{ item.agentName || '等待分配智能体' }}</strong>
                  <p>{{ item.generationMessage || '等待开始生成' }}</p>
                </div>
                <span>{{ item.resourceId ? `资源 #${item.resourceId}` : item.quizId ? `习题 #${item.quizId}` : formatTime(item.completedAt || item.startedAt) }}</span>
              </article>
              <el-button v-if="plan.status === 'COMPLETED'" type="primary" @click="showCurrentResources">查看本批资源</el-button>
            </section>
          </template>
        </div>
      </section>

      <FrostGlassCard v-if="userStore.stage === 4" class="upload-workbench" aria-label="上传学习资源">
        <div>
          <span class="upload-kicker">补充课程资料</span>
          <h3>上传 PPT 或教学视频</h3>
          <p>上传成功后会自动进入知识库检索，并作为当前章节资源规划的参考依据。</p>
        </div>
        <div class="upload-controls">
          <input ref="uploadInput" type="file" accept=".ppt,.pptx,.mp4,.webm,.mov,.m4v,.avi,.mkv" hidden @change="handleUpload" />
          <el-button type="primary" :loading="uploading" @click="uploadInput?.click()">
            <el-icon><Upload /></el-icon>上传 PPT / 视频
          </el-button>
        </div>
        <small v-if="uploadStatus" class="upload-status">{{ uploadStatus }}</small>
      </FrostGlassCard>

      <section class="resource-collection" :class="{ 'projector-collection': userStore.stage === 3 }">
        <header class="collection-head">
          <div>
            <h3>资源集合</h3>
            <p>{{ collectionTab === 'current' ? '当前批次的学习资源' : '之前生成并归档的学习资源' }}</p>
          </div>
          <div class="collection-switch" role="tablist">
            <button type="button" :class="{ active: collectionTab === 'current' }" @click="collectionTab = 'current'">
              当前资源 <b>{{ learningResources.length }}</b>
            </button>
            <button type="button" :class="{ active: collectionTab === 'history' }" @click="collectionTab = 'history'">
              历史资源 <b>{{ historyLearningCount }}</b>
            </button>
          </div>
        </header>

        <div class="resource-filters">
          <button v-for="item in filters" :key="item.value" type="button" :class="{ active: filter === item.value }" @click="filter = item.value">
            {{ item.label }}
          </button>
          <el-button v-if="collectionTab === 'current' && practiceResources.length" @click="goPractice">
            查看习题与编程（{{ practiceResources.length }}）
          </el-button>
        </div>

        <div v-if="loading" class="resource-empty" v-loading="true">正在同步资源数据</div>
        <div v-else-if="collectionTab === 'current' && !filteredCurrentResources.length" class="resource-empty">
          <h3>{{ isGenerating ? '新资源正在后台生成' : '当前还没有学习资源' }}</h3>
          <p>{{ isGenerating ? '现有资源会保留，新批次全部生成成功后才会切换。' : '请先在上方生成并确认资源策划方案。' }}</p>
        </div>
        <div v-else-if="collectionTab === 'history' && !filteredHistoryBatches.length" class="resource-empty">
          <h3>暂无历史资源</h3>
          <p>确认并成功生成新资源后，原有批次会自动归档到这里。</p>
        </div>

        <div v-else-if="collectionTab === 'current'" class="resource-grid">
          <ResourceTile v-for="item in filteredCurrentResources" :key="item.resourceKey" :item="item" :meta="typeMeta(item.kind)" :time="generationTime" compact :hide-description="userStore.stage === 3" @open="openResource" @complete="complete" />
        </div>

        <div v-else class="history-list">
          <component :is="userStore.stage === 4 ? FrostGlassCard : 'section'" v-for="batch in filteredHistoryBatches" :key="batch.batchId" class="history-batch">
            <header>
              <div><strong>{{ batch.chapterTitle || state?.chapterTitle }}</strong><span>归档于 {{ formatTime(batch.archivedAt) }}</span></div>
              <b>{{ batch.visibleResources.length }} 个学习资源</b>
            </header>
            <div class="resource-grid">
              <article v-for="item in batch.visibleResources" :key="`${batch.batchId}-${item.resourceKey}`" class="learning-resource historical">
                <div class="resource-card-head">
                  <div class="resource-title-row">
                    <el-icon><component :is="typeMeta(item.kind).component" /></el-icon>
                    <h3>{{ typeMeta(item.kind).label }}</h3>
                  </div>
                  <GenerationProvenance :meta="item.data?.generation" :source="item.data?.source" compact />
                </div>
                <h3 class="resource-chapter">{{ resourceCardTitle(item) }}</h3>
                <p v-if="userStore.stage !== 3">{{ item.topic }}</p>
                <el-button @click="openResource(item, true)">查看资源</el-button>
              </article>
            </div>
          </component>
        </div>
      </section>
    </FrostGlassCard>
  </div>
</template>

<script setup>
import { computed, defineComponent, h, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElButton, ElIcon, ElMessage, ElMessageBox } from 'element-plus'
import {
  ChatLineSquare, CircleCheck, CircleClose, DataAnalysis, Document, EditPen, Film,
  MagicStick, Monitor, Refresh, Setting, Share, Upload, VideoCamera, View, Warning
} from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { confirmJuniorResourcePlan, generateJuniorResourcePlan, getJuniorState, markJuniorProgress } from '@/api/junior'
import { listResources, uploadResource } from '@/api/resource'
import FrostGlassCard from '@/components/senior/FrostGlassCard.vue'
import GenerationProvenance from '@/components/GenerationProvenance.vue'
import wanghaichaoText from '@/assets/senior-border/wanghaichao.txt?raw'
import chunjianghuayueyeText from '@/assets/senior-border/chunjianghuayueye.txt?raw'
import shudaonanText from '@/assets/senior-border/shudaonan.txt?raw'
import guoqinlunText from '@/assets/senior-border/guoqinlun.txt?raw'
import shishuoText from '@/assets/senior-border/shishuo.txt?raw'
import mathFormulaText from '@/assets/senior-border/math.txt?raw'
import physicsFormulaText from '@/assets/senior-border/physics.txt?raw'
import historyTimelineText from '@/assets/senior-border/history.txt?raw'
import artificialIntelligenceFormulaText from '@/assets/senior-border/artificial-intelligence.txt?raw'

const router = useRouter()
const userStore = useUserStore()
const cleanBorderText = text => String(text || '').replace(/\s+/g, ' ').trim()
const borderLines = text => String(text || '').split(/\r?\n/).map(cleanBorderText).filter(Boolean)
const chineseBorderTexts = [wanghaichaoText, chunjianghuayueyeText, shudaonanText, guoqinlunText, shishuoText].map(cleanBorderText)
const englishBorderTexts = [
  'Knowledge grows when you ask questions.',
  'Learn a little every day.',
  'Practice makes progress.',
  'Every idea can become a discovery.',
  'Read carefully and think deeply.',
  'Small steps lead to big goals.'
]
const technologyBorderTexts = [
  'def sum_numbers(numbers): return sum(numbers)',
  'def average(numbers): return sum(numbers) / len(numbers)',
  'def is_even(number): return number % 2 == 0',
  'def find_max(numbers): return max(numbers)',
  'for number in range(1, 6): print(number * number)',
  'name = "Python"; print(f"Hello, {name}!")'
]
const bookBorderSource = computed(() => {
  const subject = userStore.currentSubject || ''
  if (subject.includes('语文')) return chineseBorderTexts
  if (subject.includes('数学')) return borderLines(mathFormulaText)
  if (subject.includes('英语')) return englishBorderTexts
  if (subject.includes('物理')) return borderLines(physicsFormulaText)
  if (subject.includes('历史')) return borderLines(historyTimelineText)
  if (userStore.stage === 4 && subject.includes('人工智能')) return borderLines(artificialIntelligenceFormulaText)
  return technologyBorderTexts
})
const bookBorderClass = computed(() => {
  const subject = userStore.currentSubject || ''
  if (subject.includes('语文')) return 'book-border-chinese'
  if (subject.includes('数学')) return 'book-border-math'
  if (subject.includes('英语')) return 'book-border-english'
  if (subject.includes('物理')) return 'book-border-physics'
  if (subject.includes('历史')) return 'book-border-history'
  if (userStore.stage === 4 && subject.includes('人工智能')) return 'book-border-artificial-intelligence'
  return 'book-border-technology'
})
function repeatBookBorderText(offset) {
  const items = bookBorderSource.value.length ? bookBorderSource.value : technologyBorderTexts
  const result = []
  let length = 0
  let cursor = offset % items.length
  while (length < 1400) {
    const item = items[cursor]
    result.push(item)
    length += item.length + 3
    cursor = (cursor + 1) % items.length
  }
  return result.join('  ·  ')
}
const bookBorderTexts = computed(() => [0, 1, 2, 3].map(repeatBookBorderText))
const bookJoinTexts = computed(() => [4, 5, 6, 7].map(offset => {
  const items = bookBorderSource.value.length ? bookBorderSource.value : technologyBorderTexts
  return items[offset % items.length]
}))
const bookSpineText = computed(() => repeatBookBorderText(8))
const state = ref(null)
const loading = ref(false)
const planning = ref(false)
const confirming = ref(false)
const awaitingGeneration = ref(false)
const planTab = ref('plan')
const bookPage = ref('front')
const agentPage = ref(1)
const turnDirection = ref('next')
const agentPageSize = 3
const collectionTab = ref('current')
const filter = ref('all')
const previousResourceIds = ref([])
const uploadedResources = ref([])
const uploading = ref(false)
const uploadStatus = ref('')
const uploadInput = ref(null)
let timer = null

const filters = [
  { value: 'all', label: '全部' }, { value: 'ppt', label: 'PPT' },
  { value: 'mindmap', label: '思维导图' }, { value: 'video', label: '视频' },
  { value: 'animation', label: '动画' }
]
const plan = computed(() => state.value?.resourcePlan || null)
const planItems = computed(() => plan.value?.items || [])
const planItemPages = computed(() => {
  const pages = []
  for (let start = 0; start < planItems.value.length; start += agentPageSize) {
    pages.push(planItems.value.slice(start, start + agentPageSize))
  }
  return pages
})
const agentPageCount = computed(() => Math.max(
  1,
  Math.ceil((Math.max(planItemPages.value.length, 1) + 1) / 2)
))
const leftResultPageIndex = computed(() => agentPage.value * 2 - 3)
const rightResultPageIndex = computed(() => agentPage.value * 2 - 2)
const visibleLeftBookItems = computed(() => planItemPages.value[leftResultPageIndex.value] || [])
const visibleRightBookItems = computed(() => planItemPages.value[rightResultPageIndex.value] || [])
const canGoBackBook = computed(() => bookPage.value === 'agent')
const canGoNextBook = computed(() => bookPage.value === 'front' ? Boolean(plan.value) : agentPage.value < agentPageCount.value)
const completedCallCount = computed(() => planItems.value.filter(item => ['COMPLETED', 'REUSED'].includes(item.generationStatus)).length)
const allCurrentResources = computed(() => {
  const generated = state.value?.resources || []
  const generatedIds = new Set(generated.map(itemIdentifier))
  return [...generated, ...uploadedResources.value.filter(item => !generatedIds.has(itemIdentifier(item)))]
    .sort((a, b) => Number(a.sequence || Number.MAX_SAFE_INTEGER) - Number(b.sequence || Number.MAX_SAFE_INTEGER))
})
const learningResources = computed(() => allCurrentResources.value.filter(item => ['ppt', 'mindmap', 'video', 'animation'].includes(item.kind)))
const practiceResources = computed(() => allCurrentResources.value.filter(item => ['quiz', 'code'].includes(item.kind)))
const filteredCurrentResources = computed(() => filter.value === 'all' ? learningResources.value : learningResources.value.filter(item => item.kind === filter.value))
const historyBatches = computed(() => state.value?.resourceHistory || [])
const historyLearningCount = computed(() => historyBatches.value.reduce((sum, batch) => sum + (batch.resources || []).filter(isLearningKind).length, 0))
const filteredHistoryBatches = computed(() => historyBatches.value.map(batch => ({
  ...batch,
  visibleResources: (batch.resources || []).filter(item => isLearningKind(item) && (filter.value === 'all' || item.kind === filter.value))
})).filter(batch => batch.visibleResources.length))
const isGenerating = computed(() => state.value?.workflowStage === 'RESOURCE_GENERATING' || plan.value?.status === 'CONFIRMED')
const workflowRunning = computed(() => ['PROFILE_GENERATING', 'PATH_GENERATING', 'RESOURCE_PLANNING', 'RESOURCE_GENERATING'].includes(state.value?.workflowStage))
const statusType = computed(() => plan.value?.status === 'FAILED' || state.value?.workflowStage === 'FAILED' ? 'danger' : isGenerating.value ? 'primary' : 'success')
const generationTime = computed(() => formatTime(plan.value?.completedAt || state.value?.updatedAt))
const planStatusLabel = computed(() => ({ DRAFT: '待确认', CONFIRMED: '生成中', COMPLETED: '已完成', FAILED: '生成失败' })[plan.value?.status] || '未策划')
const planStatusClass = computed(() => `status-${String(plan.value?.status || 'empty').toLowerCase()}`)
const planGeneration = computed(() => {
  if (!plan.value) return null
  if (plan.value.generation) return plan.value.generation
  const fallback = /本地|兜底|降级/.test(String(plan.value.rawResult || ''))
  return fallback
    ? { status: 'LOCAL_FALLBACK', fallbackReason: '资源策划智能体未返回可用方案' }
    : { status: 'AGENT_GENERATED', agent: '学习资源规划智能体' }
})
const planBannerTitle = computed(() => ({
  DRAFT: '方案已生成，等待你确认',
  CONFIRMED: '方案已确认，正在后台生成新资源',
  COMPLETED: '本方案的新资源已经生成',
  FAILED: '本方案生成失败，原有资源没有丢失'
})[plan.value?.status] || '资源方案')
const planBannerText = computed(() => ({
  DRAFT: '确认后系统会按下列方案生成新资源；生成成功时，当前资源会自动归入历史资源。',
  CONFIRMED: '可以继续使用当前资源。新批次完整生成后，页面会自动更新。',
  COMPLETED: `本批次共生成 ${planItems.value.length} 项资源，可在下方“当前资源”查看。`,
  FAILED: plan.value?.errorMessage || '请重新策划后再次生成。'
})[plan.value?.status] || '')
const bookStatusTitle = computed(() => ({
  DRAFT: '资源策划方案已生成',
  CONFIRMED: '正在后台生成本方案的新资源',
  COMPLETED: '本方案的新资源已经生成',
  FAILED: '资源生成未完成'
})[plan.value?.status] || '资源策划方案')
const bookStatusText = computed(() => ({
  DRAFT: '请确认方案后开始生成资源。',
  CONFIRMED: '资源正在后台生成，完成后会自动更新当前资源。',
  COMPLETED: `本方案共生成 ${planItems.value.length} 项资源，可查看当前资源或翻页查看智能体返回。`,
  FAILED: plan.value?.errorMessage || '请重新生成资源方案。'
})[plan.value?.status] || '')

function isLearningKind(item) { return ['ppt', 'mindmap', 'video', 'animation'].includes(item?.kind) }
function callStatusLabel(status) { return ({ QUEUED: '等待', PLANNED: '待纳入', RUNNING: '生成中', COMPLETED: '成功', REUSED: '已复用', FAILED: '失败' })[status] || '等待' }
function openAgentBookPage() {
  turnDirection.value = 'next'
  agentPage.value = 1
  bookPage.value = 'agent'
}
function goPreviousBookPage() {
  if (bookPage.value !== 'agent') return
  turnDirection.value = 'previous'
  if (agentPage.value > 1) agentPage.value -= 1
  else bookPage.value = 'front'
}
function goNextBookPage() {
  if (bookPage.value === 'front') return openAgentBookPage()
  if (agentPage.value < agentPageCount.value) {
    turnDirection.value = 'next'
    agentPage.value += 1
  }
}
function bookItemNumber(pageIndex, index) {
  return pageIndex * agentPageSize + index + 1
}
function typeMeta(kind) {
  return {
    ppt: { component: Document, label: 'PPT课件' }, mindmap: { component: Share, label: '思维导图' },
    video: { component: VideoCamera, label: '教学视频' }, animation: { component: Film, label: '教学动画' },
    quiz: { component: EditPen, label: '章节习题' }, code: { component: Monitor, label: '编程任务' }
  }[kind] || { component: DataAnalysis, label: '学习资源' }
}
function resourceStage(item) {
  if (item?.stage || item?.level) return item.stage || item.level
  return ({ easy: '基础学习', medium: '巩固练习', hard: '拓展提升' })[item?.difficulty]
    || (['quiz', 'code'].includes(item?.type) ? '巩固练习' : '基础学习')
}
function recommendationScore(item, index = 0) {
  const rawCandidate = item?.recommendationScore ?? item?.recommendation ?? item?.score
  const candidate = Number(rawCandidate)
  if (rawCandidate !== null && rawCandidate !== undefined && rawCandidate !== '' && Number.isFinite(candidate)) {
    const percentage = candidate <= 1 ? candidate * 100 : candidate
    return Math.max(0, Math.min(100, Math.round(percentage)))
  }
  return Math.max(78, 95 - index * 4)
}
function recommendationStyle(item, index) {
  return { '--recommendation-score': `${recommendationScore(item, index)}%` }
}
function recommendationReason(item) {
  return item?.reason || item?.generationMessage || item?.topic || '与当前章节知识点相关，帮助学生循序渐进完成学习。'
}
function stepDescription(item, index) {
  const type = item?.type
  const action = type === 'animation' ? '观看' : type === 'video' ? '学习' : type === 'quiz' || type === 'code' ? '完成' : '学习'
  const title = item?.title || item?.topic || item?.destination || '本章资源'
  const reason = item?.reason || (type === 'animation'
    ? '建立直观印象，激发学习兴趣。'
    : type === 'video'
      ? '深入理解核心概念，开始逻辑训练。'
      : type === 'ppt' || type === 'mindmap'
        ? '对比分析，结构化总结，巩固核心概念。'
        : '通过练习检验理解，及时发现并改正薄弱点。')
  return `第${index + 1}步：${action}【${typeMeta(type).label}】${title} → ${reason}`
}
function resourceCardTitle(item) {
  const source = item?.chapterTitle || state.value?.chapterTitle || item?.topic || item?.title || ''
  const chapter = String(source).split(/[：:]/)[0].trim()
  return chapter || '当前章节学习资源'
}
function itemIdentifier(item) { return item?.resourceId || item?.quizId || '-' }
function formatTime(value) {
  if (!value) return '时间未记录'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value).replace('T', ' ').slice(0, 19)
  return date.toLocaleString('zh-CN', { hour12: false }).replaceAll('/', '-')
}

function normalizeUploadedResource(item) {
  return {
    ...item,
    resourceKey: `uploaded-${item.resourceId}`,
    kind: item.type,
    unlocked: true,
    completed: false,
    uploaded: true
  }
}

async function loadUploadedResources() {
  const data = await listResources({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject })
  uploadedResources.value = (data || [])
    .filter(item => item.source === 'uploaded' && ['ppt', 'video'].includes(item.type))
    .map(normalizeUploadedResource)
}

async function handleUpload(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  const extension = file.name.split('.').pop()?.toLowerCase()
  const type = ['ppt', 'pptx'].includes(extension) ? 'ppt' : 'video'
  const form = new FormData()
  form.append('file', file)
  form.append('userId', String(userStore.userId))
  form.append('title', file.name.replace(/\.[^.]+$/, ''))
  form.append('type', type)
  form.append('topic', state.value?.chapterTitle || file.name)
  form.append('stage', String(userStore.stage))
  form.append('subject', userStore.currentSubject)
  uploading.value = true
  uploadStatus.value = '正在上传并调用知识库检索智能体…'
  try {
    const uploaded = await uploadResource(form)
    await loadUploadedResources()
    let knowledgeStatus = ''
    try {
      const content = typeof uploaded?.content === 'string' ? JSON.parse(uploaded.content) : uploaded?.content
      knowledgeStatus = content?.knowledgeSearchStatus || ''
    } catch { knowledgeStatus = '' }
    uploadStatus.value = knowledgeStatus === 'COMPLETED'
      ? '资料已加入当前资源，知识库检索已完成，检索证据会用于当前章节规划。'
      : '资料已上传，但知识库智能体暂未完成检索；请启动 knowledgeSearch 后重新上传。'
    if (knowledgeStatus === 'COMPLETED') ElMessage.success('资料上传和知识库检索完成，正在生成当前章节资源规划')
    else ElMessage.warning('资料上传成功，但知识库检索未完成')
    if (state.value?.onboardingCompleted) await generatePlan()
  } catch (error) {
    uploadStatus.value = ''
    ElMessage.error(error?.message || '资料上传失败')
  } finally {
    uploading.value = false
  }
}

const ResourceTile = defineComponent({
  props: { item: Object, meta: Object, time: String, compact: Boolean, hideDescription: Boolean },
  emits: ['open', 'complete'],
  setup(props, { emit }) {
    return () => h('article', { class: ['learning-resource', { compact: props.compact, done: props.item.completed }] }, [
      props.compact
        ? h('div', { class: 'resource-card-head' }, [
          h('div', { class: 'resource-title-row' }, [
            h(ElIcon, { class: 'resource-icon' }, () => h(props.meta.component)),
            h('h3', props.meta.label)
          ]),
          h(GenerationProvenance, { meta: props.item.data?.generation || props.item.generation, source: props.item.data?.source || props.item.source, compact: true })
        ])
        : h(ElIcon, { class: 'resource-icon' }, () => h(props.meta.component)),
      !props.compact ? h('div', { class: 'resource-type' }, props.meta.label) : null,
      !props.compact ? h(GenerationProvenance, { meta: props.item.data?.generation || props.item.generation, source: props.item.data?.source || props.item.source, compact: true }) : null,
      props.compact ? h('h3', { class: 'resource-chapter' }, resourceCardTitle(props.item)) : null,
      !props.compact ? h('h3', props.item.title) : null,
      !props.compact || !props.hideDescription ? h('p', props.item.topic) : null,
      !props.compact ? h('div', { class: 'resource-batch' }, `资源编号 #${itemIdentifier(props.item)} · ${props.time}`) : null,
      h('div', { class: 'resource-actions' }, [
        h(ElButton, { type: 'primary', onClick: () => emit('open', props.item) }, () => props.item.completed ? '重新学习' : '开始学习'),
        !props.item.completed && !props.item.uploaded ? h(ElButton, { onClick: () => emit('complete', props.item) }, () => '完成学习') : null
      ])
    ])
  }
})

async function load() {
  loading.value = !state.value
  try {
    const previousStatus = plan.value?.status
    state.value = await getJuniorState({ userId: userStore.userId, subject: userStore.currentSubject, stage: userStore.stage })
    await loadUploadedResources()
    if (awaitingGeneration.value && previousStatus === 'CONFIRMED' && plan.value?.status === 'COMPLETED') {
      awaitingGeneration.value = false
      const currentIds = allCurrentResources.value.map(itemIdentifier)
      const newCount = currentIds.filter(id => !previousResourceIds.value.includes(id)).length
      ElMessage.success(`新资源生成完成，共 ${newCount} 个新编号；旧批次已归入历史资源`)
      collectionTab.value = 'current'
      await nextTick()
      showCurrentResources()
    }
    if (awaitingGeneration.value && plan.value?.status === 'FAILED') {
      awaitingGeneration.value = false
      ElMessage.error(plan.value.errorMessage || '新资源生成失败，当前资源已保留')
    }
  } finally { loading.value = false }
}

async function generatePlan() {
  if (!state.value?.onboardingCompleted) return ElMessage.warning('请先完成当前学科的首次学习画像引导')
  planning.value = true
  try {
    const nextState = await generateJuniorResourcePlan({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject })
    if (nextState?.resourcePlan?.status !== 'DRAFT' || !nextState.resourcePlan.rawResult?.trim()) {
      ElMessage.error('资源策划智能体未返回有效方案，请检查智能体服务后重试')
      await load()
      return
    }
    state.value = nextState
    bookPage.value = 'front'
    agentPage.value = 1
    planTab.value = 'agent'
    ElMessage.success('智能体已生成资源策划方案，请查看后确认')
  } finally { planning.value = false }
}

async function regeneratePlan() {
  if (plan.value?.status === 'DRAFT') {
    try {
      await ElMessageBox.confirm('将丢弃当前待确认方案并重新调用智能体策划，是否继续？', '重新策划', { type: 'info', confirmButtonText: '重新策划', cancelButtonText: '取消' })
    } catch { return }
  }
  await generatePlan()
}

async function confirmPlan() {
  if (plan.value?.status !== 'DRAFT') return
  try {
    await ElMessageBox.confirm(
      '确认后系统会在后台逐项生成PPT、思维导图、视频、动画及配套练习。新批次全部成功后，当前资源才会归入历史资源。是否继续？',
      '确认生成新资源',
      { type: 'warning', confirmButtonText: '是，生成新资源', cancelButtonText: '再想想' }
    )
  } catch { return }
  confirming.value = true
  previousResourceIds.value = allCurrentResources.value.map(itemIdentifier)
  try {
    state.value = await confirmJuniorResourcePlan({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject })
    awaitingGeneration.value = true
    bookPage.value = 'front'
    agentPage.value = 1
    planTab.value = 'plan'
    ElMessage.success('新资源已进入后台生成，页面会自动同步生成结果')
  } finally { confirming.value = false }
}

function openResource(item, historical = false) {
  const path = ['video', 'animation'].includes(item.kind) ? `/resources/video/${item.resourceId}` : item.kind === 'mindmap' ? `/resources/mindmap/${item.resourceId}` : `/resources/doc/${item.resourceId}`
  router.push({ path, query: historical ? { history: 1 } : { workflow: 1, resourceKey: item.resourceKey, kind: item.kind } })
}

function goPractice() { router.push('/quiz') }
function showCurrentResources() {
  collectionTab.value = 'current'
  document.querySelector('.resource-collection')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}
async function complete(item) {
  await markJuniorProgress({ userId: userStore.userId, stage: userStore.stage, subject: userStore.currentSubject, kind: item.kind, resourceKey: item.resourceKey })
  ElMessage.success('学习进度已保存')
  await load()
}

watch(() => userStore.currentSubject, () => {
  state.value = null
  bookPage.value = 'front'
  agentPage.value = 1
  planTab.value = 'plan'
  collectionTab.value = 'current'
  filter.value = 'all'
  awaitingGeneration.value = false
  load()
})
onMounted(() => { load(); timer = setInterval(load, 3000) })
onBeforeUnmount(() => clearInterval(timer))
</script>

<style scoped lang="scss">
.resources-senior-page{--resource-card-fill:rgba(255,255,255,.42);min-height:calc(100vh - 170px)}
.resources-senior-page:not(.junior-resources-page) :deep(.resource-shell){overflow:visible!important;border:0!important;background:transparent!important;box-shadow:none!important;padding:0!important}
.resources-senior-page:not(.junior-resources-page) :deep(.resource-shell::before),.resources-senior-page:not(.junior-resources-page) :deep(.resource-shell::after),.resources-senior-page:not(.junior-resources-page) :deep(.resource-shell>.border-text-frame){display:none!important}
.flip-book-workbench{position:relative;display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:0;height:520px;margin:18px 24px 0;padding:0;background:transparent;overflow:visible;isolation:isolate}
.resources-senior-page:not(.junior-resources-page) .flip-book-workbench{background:transparent}
.resources-senior-page:not(.junior-resources-page) .flip-book-workbench::before{position:absolute;inset:0;z-index:0;background:var(--resource-card-fill);content:'';pointer-events:none;mask-image:linear-gradient(to bottom,transparent 0,#000 12px,#000 calc(100% - 12px),transparent 100%),linear-gradient(to right,transparent 0,#000 12px,#000 calc(100% - 12px),transparent 100%);mask-composite:intersect;-webkit-mask-image:linear-gradient(to bottom,transparent 0,#000 12px,#000 calc(100% - 12px),transparent 100%),linear-gradient(to right,transparent 0,#000 12px,#000 calc(100% - 12px),transparent 100%);-webkit-mask-composite:source-in}
.shared-book-frame{position:absolute;inset:0;z-index:4;overflow:hidden;--shared-text-depth:12px;color:#318bd3;opacity:.26;font-size:9px;font-weight:700;line-height:1;letter-spacing:.02em;pointer-events:none}
.shared-border-text{position:absolute;display:block;overflow:hidden;white-space:nowrap;max-width:calc(100% - (var(--shared-text-depth) * 2));}
.shared-border-top,.shared-border-bottom{right:var(--shared-text-depth);left:var(--shared-text-depth);text-align:left}
.shared-border-top{top:0}.shared-border-bottom{bottom:0;transform:rotate(180deg)}
.shared-border-right,.shared-border-left{top:var(--shared-text-depth);bottom:var(--shared-text-depth);writing-mode:vertical-rl;text-orientation:mixed;text-align:start}
.shared-border-right{right:0}.shared-border-left{left:0;transform:rotate(180deg)}
.shared-frame-corner{position:absolute;display:grid;width:var(--shared-text-depth);height:var(--shared-text-depth);place-items:center;font-size:12px;font-style:normal;line-height:1}
.shared-frame-corner-tl{top:0;left:0}.shared-frame-corner-tr{top:0;right:0}.shared-frame-corner-bl{bottom:0;left:0}.shared-frame-corner-br{right:0;bottom:0}
.flip-book-spine{position:absolute;top:10px;bottom:10px;left:50%;z-index:3;width:3px;background:linear-gradient(180deg,transparent,rgba(82,143,77,.48) 12%,rgba(82,143,77,.24) 50%,rgba(82,143,77,.48) 88%,transparent);box-shadow:2px 0 8px rgba(66,110,66,.20);pointer-events:none}
.flip-book-page{position:relative;z-index:1;display:flex;min-width:0;height:100%;flex-direction:column;padding:22px 30px;background:rgba(255,255,255,.42);backdrop-filter:blur(8px);-webkit-backdrop-filter:blur(8px);border:3px solid rgba(82,143,77,.56);box-shadow:0 10px 22px rgba(45,91,54,.18),inset 0 0 20px rgba(124,177,117,.08);overflow:hidden}
.flip-book-left{border-right:0;border-radius:10px 2px 4px 12px / 9px 3px 7px 12px}
.flip-book-right{border-left:0;border-radius:2px 11px 13px 4px / 3px 10px 12px 6px}
.blank-book-page{flex:1;min-height:100%}
@keyframes bookTurnNext{0%{opacity:.35;transform:perspective(1200px) rotateY(10deg);transform-origin:right center}100%{opacity:1;transform:perspective(1200px) rotateY(0);transform-origin:right center}}
@keyframes bookTurnPrevious{0%{opacity:.35;transform:perspective(1200px) rotateY(-10deg);transform-origin:left center}100%{opacity:1;transform:perspective(1200px) rotateY(0);transform-origin:left center}}
.flip-book-page.turn-next{animation:bookTurnNext .42s cubic-bezier(.2,.72,.25,1) both}
.flip-book-page.turn-previous{animation:bookTurnPrevious .42s cubic-bezier(.2,.72,.25,1) both}
.book-page-label{color:#4f9d48;font-size:10px;font-weight:900;letter-spacing:.08em}
.flip-book-page h3{margin:6px 0 16px;color:#315d43;font-size:19px}
.book-context-list{display:grid;gap:10px;margin:0}
.book-context-list div{padding:10px 12px;border-left:3px solid rgba(82,196,26,.55);background:rgba(241,251,239,.72)}
.book-context-list dt{color:#71917a;font-size:10px}
.book-context-list dd{margin:4px 0 0;color:#315d43;font-size:13px;font-weight:800;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.book-order-heading{margin:22px 0 8px;padding-top:14px;border-top:1px dashed rgba(82,143,77,.30);color:#4f9d48;font-size:12px;font-weight:900}
.resource-order-list{display:grid;gap:8px;margin:0;padding:0;list-style:none;overflow:auto}
.resource-order-list li{display:flex;align-items:center;gap:10px;padding:8px 10px;color:#52735a;background:rgba(242,251,239,.68);border:1px solid rgba(82,196,26,.22);border-radius:7px 9px 6px 8px}
.resource-order-list b{display:grid;place-items:center;min-width:24px;height:24px;color:#fff;background:#70b95a;border-radius:50%;font-size:10px}
.resource-order-list span{min-width:0;font-size:11px;font-weight:800;line-height:1.55}
.book-empty-state{display:flex;flex:1;flex-direction:column;align-items:center;justify-content:center;min-height:260px;text-align:center;color:#71917a}
.book-empty-state>.el-icon{font-size:42px;color:#71b75c}
.book-empty-state h3{margin:12px 0 7px;color:#315d43;font-size:17px}
.book-empty-state p{max-width:330px;margin:0 0 18px;font-size:11px;line-height:1.75}
.book-empty-state.compact{min-height:180px}
.book-status-banner{display:flex;align-items:flex-start;gap:10px;margin:16px 0;padding:14px;border-left:4px solid #70b95a;background:rgba(235,249,231,.80)}
.book-status-banner>.el-icon{margin-top:2px;color:#56a34d;font-size:20px}
.book-status-banner strong{color:#315d43;font-size:14px}
.book-status-banner p{margin:5px 0 0;color:#71917a;font-size:11px;line-height:1.65}
.book-status-banner.is-failed{border-color:#d07b7b;background:rgba(255,241,241,.72)}
.book-status-banner.is-failed>.el-icon{color:#c35b5b}
.book-generated-state{display:flex;flex:1;flex-direction:column;align-items:center;justify-content:center;min-height:0}
.book-generated-state .book-status-banner{display:block;width:100%;max-width:520px;margin:0 0 54px;padding:0;border:0;background:transparent;text-align:center}
.book-generated-state .book-status-banner.is-failed{border:0;background:transparent}
.book-generated-state .book-status-banner>.el-icon{display:block;margin:0 auto 10px;font-size:28px}
.book-generated-state .book-status-banner strong{display:block;color:#315d43;font-size:22px;line-height:1.45}
.book-generated-state .book-status-banner p{margin:8px 0 0;color:#71917a;font-size:13px;line-height:1.7}
.book-actions{display:flex;flex-direction:column;align-items:stretch;justify-content:center;gap:9px;width:min(270px,100%);margin:0;padding:0}
.book-actions .el-button{width:100%;margin:0}
.agent-book-header{display:flex;align-items:flex-start;justify-content:space-between;gap:10px;margin:4px 0 12px}
.agent-book-header h3{margin:0;font-size:17px}
.agent-book-header p{margin:4px 0 0;color:#71917a;font-size:10px}
.agent-book-header .el-button{color:#4f9d48}
.agent-book-result{flex:1;min-height:0;overflow:auto;padding-right:4px}
.agent-book-item{margin-bottom:10px;padding:11px 13px;background:rgba(242,251,239,.58);border:1px solid rgba(82,196,26,.28);border-radius:7px 10px 8px 6px}
.agent-book-item-head{display:flex;align-items:center;justify-content:space-between;gap:8px;color:#4f9d48;font-size:10px}
.agent-book-item-head b{font-family:Consolas,monospace}
.agent-book-item-meta{display:flex;align-items:center;flex-wrap:wrap;gap:6px;margin-top:8px}
.resource-stage,.resource-kind{padding:3px 7px;border-radius:10px;font-size:9px;font-weight:800}
.resource-stage{color:#fff;background:#70b95a}
.resource-kind{color:#4f9d48;background:rgba(213,241,205,.86)}
.recommendation-score{display:inline-flex;align-items:center;gap:4px;margin-left:auto;color:#52735a;font-size:9px;font-weight:800;white-space:nowrap}
.recommendation-score::before{width:24px;height:24px;border-radius:50%;background:radial-gradient(circle,rgba(242,251,239,.96) 50%,transparent 53%),conic-gradient(#62ad55 var(--recommendation-score),rgba(98,173,85,.18) 0);content:''}
.agent-book-item h4{margin:7px 0 4px;color:#315d43;font-size:13px}
.agent-book-item p{margin:0;color:#71917a;font-size:10px;line-height:1.6}
.agent-book-item p strong{color:#52735a}
.agent-book-item small{display:block;margin-top:6px;color:#8b9e8e;font-size:9px}
.book-arrow{position:absolute;top:50%;z-index:5;display:grid;place-items:center;width:38px;height:68px;margin-top:-34px;border:0;color:#4f9d48;background:rgba(244,252,241,.92);box-shadow:0 5px 14px rgba(45,91,54,.18);font-size:34px;line-height:1;cursor:pointer;transition:transform .18s ease,background .18s ease,opacity .18s ease}
.book-arrow:hover:not(:disabled){background:#e7f7df;transform:scale(1.06)}
.book-arrow:disabled{cursor:default;opacity:.28}
.book-arrow-left{left:-19px;border-radius:18px 5px 5px 18px}
.book-arrow-right{right:-19px;border-radius:5px 18px 18px 5px}
.resources-senior-page:not(.junior-resources-page) .flip-book-spine{background:linear-gradient(180deg,transparent,rgba(49,139,211,.52) 12%,rgba(49,139,211,.24) 50%,rgba(49,139,211,.52) 88%,transparent);box-shadow:2px 0 8px rgba(25,93,149,.18)}
.resources-senior-page:not(.junior-resources-page) .flip-book-page{border-color:rgba(49,139,211,.52);box-shadow:0 10px 22px rgba(25,93,149,.16),inset 0 0 20px rgba(49,139,211,.07)}
.resources-senior-page:not(.junior-resources-page) .flip-book-page{background:var(--resource-card-fill);backdrop-filter:none;-webkit-backdrop-filter:none}
.resources-senior-page:not(.junior-resources-page) .flip-book-page{--border-text-depth:12px;background:transparent;border:0;box-shadow:none;backdrop-filter:none;-webkit-backdrop-filter:none}
.resources-senior-page:not(.junior-resources-page) :deep(.flip-book-page::before){display:none!important}
.resources-senior-page:not(.junior-resources-page) :deep(.flip-book-page>.border-text-frame){opacity:.26}
.resources-senior-page:not(.junior-resources-page) .flip-book-spine{left:calc(50% - 6px);width:12px;background:transparent;box-shadow:none;z-index:3;overflow:visible}
.resources-senior-page:not(.junior-resources-page) .shared-book-frame{inset:0;z-index:4;color:#318bd3;opacity:1}
.resources-senior-page:not(.junior-resources-page) .shared-book-frame>.shared-border-text,.resources-senior-page:not(.junior-resources-page) .shared-book-frame>.shared-frame-corner,.resources-senior-page:not(.junior-resources-page) .flip-book-spine>.spine-text,.resources-senior-page:not(.junior-resources-page) .flip-book-spine>.spine-join{display:none}
.resources-senior-page:not(.junior-resources-page) .book-border-text,.resources-senior-page:not(.junior-resources-page) .book-spine-text,.resources-senior-page:not(.junior-resources-page) .book-spine-join{position:absolute;display:block;overflow:hidden;color:#318bd3;opacity:.26;font-size:9px;font-weight:700;line-height:1;letter-spacing:.02em;pointer-events:none;white-space:nowrap}
.resources-senior-page:not(.junior-resources-page) .book-border-text{max-width:calc(100% - 24px)}
.resources-senior-page:not(.junior-resources-page) .book-border-top,.resources-senior-page:not(.junior-resources-page) .book-border-bottom{right:12px;left:12px;text-align:left}
.resources-senior-page:not(.junior-resources-page) .book-border-top{top:0}.resources-senior-page:not(.junior-resources-page) .book-border-bottom{bottom:0;transform:rotate(180deg)}
.resources-senior-page:not(.junior-resources-page) .book-border-top,.resources-senior-page:not(.junior-resources-page) .book-border-bottom{-webkit-mask-image:linear-gradient(to right,#000 0,#000 calc(50% - 62px),transparent calc(50% - 62px),transparent calc(50% + 62px),#000 calc(50% + 62px),#000 100%);mask-image:linear-gradient(to right,#000 0,#000 calc(50% - 62px),transparent calc(50% - 62px),transparent calc(50% + 62px),#000 calc(50% + 62px),#000 100%)}
.resources-senior-page:not(.junior-resources-page) .book-border-right,.resources-senior-page:not(.junior-resources-page) .book-border-left{top:12px;bottom:12px;writing-mode:vertical-rl;text-orientation:mixed;text-align:start}
.resources-senior-page:not(.junior-resources-page) .book-border-right{right:0}.resources-senior-page:not(.junior-resources-page) .book-border-left{left:0;transform:rotate(180deg)}
.resources-senior-page:not(.junior-resources-page) .book-spine-text{top:12px;bottom:12px;left:0;width:12px;writing-mode:vertical-rl;text-orientation:mixed;text-align:left}
.resources-senior-page:not(.junior-resources-page) .book-spine-join{width:62px;height:10px;color:#318bd3;font-family:Consolas,monospace;font-size:8px;font-style:normal;line-height:10px}
.resources-senior-page:not(.junior-resources-page) .book-spine-join-top-left{top:-3px;left:-56px;transform:rotate(10deg);transform-origin:100% 50%;text-align:right}
.resources-senior-page:not(.junior-resources-page) .book-spine-join-top-right{top:-3px;left:6px;transform:rotate(-10deg);transform-origin:0 50%;text-align:left}
.resources-senior-page:not(.junior-resources-page) .book-spine-join-bottom-left{bottom:-3px;left:-56px;transform:rotate(-10deg);transform-origin:100% 50%;text-align:right}
.resources-senior-page:not(.junior-resources-page) .book-spine-join-bottom-right{bottom:-3px;left:6px;transform:rotate(10deg);transform-origin:0 50%;text-align:left}
.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-chinese .book-border-text,.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-chinese .book-spine-text,.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-chinese .book-spine-join{font-family:'FZCaoShu-S09S','STXingkai','FZShuTi','KaiTi',cursive;font-style:italic}
.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-physics .book-border-text,.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-physics .book-spine-text,.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-physics .book-spine-join{font-family:'Segoe Print','Comic Sans MS','KaiTi',cursive}
.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-history .book-border-text,.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-history .book-spine-text,.resources-senior-page:not(.junior-resources-page) .flip-book-workbench.book-border-history .book-spine-join{font-family:'STKaiti','KaiTi','SimKai',serif}
.resources-senior-page:not(.junior-resources-page) .shared-border-top,.resources-senior-page:not(.junior-resources-page) .shared-border-bottom{-webkit-mask-image:linear-gradient(to right,#000 0,#000 calc(50% - 62px),transparent calc(50% - 62px),transparent calc(50% + 62px),#000 calc(50% + 62px),#000 100%);mask-image:linear-gradient(to right,#000 0,#000 calc(50% - 62px),transparent calc(50% - 62px),transparent calc(50% + 62px),#000 calc(50% + 62px),#000 100%)}
.resources-senior-page:not(.junior-resources-page) :deep(.flip-book-page>.border-text-frame){display:none!important}
.resources-senior-page:not(.junior-resources-page) :deep(.flip-book-page:hover){transform:none;box-shadow:none}
.resources-senior-page:not(.junior-resources-page) .spine-text{position:absolute;display:block;overflow:hidden;color:#318bd3;opacity:.26;font-size:9px;font-weight:700;line-height:1;letter-spacing:.02em;pointer-events:none;white-space:nowrap}
.resources-senior-page:not(.junior-resources-page) .spine-text{top:12px;bottom:12px;left:0;width:12px;writing-mode:vertical-rl;text-orientation:mixed;text-align:left}
.resources-senior-page:not(.junior-resources-page) .spine-join{position:absolute;display:block;width:62px;height:10px;overflow:hidden;color:rgba(49,139,211,.26);font-family:Consolas,monospace;font-size:8px;font-style:normal;font-weight:700;line-height:10px;white-space:nowrap;pointer-events:none}
.resources-senior-page:not(.junior-resources-page) .spine-join-top-left{top:-3px;left:-56px;transform:rotate(10deg);transform-origin:100% 50%;text-align:right}
.resources-senior-page:not(.junior-resources-page) .spine-join-top-right{top:-3px;left:6px;transform:rotate(-10deg);transform-origin:0 50%;text-align:left}
.resources-senior-page:not(.junior-resources-page) .spine-join-bottom-left{bottom:-3px;left:-56px;transform:rotate(-10deg);transform-origin:100% 50%;text-align:right}
.resources-senior-page:not(.junior-resources-page) .spine-join-bottom-right{bottom:-3px;left:6px;transform:rotate(10deg);transform-origin:0 50%;text-align:left}
.resources-senior-page:not(.junior-resources-page) .book-page-label,.resources-senior-page:not(.junior-resources-page) .agent-book-item-head{color:#247fc5}
.resources-senior-page:not(.junior-resources-page) .flip-book-page h3,.resources-senior-page:not(.junior-resources-page) .agent-book-item h4,.resources-senior-page:not(.junior-resources-page) .book-status-banner strong{color:#244b68}
.resources-senior-page:not(.junior-resources-page) .book-context-list div{border-left-color:rgba(49,139,211,.62);background:rgba(234,246,255,.70)}
.resources-senior-page:not(.junior-resources-page) .book-context-list dt,.resources-senior-page:not(.junior-resources-page) .book-empty-state,.resources-senior-page:not(.junior-resources-page) .book-status-banner p,.resources-senior-page:not(.junior-resources-page) .agent-book-header p,.resources-senior-page:not(.junior-resources-page) .agent-book-item p{color:#66849a}
.resources-senior-page:not(.junior-resources-page) .book-context-list dd{color:#285b82}
.resources-senior-page:not(.junior-resources-page) .resource-order-list li,.resources-senior-page:not(.junior-resources-page) .agent-book-item{color:#52728a;background:rgba(236,247,255,.66);border-color:rgba(49,139,211,.24)}
.resources-senior-page:not(.junior-resources-page) .resource-order-list b,.resources-senior-page:not(.junior-resources-page) .resource-stage{background:#318bd3}
.resources-senior-page:not(.junior-resources-page) .book-empty-state>.el-icon,.resources-senior-page:not(.junior-resources-page) .book-status-banner>.el-icon,.resources-senior-page:not(.junior-resources-page) .agent-book-header .el-button{color:#318bd3}
.resources-senior-page:not(.junior-resources-page) .book-empty-state h3{color:#244b68}
.resources-senior-page:not(.junior-resources-page) .book-status-banner{border-left-color:#318bd3;background:rgba(229,244,255,.76)}
.resources-senior-page:not(.junior-resources-page) .book-generated-state .book-status-banner,.resources-senior-page:not(.junior-resources-page) .book-generated-state .book-status-banner.is-failed{background:transparent}
.resources-senior-page:not(.junior-resources-page) .resource-kind{color:#247fc5;background:rgba(220,240,255,.88)}
.resources-senior-page:not(.junior-resources-page) .recommendation-score{color:#52728a}
.resources-senior-page:not(.junior-resources-page) .recommendation-score::before{background:radial-gradient(circle,rgba(246,251,255,.96) 50%,transparent 53%),conic-gradient(#318bd3 var(--recommendation-score),rgba(49,139,211,.18) 0)}
.resources-senior-page:not(.junior-resources-page) .agent-book-item p strong{color:#426984}
.resources-senior-page:not(.junior-resources-page) .agent-book-item small{color:#7892a6}
.resources-senior-page:not(.junior-resources-page) .book-arrow{color:#247fc5;background:rgba(242,249,255,.94);box-shadow:0 5px 14px rgba(25,93,149,.16)}
.resources-senior-page:not(.junior-resources-page) .book-arrow:hover:not(:disabled){background:#e5f3ff}
.resources-senior-page:not(.junior-resources-page) .flip-book-workbench :deep(.el-button--primary){background:#1689ff;border-color:#1689ff}
.resources-senior-page:not(.junior-resources-page) .flip-book-workbench :deep(.el-button--primary:hover),.resources-senior-page:not(.junior-resources-page) .flip-book-workbench :deep(.el-button--primary:focus){background:#0876e8;border-color:#0876e8}
.resources-senior-page:not(.junior-resources-page) :deep(.history-batch){padding-top:18px;border-top:0}
.resources-senior-page:not(.junior-resources-page) :deep(.upload-workbench){--senior-bg-glass-card:var(--resource-card-fill);background:transparent!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important}
.resources-senior-page:not(.junior-resources-page) :deep(.upload-workbench::before){background:var(--resource-card-fill)!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important}
.resources-senior-page:not(.junior-resources-page) :deep(.history-batch){--senior-bg-glass-card:transparent;background:transparent!important;box-shadow:none!important}
.resources-senior-page:not(.junior-resources-page) :deep(.history-batch::before){background:transparent!important;backdrop-filter:none!important;-webkit-backdrop-filter:none!important}
.resources-senior-page:not(.junior-resources-page) :deep(.history-batch:hover){box-shadow:none!important;transform:none!important}
@media(prefers-reduced-motion:reduce){.flip-book-right{animation:none}.book-arrow{transition:none}}
.upload-workbench{display:flex;align-items:center;justify-content:space-between;gap:18px;margin:16px 24px 0;padding:24px 30px;border:0;background:transparent}
.upload-workbench h3,.upload-workbench p{margin:0}.upload-workbench h3{margin-top:3px;color:#244b68;font-size:15px}.upload-workbench p{margin-top:4px;color:#66849a;font-size:10px}.upload-kicker{color:#318bd3;font-size:10px;font-weight:800}.upload-controls{display:flex;order:3;align-items:center;justify-content:flex-end;gap:8px;min-width:0;margin-left:auto}.upload-topic{width:220px}.upload-status{display:block;order:2;color:#31805d;font-size:10px}
.resource-shell{padding:0;overflow:hidden}.junior-resources-page .resource-shell{overflow:visible;border:0!important;background:transparent!important;box-shadow:none!important;padding:0!important}.junior-resources-page :deep(.resource-shell){border:0!important;background:transparent!important;box-shadow:none!important}.junior-resources-page :deep(.resource-shell::before),.junior-resources-page :deep(.resource-shell::after){display:none!important}.page-head,.workbench-head,.collection-head{display:flex;align-items:center;justify-content:space-between;gap:18px}.page-head{padding:22px 24px 16px;border-bottom:1px solid var(--senior-border-soft)}.page-head h2,.page-head p,.workbench-head h3,.collection-head h3,.collection-head p{margin:0}.page-head h2{color:var(--senior-text-main);font-size:22px}.page-head p,.collection-head p{margin-top:4px;color:var(--senior-text-sub);font-size:11px}
.plan-workbench{margin:18px 24px 0;border:1px solid rgba(49,139,211,.25);background:rgba(248,252,255,.52)}.workbench-head{padding:16px 18px}.workbench-head span{color:#318bd3;font-size:10px;font-weight:800}.workbench-head h3{margin-top:3px;color:var(--senior-text-main);font-size:16px}.workbench-status{display:flex;align-items:center;gap:10px}.workbench-status>b{padding:5px 9px;border:1px solid rgba(49,139,211,.26);border-radius:4px;color:#247fc5;background:#fff;font-size:10px;white-space:nowrap}.workbench-status>b.status-draft{color:#9a6a13;border-color:#e5c97c;background:#fffaf0}.workbench-status>b.status-confirmed{color:#247fc5}.workbench-status>b.status-completed{color:#31805d;border-color:#91c9ae;background:#f2fbf6}.workbench-status>b.status-failed{color:#b44756;border-color:#e1a7ae;background:#fff5f6}
.plan-tabs{display:flex;border-top:1px solid rgba(49,139,211,.16);border-bottom:1px solid rgba(49,139,211,.16);background:rgba(255,255,255,.38)}.plan-tabs button{position:relative;display:flex;align-items:center;justify-content:center;gap:7px;min-width:180px;padding:11px 18px;border:0;border-right:1px solid rgba(49,139,211,.14);color:#66849a;background:transparent;font-size:12px;cursor:pointer}.plan-tabs button.active{color:#247fc5;background:#fff;font-weight:800}.plan-tabs button.active:after{position:absolute;right:0;bottom:-1px;left:0;height:2px;background:#318bd3;content:''}.plan-tabs i{display:grid;place-items:center;min-width:18px;height:18px;border-radius:9px;color:#fff;background:#318bd3;font-size:9px;font-style:normal}
.plan-panel,.agent-panel{padding:18px}.plan-context{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:8px}.plan-context span{padding:9px 11px;border-left:2px solid rgba(49,139,211,.45);color:var(--senior-text-sub);font-size:10px}.plan-context strong{display:block;margin-top:3px;color:#285b82;font-size:11px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.plan-empty,.panel-loading{min-height:190px;display:flex;flex-direction:column;align-items:center;justify-content:center;text-align:center;color:#7892a6}.plan-empty>.el-icon{font-size:34px;color:#318bd3}.plan-empty h4,.panel-loading strong{margin:10px 0 4px;color:#244b68;font-size:14px}.plan-empty p,.panel-loading span{max-width:620px;margin:0 0 14px;font-size:11px;line-height:1.7}.plan-empty.compact{min-height:230px}
.plan-summary{margin-top:14px}.plan-banner{display:flex;align-items:flex-start;gap:10px;padding:12px 14px;border-left:3px solid #318bd3;background:rgba(49,139,211,.07)}.plan-banner>.el-icon{margin-top:2px;font-size:18px}.plan-banner strong{color:#244b68;font-size:12px}.plan-banner p{margin:4px 0 0;color:#66849a;font-size:10px;line-height:1.6}.plan-banner.is-draft{border-color:#d4a63d;background:#fffaf0}.plan-banner.is-failed{border-color:#c95c6b;background:#fff5f6}.plan-banner.is-completed{border-color:#55a77d;background:#f2fbf6}.plan-details{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:1px;margin:12px 0;background:rgba(49,139,211,.12)}.plan-details>div{padding:10px 12px;background:rgba(255,255,255,.76)}.plan-details dt{color:#7892a6;font-size:9px}.plan-details dd{margin:4px 0 0;color:#285b82;font-size:11px;line-height:1.5}.plan-actions{display:flex;justify-content:center;gap:9px;padding-top:3px}
.agent-return{padding:12px 14px;border-left:3px solid #318bd3;background:rgba(255,255,255,.55)}.agent-return h4{margin:0 0 8px;color:#285b82;font-size:12px}.agent-return pre{max-height:150px;margin:0;overflow:auto;color:#52728a;font:10px/1.7 system-ui;white-space:pre-wrap}.plan-item-grid{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px;margin-top:12px}.plan-item-grid article{display:grid;grid-template-columns:auto auto 1fr;gap:9px;align-items:start;min-width:0;padding:11px;border:1px solid rgba(49,139,211,.18);background:rgba(255,255,255,.54)}.plan-item-grid article>.el-icon{margin-top:3px;color:#318bd3;font-size:19px}.item-no{color:#9ab0c0;font-size:10px}.plan-item-grid article div:last-child{min-width:0}.plan-item-grid span{color:#318bd3;font-size:9px}.plan-item-grid h5{margin:4px 0;color:#285b82;font-size:11px}.plan-item-grid p{margin:0;color:#7892a6;font-size:9px;line-height:1.5}
.generation-trace{margin-top:14px;padding:14px;border:1px solid rgba(49,139,211,.2);background:rgba(255,255,255,.48)}.generation-trace>header{display:flex;align-items:center;justify-content:space-between;margin-bottom:9px}.generation-trace h4{margin:0;color:#285b82;font-size:12px}.generation-trace>header span{color:#66849a;font-size:10px}.generation-trace article{display:grid;grid-template-columns:54px minmax(0,1fr) auto;align-items:center;gap:10px;padding:9px 0;border-top:1px solid rgba(49,139,211,.12)}.generation-trace article>b{padding:4px 6px;text-align:center;color:#7b8790;background:#edf1f4;font-size:9px}.generation-trace article>b.call-running{color:#247fc5;background:#e9f5ff}.generation-trace article>b.call-completed{color:#31805d;background:#edf9f2}.generation-trace article>b.call-planned{color:#886f1f;background:#fff9dd}.generation-trace article>b.call-reused{color:#5c5ba4;background:#f0efff}.generation-trace article>b.call-failed{color:#b44756;background:#fff0f2}.generation-trace article strong{display:block;color:#285b82;font-size:10px}.generation-trace article p{margin:3px 0 0;color:#7892a6;font-size:9px}.generation-trace article>span{color:#52728a;font-size:9px}.generation-trace>.el-button{display:block;margin:12px auto 0}
.resource-collection{position:relative;padding:22px 24px 26px;isolation:isolate}.junior-resources-page .resource-collection.projector-collection{margin:18px 24px 26px;padding:58px 7% 42px;overflow:visible}.junior-resources-page .resource-collection.projector-collection::before{position:absolute;inset:0;z-index:0;background:url('@/assets/images/junior-projector-screen-frame.png') center / 100% 100% no-repeat;content:'';pointer-events:none}.junior-resources-page .resource-collection.projector-collection>*{position:relative;z-index:1}.collection-head h3{color:var(--senior-text-main);font-size:16px}.collection-switch{display:flex;border:1px solid rgba(49,139,211,.24)}.collection-switch button{padding:8px 13px;border:0;border-right:1px solid rgba(49,139,211,.18);color:#66849a;background:rgba(255,255,255,.42);font-size:11px;cursor:pointer}.collection-switch button:last-child{border-right:0}.collection-switch button.active{color:#fff;background:#318bd3}.collection-switch b{margin-left:5px}.resource-filters{display:flex;align-items:center;gap:7px;margin:14px 0}.resource-filters>button:not(.el-button){padding:6px 11px;border:1px solid rgba(49,139,211,.22);border-radius:3px;color:#66849a;background:rgba(255,255,255,.45);font-size:10px;cursor:pointer}.resource-filters>button.active{color:#fff;background:#318bd3}.resource-filters .el-button{margin-left:auto}
.resource-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(225px,1fr));gap:12px}.learning-resource{display:flex;flex-direction:column;min-height:220px;padding:16px;border:1px solid var(--senior-border-soft);border-radius:6px;background:rgba(255,255,255,.42)}.learning-resource.done{border-color:rgba(67,170,124,.5)}.learning-resource.locked{opacity:.6}.learning-resource.historical{min-height:205px;opacity:.58;filter:grayscale(.35)}.resource-icon{color:#318bd3;font-size:30px}.resource-type{margin-top:8px;color:#247fc5;font-size:10px;font-weight:800}.learning-resource h3{margin:7px 0;color:var(--senior-text-main);font-size:14px}.learning-resource p{flex:1;margin:0;color:var(--senior-text-sub);font-size:10px;line-height:1.6}.resource-batch{margin:9px 0;padding-top:8px;border-top:1px dashed var(--senior-border-soft);color:#7892a6;font-size:9px}.resource-actions{display:flex;gap:7px}.junior-resources-page .learning-resource.compact,.junior-resources-page .learning-resource.historical{min-height:154px}.junior-resources-page .resource-card-head{display:flex;align-items:center;justify-content:space-between;gap:8px;min-width:0}.junior-resources-page .resource-title-row{display:flex;align-items:center;gap:8px;min-width:0}.junior-resources-page .resource-title-row .resource-icon,.junior-resources-page .resource-title-row>.el-icon{flex:0 0 auto;color:#318bd3;font-size:22px}.junior-resources-page .resource-title-row h3{min-width:0;margin:0;color:var(--senior-text-main);font-size:14px;line-height:1.35;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.junior-resources-page .resource-card-head :deep(.generation-provenance){flex:0 0 auto;margin:0}.junior-resources-page .resource-chapter{flex:1;margin:14px 0 8px;line-height:1.42}.junior-resources-page .learning-resource.compact .resource-actions,.junior-resources-page .learning-resource.historical>.el-button{margin-top:auto}.junior-resources-page .learning-resource.compact .resource-actions :deep(.el-button--primary){color:#fff;background:#00b96b;border-color:#00b96b;font-weight:900}.junior-resources-page .learning-resource.compact .resource-actions :deep(.el-button--primary:hover),.junior-resources-page .learning-resource.compact .resource-actions :deep(.el-button--primary:focus){color:#fff;background:#00a85a;border-color:#00a85a}.resource-empty{min-height:230px;display:flex;flex-direction:column;align-items:center;justify-content:center;color:var(--senior-text-sub);text-align:center}.resource-empty h3{margin:0;color:var(--senior-text-main)}.resource-empty p{font-size:11px}.history-list{display:grid;gap:16px}.history-batch{padding-top:12px;border-top:1px solid rgba(49,139,211,.2)}.history-batch>header{display:flex;align-items:center;justify-content:space-between;margin-bottom:9px}.history-batch>header strong,.history-batch>header span{display:block}.history-batch>header strong{color:#285b82;font-size:12px}.history-batch>header span{margin-top:2px;color:#7892a6;font-size:9px}.history-batch>header>b{color:#66849a;font-size:10px}
.resource-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(225px,1fr));gap:12px}.learning-resource{display:flex;flex-direction:column;min-height:220px;padding:16px;border:1px solid var(--senior-border-soft);border-radius:6px;background:rgba(255,255,255,.42)}.learning-resource.done{border-color:rgba(67,170,124,.5)}.learning-resource.locked{opacity:.6}.learning-resource.historical{min-height:205px;opacity:.58;filter:grayscale(.35)}.resource-icon{color:#318bd3;font-size:30px}.resource-type{margin-top:8px;color:#247fc5;font-size:10px;font-weight:800}.learning-resource h3{margin:7px 0;color:var(--senior-text-main);font-size:14px}.learning-resource p{flex:1;margin:0;color:var(--senior-text-sub);font-size:10px;line-height:1.6}.resource-batch{margin:9px 0;padding-top:8px;border-top:1px dashed var(--senior-border-soft);color:#7892a6;font-size:9px}.resource-actions{display:flex;gap:7px}.junior-resources-page .learning-resource.compact,.junior-resources-page .learning-resource.historical{min-height:154px}.junior-resources-page .resource-card-head{display:flex;align-items:center;justify-content:space-between;gap:8px;min-width:0}.junior-resources-page .resource-title-row{display:flex;align-items:center;gap:8px;min-width:0}.junior-resources-page .resource-title-row .resource-icon,.junior-resources-page .resource-title-row>.el-icon{flex:0 0 auto;color:#318bd3;font-size:22px}.junior-resources-page .resource-title-row h3{min-width:0;margin:0;color:var(--senior-text-main);font-size:14px;line-height:1.35;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.junior-resources-page .resource-card-head :deep(.generation-provenance){flex:0 0 auto;margin:0}.junior-resources-page .resource-chapter{flex:1;margin:14px 0 8px;line-height:1.42}.junior-resources-page .learning-resource.compact .resource-actions,.junior-resources-page .learning-resource.historical>.el-button{margin-top:auto}.junior-resources-page .learning-resource.compact .resource-actions :deep(.el-button--primary){color:#fff;background:#00b96b;border-color:#00b96b;font-weight:900}.junior-resources-page .learning-resource.compact .resource-actions :deep(.el-button--primary:hover),.junior-resources-page .learning-resource.compact .resource-actions :deep(.el-button--primary:focus){color:#fff;background:#00a85a;border-color:#00a85a}.junior-resources-page :deep(.learning-resource.compact){min-height:154px}.junior-resources-page :deep(.resource-card-head){display:flex!important;align-items:center!important;justify-content:space-between!important;gap:8px!important;width:100%;min-width:0}.junior-resources-page :deep(.resource-title-row){display:flex!important;flex:1 1 auto!important;flex-direction:row!important;align-items:center!important;gap:8px!important;min-width:0}.junior-resources-page :deep(.resource-title-row>.el-icon){display:inline-flex!important;flex:0 0 auto!important;color:#318bd3!important;font-size:22px!important}.junior-resources-page :deep(.resource-title-row h3){min-width:0!important;margin:0!important;color:var(--senior-text-main)!important;font-size:14px!important;line-height:1.35!important;overflow:hidden!important;text-overflow:ellipsis!important;white-space:nowrap!important}.junior-resources-page :deep(.resource-card-head .generation-provenance){flex:0 0 auto!important;margin:0 0 0 auto!important}.junior-resources-page :deep(.learning-resource.compact .resource-chapter){flex:1;margin:14px 0 8px;line-height:1.42}.junior-resources-page :deep(.learning-resource.compact .resource-actions){margin-top:auto}.junior-resources-page :deep(.learning-resource.compact .resource-actions .el-button--primary){color:#fff!important;background:#00b96b!important;border-color:#00b96b!important;font-weight:900!important}.junior-resources-page :deep(.learning-resource.compact .resource-actions .el-button--primary:hover),.junior-resources-page :deep(.learning-resource.compact .resource-actions .el-button--primary:focus){color:#fff!important;background:#00a85a!important;border-color:#00a85a!important}.resource-empty{min-height:230px;display:flex;flex-direction:column;align-items:center;justify-content:center;color:var(--senior-text-sub);text-align:center}.resource-empty h3{margin:0;color:var(--senior-text-main)}.resource-empty p{font-size:11px}.history-list{display:grid;gap:16px}.history-batch{padding-top:12px;border-top:1px solid rgba(49,139,211,.2)}.history-batch>header{display:flex;align-items:center;justify-content:space-between;margin-bottom:9px}.history-batch>header strong,.history-batch>header span{display:block}.history-batch>header strong{color:#285b82;font-size:12px}.history-batch>header span{margin-top:2px;color:#7892a6;font-size:9px}.history-batch>header>b{color:#66849a;font-size:10px}
.resources-senior-page :deep(.resource-card-head){display:flex!important;align-items:center!important;justify-content:space-between!important;gap:8px!important;width:100%;min-width:0}.resources-senior-page :deep(.resource-title-row){display:flex!important;flex:1 1 auto!important;align-items:center!important;gap:8px!important;min-width:0}.resources-senior-page :deep(.resource-title-row>.el-icon){display:inline-flex!important;flex:0 0 auto!important;color:#318bd3!important;font-size:22px!important}.resources-senior-page :deep(.resource-title-row h3){min-width:0!important;margin:0!important;color:var(--senior-text-main)!important;font-size:14px!important;line-height:1.35!important;overflow:hidden!important;text-overflow:ellipsis!important;white-space:nowrap!important}.resources-senior-page :deep(.resource-card-head .generation-provenance){flex:0 0 auto!important;margin:0 0 0 auto!important}.resources-senior-page :deep(.learning-resource.compact .resource-chapter){flex:1;margin:14px 0 8px;line-height:1.42}.resources-senior-page :deep(.learning-resource.compact .resource-actions){margin-top:auto}@media(max-width:900px){.page-head,.workbench-head,.collection-head,.upload-workbench{align-items:flex-start;flex-direction:column}.workbench-status{width:100%;justify-content:space-between}.upload-controls{width:100%;min-width:0}.upload-topic{flex:1;width:auto}.plan-context,.plan-details,.plan-item-grid{grid-template-columns:1fr}.plan-tabs button{min-width:0;flex:1}.collection-switch{width:100%}.collection-switch button{flex:1}.resource-filters{flex-wrap:wrap}.resource-filters .el-button{margin-left:0}}
.resources-senior-page:not(.junior-resources-page) :deep(.learning-resource){background:var(--resource-card-fill);backdrop-filter:none;-webkit-backdrop-filter:none}
.junior-resources-page .flip-book-page,
.junior-resources-page .learning-resource {
  background: rgba(255, 255, 255, .42);
  backdrop-filter: blur(8px);
  -webkit-backdrop-filter: blur(8px);
}
.junior-resources-page .shared-book-frame,
.junior-resources-page .flip-book-spine {
  display: none !important;
}
@media(max-width:760px){
  .flip-book-workbench{grid-template-columns:1fr;height:auto;gap:12px;margin:14px 14px 0}
  .flip-book-spine{display:none}
  .flip-book-page{height:360px;min-height:360px;padding:18px}
  .flip-book-left,.flip-book-right{border:3px solid rgba(82,143,77,.56);border-radius:10px 11px 8px 12px}
  .book-arrow{top:180px}
  .book-arrow-left{left:-8px}
  .book-arrow-right{right:-8px}
}
</style>
