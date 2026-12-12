<template>
  <header class="junior-header">
    <div class="brand" @click="router.push('/')">
      <div class="brand-logo-shell">
        <img class="brand-logo" src="@/assets/images/zhiban-ark-logo.png" alt="智伴方舟" />
      </div>
    </div>

    <div ref="subjectWheelAnchor" class="subject-wheel-anchor">
      <Teleport to="body" :disabled="!guideVisible">
        <div class="subject-wheel-menu" :class="{ 'subject-wheel-menu--floating': guideVisible }" :style="guideVisible ? floatingSubjectStyle : undefined">
          <OptionWheel
            :items="subjectNames"
            :default-selected="currentSubjectIndex"
            text-color="#5b8062"
            active-color="#245c37"
            inactive-color="#86a08b"
            side="right"
            orientation="horizontal"
            :font-size="0.74"
            :active-font-size="2"
            :spacing="8.4"
            :curve="0.2"
            :tilt="14"
            :blur="0.04"
            :fade="0.48"
            :min-opacity="0.2"
            :visible-steps="1"
            :smoothing="180"
            :inset="0"
            :item-min-width="52"
            :item-padding-x="4"
            :center-gap="65"
            :inactive-offset-y="20"
            loop
            draggable
            dock-magnify
            @change="onSubjectWheelChange"
          />
          <div class="current-subject-scramble" aria-hidden="true">
            <ScrambledText
              :key="userStore.currentSubject"
              :text="userStore.currentSubject"
              :duration="1.2"
              :speed="0.5"
              :auto-interval="10000"
              scramble-chars=".:"
            />
          </div>
        </div>
      </Teleport>
    </div>
    <div class="header-tools">
      <button class="sketch-chip level-chip dock-magnify-item" type="button" aria-label="查看积分排名" @click="openPointsRanking">
        Lv.{{ userStore.level }} · {{ userStore.points }} 分
      </button>
      <el-dropdown class="sketch-dropdown" trigger="click" @command="onCommand">
        <button class="sketch-chip user-chip dock-magnify-item" type="button">{{ displayName }} <span>⌄</span></button>
        <template #dropdown>
          <el-dropdown-menu class="sketch-menu user-menu">
            <el-dropdown-item command="personal">个人信息</el-dropdown-item>
            <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <el-dialog
      v-model="rankingVisible"
      class="junior-points-dialog"
      width="min(680px, calc(100vw - 28px))"
      :show-close="false"
      append-to-body
      destroy-on-close
      @opened="onRankingOpened"
    >
      <template #header>
        <div class="points-dialog-header">
          <div>
            <span class="points-dialog-kicker">学习积分榜</span>
            <h2>继续学习，向前冲！</h2>
          </div>
          <button class="points-dialog-close" type="button" aria-label="关闭积分排名" title="关闭" @click="rankingVisible = false">
            <Close />
          </button>
        </div>
      </template>

      <div class="points-dialog-body">
        <p class="points-dialog-summary">您当前{{ currentPoints }}分，排名{{ currentRank }}，学习和练习可以获得积分，继续加油哦！</p>

        <div class="points-ranking-list" aria-live="polite">
          <div v-if="rankingLoading" class="points-ranking-empty">正在加载积分排名...</div>
          <div v-else-if="!visibleRanking.length" class="points-ranking-empty">暂时还没有积分记录</div>
          <div
            v-for="row in visibleRanking"
            :key="row.userId"
            class="points-ranking-row"
            :class="{ 'is-current': sameUser(row.userId, userStore.userId) }"
          >
            <div class="points-ranking-user">
              <strong class="points-ranking-rank">{{ row.rank }}</strong>
              <span class="points-ranking-name">{{ rowDisplayName(row) }}</span>
            </div>
            <div class="points-ranking-bar-wrap">
              <div class="points-ranking-bar" :style="{ width: barWidth(row.points) }"></div>
            </div>
            <strong class="points-ranking-score">{{ row.points }}分</strong>
          </div>
        </div>

        <div class="points-search-area">
          <label for="points-user-search">添加同学查看排名</label>
          <div class="points-search-line">
            <el-input
              id="points-user-search"
              v-model="searchKeyword"
              clearable
              placeholder="输入用户名搜索"
              @keyup.enter="searchPointsUsers"
            />
            <button class="points-search-button" type="button" :disabled="!searchKeyword.trim() || rankingLoading" @click="searchPointsUsers">搜索</button>
          </div>
          <div v-if="searchResults.length" class="points-search-results">
            <button v-for="row in searchResults" :key="row.userId" class="points-search-result" type="button" @click="addRankingUser(row)">
              <span>{{ rowDisplayName(row) }}（{{ row.username }}）</span>
              <CirclePlus />
            </button>
          </div>
          <div v-if="addedUsers.length" class="points-added-tags" aria-label="已添加用户">
            <span v-for="row in addedUsers" :key="row.userId" class="points-added-tag">
              {{ rowDisplayName(row) }}
              <button type="button" :aria-label="`删除${rowDisplayName(row)}`" title="删除" @click="removeRankingUser(row.userId)">
                <Close />
              </button>
            </span>
          </div>
          <p v-if="addedUsers.length >= 20" class="points-search-hint">最多添加20位同学</p>
        </div>
      </div>

      <div v-if="rankingCelebrating" :key="rankingCelebrationKey" class="ranking-celebration" aria-hidden="true">
        <i v-for="piece in 14" :key="piece" :class="`ranking-celebration-piece piece-${piece}`"></i>
      </div>
    </el-dialog>
  </header>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { CirclePlus, Close } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { getPointsRanking } from '@/api/user'
import { getSubjects, isWorkflowSubjectAvailable } from '@/config/subjects'
import OptionWheel from '@/components/OptionWheel.vue'
import ScrambledText from '@/components/ScrambledText.vue'

const router = useRouter()
const userStore = useUserStore()
const subjects = computed(() => getSubjects(userStore.stage))
const subjectNames = computed(() => subjects.value.map(subject => subject.name))
const currentSubjectIndex = computed(() => Math.max(subjectNames.value.indexOf(userStore.currentSubject), 0))
const subjectWheelAnchor = ref(null)
const guideVisible = ref(false)
const floatingSubjectStyle = ref({})
let subjectWheelObserver
const displayName = computed(() => String(userStore.nickname || userStore.username).replace(/（.*?）|\(.*?\)/g, '').trim())
const rankingVisible = ref(false)
const rankingLoading = ref(false)
const rankingCelebrating = ref(false)
const rankingCelebrationKey = ref(0)
const searchKeyword = ref('')
const searchResults = ref([])
const allRanking = ref([])
const currentRanking = ref(null)
const addedUsers = ref([])
let rankingCelebrationTimer

const currentPoints = computed(() => Number(currentRanking.value?.points ?? userStore.points ?? 0))
const currentRank = computed(() => Number(currentRanking.value?.rank || 0))
const visibleRanking = computed(() => {
  const all = allRanking.value
  if (addedUsers.value.length) {
    const selectedIds = new Set([userStore.userId, ...addedUsers.value.map(row => row.userId)].map(normalizeUserId))
    return all.filter(row => selectedIds.has(normalizeUserId(row.userId))).sort((a, b) => a.rank - b.rank)
  }
  if (all.length < 9) return all
  if (currentPoints.value === 0) {
    return [...all.filter(row => Number(row.points) > 0).slice(0, 8), currentRanking.value].filter(Boolean)
  }
  const currentIndex = all.findIndex(row => sameUser(row.userId, userStore.userId))
  if (currentIndex < 0) return all.slice(0, 9)
  const start = currentIndex < 4
    ? 0
    : currentIndex > all.length - 5
      ? all.length - 9
      : currentIndex - 4
  return all.slice(start, start + 9)
})
const maxVisiblePoints = computed(() => Math.max(1, ...visibleRanking.value.map(row => Number(row.points) || 0)))

function onSubjectChange(name, notify = true) {
  if (name === userStore.currentSubject) return
  userStore.setSubject(name)
  if (notify) {
    if (isWorkflowSubjectAvailable(userStore.stage, name)) ElMessage.success(`已切换到${name}`)
    else if (!guideVisible.value) ElMessage.info('当前科目暂未开发，敬请期待')
  }
}

function onSubjectWheelChange(_, name) {
  onSubjectChange(name, true)
}

function rowDisplayName(row) {
  return String(row?.nickname || row?.username || '未命名用户')
    .replace(/（.*?）|\(.*?\)/g, '').trim() || '未命名用户'
}

function normalizeUserId(userId) {
  return String(userId ?? '')
}

function sameUser(left, right) {
  return normalizeUserId(left) === normalizeUserId(right)
}

function barWidth(points) {
  const value = Number(points) || 0
  return `${value > 0 ? Math.max(8, Math.round(value / maxVisiblePoints.value * 100)) : 3}%`
}

async function loadPointsRanking(keyword = '') {
  if (!userStore.userId) return
  rankingLoading.value = true
  try {
    const result = await getPointsRanking(userStore.userId, keyword)
    currentRanking.value = result?.currentUser || null
    allRanking.value = Array.isArray(result?.ranking) ? result.ranking : []
    searchResults.value = Array.isArray(result?.searchResults)
      ? result.searchResults.filter(row => !sameUser(row.userId, userStore.userId))
      : []
  } catch (error) {
    if (rankingVisible.value) ElMessage.error('积分排名暂时加载失败，请稍后重试')
  } finally {
    rankingLoading.value = false
  }
}

function openPointsRanking() {
  // 音频必须直接由点击手势触发，否则部分浏览器会拦截播放。
  playRankingSound()
  rankingVisible.value = true
  searchKeyword.value = ''
  searchResults.value = []
  loadPointsRanking()
}

function searchPointsUsers() {
  const keyword = searchKeyword.value.trim()
  if (keyword) loadPointsRanking(keyword)
}

function addRankingUser(row) {
  if (!row || sameUser(row.userId, userStore.userId)) return
  if (addedUsers.value.some(item => sameUser(item.userId, row.userId))) return
  if (addedUsers.value.length >= 20) {
    ElMessage.warning('最多添加20位同学')
    return
  }
  const fullRow = allRanking.value.find(item => sameUser(item.userId, row.userId)) || row
  addedUsers.value.push(fullRow)
  searchResults.value = []
  searchKeyword.value = ''
}

function removeRankingUser(userId) {
  addedUsers.value = addedUsers.value.filter(row => !sameUser(row.userId, userId))
}

function onRankingOpened() {
  rankingCelebrationKey.value += 1
  rankingCelebrating.value = true
  window.clearTimeout(rankingCelebrationTimer)
  rankingCelebrationTimer = window.setTimeout(() => { rankingCelebrating.value = false }, 1500)
}

function playRankingSound() {
  try {
    const AudioContext = window.AudioContext || window.webkitAudioContext
    if (!AudioContext) return
    const context = new AudioContext()
    const now = context.currentTime
    ;[659.25, 783.99, 987.77].forEach((frequency, index) => {
      const oscillator = context.createOscillator()
      const gain = context.createGain()
      oscillator.type = 'sine'
      oscillator.frequency.value = frequency
      gain.gain.setValueAtTime(0.0001, now + index * 0.08)
      gain.gain.exponentialRampToValueAtTime(0.075, now + index * 0.08 + 0.025)
      gain.gain.exponentialRampToValueAtTime(0.0001, now + index * 0.08 + 0.22)
      oscillator.connect(gain).connect(context.destination)
      oscillator.start(now + index * 0.08)
      oscillator.stop(now + index * 0.08 + 0.24)
    })
    window.setTimeout(() => context.close?.(), 700)
  } catch (error) { /* 庆祝音效不可用时不影响积分弹框 */ }
}

function syncFloatingSubjectPosition() {
  const rect = subjectWheelAnchor.value?.getBoundingClientRect()
  if (!rect) return
  floatingSubjectStyle.value = {
    top: `${rect.top}px`, left: `${rect.left}px`, width: `${rect.width}px`, height: `${rect.height}px`
  }
}

function onGuideVisibility(event) {
  guideVisible.value = Boolean(event.detail?.visible)
  if (guideVisible.value) nextTick(syncFloatingSubjectPosition)
}

async function onCommand(cmd) {
  if (cmd === 'personal') {
    router.push('/personal-info')
    return
  }
  if (cmd === 'logout') {
    userStore.logout()
    await router.replace('/login')
    return
  }
}

onMounted(() => {
  guideVisible.value = document.body.classList.contains('senior-guide-open')
  syncFloatingSubjectPosition()
  window.addEventListener('senior-guide-visibility', onGuideVisibility)
  window.addEventListener('resize', syncFloatingSubjectPosition)
  window.addEventListener('scroll', syncFloatingSubjectPosition, { passive: true })
  if (typeof ResizeObserver !== 'undefined' && subjectWheelAnchor.value) {
    subjectWheelObserver = new ResizeObserver(syncFloatingSubjectPosition)
    subjectWheelObserver.observe(subjectWheelAnchor.value)
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('senior-guide-visibility', onGuideVisibility)
  window.removeEventListener('resize', syncFloatingSubjectPosition)
  window.removeEventListener('scroll', syncFloatingSubjectPosition)
  subjectWheelObserver?.disconnect()
  window.clearTimeout(rankingCelebrationTimer)
})
</script>

<style scoped lang="scss">
.junior-header {
  position: relative;
  box-sizing: border-box;
  flex: 0 0 auto;
  width: 100%;
  min-height: 68px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  margin: 0;
  padding: 10px 24px;
  border: 0;
  border-radius: 0;
  background: transparent;
  box-shadow: none;
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.brand-logo {
  width: 150px;
  height: auto;
  display: block;
  flex: 0 0 auto;
  filter: hue-rotate(-100deg) saturate(1.36) brightness(.98);
}
.brand-logo-shell {
  position: relative;
  overflow: hidden;
  filter: drop-shadow(0 4px 8px rgba(21, 126, 92, .18));
}
.brand-logo-shell::after {
  content: '';
  position: absolute;
  top: -38%; bottom: -38%; left: -32%; width: 18%;
  transform: skewX(-23deg) translateX(-340%);
  background: linear-gradient(90deg, transparent, rgba(255, 255, 255, .84), transparent);
  animation: logo-light-sweep 5s ease-in-out infinite;
}

.header-tools {
  --header-tool-gap: 12px;
  display: flex;
  align-items: center;
  gap: var(--header-tool-gap);
}

.sketch-dropdown {
  margin-left: 12px;
}

.sketch-chip {
  position:relative;
  display:inline-flex;
  align-items:center;
  justify-content:center;
  gap:8px;
  min-height:38px;
  padding:7px 12px;
  border:0;
  border-radius:0;
  background:rgba(250,255,249,.36);
  color: var(--primary);
  font-weight: 800;
  font-size:12px;
  white-space: nowrap;
}
.sketch-chip::before,.sketch-chip::after { content:''; position:absolute; inset:0; pointer-events:none; }
.sketch-chip::before { border:2px solid rgba(73,151,81,.72); border-radius:7px 10px 8px 11px / 10px 8px 11px 9px; transform:rotate(.25deg); }
.sketch-chip::after { inset:2px -1px -2px 1px; border:1px solid rgba(120,190,104,.58); border-radius:10px 7px 11px 8px / 8px 11px 7px 10px; transform:rotate(-.35deg); }
.sketch-chip>span { position:relative; z-index:1; font-size:16px; line-height:1; }.user-chip { cursor:pointer; font:inherit; }
.sketch-menu { min-width:126px; padding:7px!important; border:0!important; border-radius:0!important; background:rgba(246,255,245,.95)!important; box-shadow:0 12px 26px rgba(45,111,61,.16)!important; overflow:hidden; }
.sketch-menu::before,.sketch-menu::after { content:''; position:absolute; z-index:1; inset:0; pointer-events:none; }.sketch-menu::before { border:2px solid rgba(73,151,81,.72); border-radius:8px 11px 7px 10px / 10px 7px 11px 8px; transform:rotate(.18deg); }.sketch-menu::after { inset:2px; border:1px solid rgba(120,190,104,.54); border-radius:11px 8px 10px 7px / 7px 10px 8px 11px; transform:rotate(-.25deg); }
.sketch-menu :deep(.el-dropdown-menu__item) { position:relative; z-index:2; min-height:36px; margin:1px 0; padding:7px 10px; border-radius:6px 9px 7px 8px; color:var(--text-main); font-size:12px; }.sketch-menu :deep(.el-dropdown-menu__item:hover),.sketch-menu :deep(.el-dropdown-menu__item.current) { color:var(--primary); background:rgba(157,222,138,.24); font-weight:800; }
.sketch-menu :deep(.el-dropdown-menu__item--divided) { border-top-color:rgba(73,151,81,.24); }
.level-chip {
  margin-left: 4px;
  cursor:pointer;
  font:inherit;
}
.dock-magnify-item {
  scale:1;
  translate:0 0;
  transform-origin:center bottom;
  will-change:scale,translate;
  transition:scale .32s cubic-bezier(.22,1.35,.36,1),translate .32s cubic-bezier(.22,1.35,.36,1);
}
.dock-magnify-item:hover,
.dock-magnify-item:focus-visible {
  scale:1.14;
  translate:0 -4px;
}

:global(.junior-points-dialog) {
  position: relative;
  overflow: hidden;
  border: 0 !important;
  border-radius: 12px 16px 13px 15px / 15px 13px 16px 12px !important;
  background: rgba(246, 255, 247, .94) !important;
  box-shadow: 0 22px 55px rgba(31, 105, 57, .22) !important;
  backdrop-filter: blur(16px);
  -webkit-backdrop-filter: blur(16px);
}
:global(.junior-points-dialog)::before,
:global(.junior-points-dialog)::after {
  position: absolute;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  content: '';
}
:global(.junior-points-dialog)::before {
  border: 2px solid rgba(73, 151, 81, .76);
  border-radius: 12px 16px 13px 15px / 15px 13px 16px 12px;
  transform: rotate(.16deg);
}
:global(.junior-points-dialog)::after {
  inset: 3px 2px 2px 3px;
  border: 1px dashed rgba(120, 190, 104, .72);
  border-radius: 10px 14px 12px 13px / 13px 12px 14px 10px;
  transform: rotate(-.12deg);
}
:global(.junior-points-dialog .el-dialog__header),
:global(.junior-points-dialog .el-dialog__body) {
  position: relative;
  z-index: 1;
}
:global(.junior-points-dialog .el-dialog__header) { margin: 0; padding: 22px 28px 8px; }
:global(.junior-points-dialog .el-dialog__body) { padding: 6px 28px 26px; }
.points-dialog-header { display:flex; align-items:flex-start; justify-content:space-between; gap:16px; }
.points-dialog-kicker { color:#5d9a64; font-size:12px; font-weight:800; letter-spacing:1px; }
.points-dialog-header h2 { margin:5px 0 0; color:#245c37; font-size:23px; line-height:1.25; }
.points-dialog-close { display:grid; place-items:center; width:32px; height:32px; padding:0; border:0; border-radius:50%; color:#39814a; background:rgba(157,222,138,.18); cursor:pointer; }
.points-dialog-close:hover { color:#1c6535; background:rgba(157,222,138,.36); }
.points-dialog-close :deep(svg) { width:16px; height:16px; }
.points-dialog-summary { margin:0 0 14px; padding:10px 14px; border-left:3px solid #64ad6d; color:#356d43; background:rgba(220,246,219,.42); font-size:13px; font-weight:700; line-height:1.6; }
.points-ranking-list { display:flex; flex-direction:column; gap:7px; max-height:390px; overflow:auto; padding:3px 3px 8px 0; }
.points-ranking-row { display:grid; grid-template-columns:92px minmax(100px,1fr) 58px; align-items:center; gap:11px; min-height:34px; }
.points-ranking-row.is-current { padding:5px 8px; border-radius:8px 11px 9px 10px; background:rgba(157,222,138,.28); }
.points-ranking-user { display:flex; align-items:center; min-width:0; gap:8px; }
.points-ranking-rank { flex:0 0 20px; color:#5c9365; font-size:12px; text-align:center; }
.points-ranking-row:nth-child(1) .points-ranking-rank { color:#d48a25; }
.points-ranking-name { overflow:hidden; color:#315b3b; font-size:13px; font-weight:700; text-overflow:ellipsis; white-space:nowrap; }
.points-ranking-bar-wrap { height:14px; overflow:hidden; border-radius:0 7px 7px 0; background:rgba(189, 224, 190, .38); }
.points-ranking-bar { height:100%; min-width:3px; border-radius:0 7px 7px 0; background:linear-gradient(90deg,#5baa66,#8bcf87); transition:width .35s ease; }
.points-ranking-score { color:#2e7540; font-size:13px; text-align:right; white-space:nowrap; }
.points-ranking-empty { padding:28px 0; color:#70907a; font-size:13px; text-align:center; }
.points-search-area { margin-top:12px; padding-top:14px; border-top:1px dashed rgba(73,151,81,.3); }
.points-search-area > label { display:block; margin-bottom:7px; color:#356d43; font-size:12px; font-weight:800; }
.points-search-line { display:flex; gap:8px; }
.points-search-line :deep(.el-input__wrapper) { box-shadow:0 0 0 1px rgba(73,151,81,.3) inset !important; background:rgba(255,255,255,.64); }
.points-search-button { flex:0 0 auto; min-width:58px; padding:0 12px; border:1px solid #64ad6d; border-radius:7px 9px 8px 10px; color:#fff; background:#4f9b5b; cursor:pointer; font-size:12px; font-weight:800; }
.points-search-button:disabled { opacity:.45; cursor:not-allowed; }
.points-search-results { display:flex; flex-direction:column; gap:4px; margin-top:7px; max-height:112px; overflow:auto; }
.points-search-result { display:flex; align-items:center; justify-content:space-between; gap:8px; padding:7px 9px; border:0; border-radius:6px 8px 7px 8px; color:#356d43; background:rgba(220,246,219,.42); cursor:pointer; font-size:12px; text-align:left; }
.points-search-result:hover { background:rgba(157,222,138,.42); }
.points-search-result :deep(svg) { width:15px; height:15px; color:#39814a; }
.points-added-tags { display:flex; flex-wrap:wrap; gap:6px; margin-top:9px; }
.points-added-tag { display:inline-flex; align-items:center; gap:4px; padding:5px 7px 5px 9px; border:1px solid rgba(73,151,81,.42); border-radius:999px; color:#356d43; background:rgba(220,246,219,.58); font-size:12px; font-weight:700; }
.points-added-tag button { display:grid; place-items:center; width:16px; height:16px; padding:0; border:0; border-radius:50%; color:#4d8958; background:transparent; cursor:pointer; }
.points-added-tag button:hover { color:#a94343; background:rgba(255,220,220,.75); }
.points-added-tag :deep(svg) { width:12px; height:12px; }
.points-search-hint { margin:7px 0 0; color:#829a86; font-size:11px; }
.ranking-celebration { position:absolute; inset:0; z-index:3; pointer-events:none; }
.ranking-celebration-piece { position:absolute; top:45%; left:50%; width:6px; height:12px; border-radius:2px; opacity:0; animation:junior-ranking-burst 1.35s ease-out both; }
.ranking-celebration-piece:nth-child(3n+1) { background:#62b36e; }
.ranking-celebration-piece:nth-child(3n+2) { background:#f1bd55; }
.ranking-celebration-piece:nth-child(3n) { background:#70b7d4; }
.piece-1 { --x:-210px; --y:-115px; animation-delay:.02s; }.piece-2 { --x:-120px; --y:-150px; animation-delay:.06s; }.piece-3 { --x:-25px; --y:-170px; animation-delay:.1s; }.piece-4 { --x:90px; --y:-145px; animation-delay:.14s; }.piece-5 { --x:200px; --y:-105px; animation-delay:.18s; }.piece-6 { --x:-235px; --y:-20px; animation-delay:.22s; }.piece-7 { --x:235px; --y:-18px; animation-delay:.26s; }.piece-8 { --x:-190px; --y:95px; animation-delay:.3s; }.piece-9 { --x:-90px; --y:125px; animation-delay:.34s; }.piece-10 { --x:20px; --y:135px; animation-delay:.38s; }.piece-11 { --x:120px; --y:115px; animation-delay:.42s; }.piece-12 { --x:205px; --y:78px; animation-delay:.46s; }.piece-13 { --x:-150px; --y:-80px; animation-delay:.5s; }.piece-14 { --x:150px; --y:-75px; animation-delay:.54s; }
@keyframes junior-ranking-burst { 0% { opacity:0; transform:translate(-50%,-50%) scale(.35) rotate(0); } 18% { opacity:1; } 78% { opacity:1; transform:translate(calc(-50% + var(--x)),calc(-50% + var(--y))) rotate(220deg); } 100% { opacity:0; transform:translate(calc(-50% + var(--x)),calc(-50% + var(--y) + 16px)) rotate(300deg); } }

@media (max-width: 600px) {
  :global(.junior-points-dialog .el-dialog__header) { padding:18px 18px 6px; }
  :global(.junior-points-dialog .el-dialog__body) { padding:6px 18px 20px; }
  .points-dialog-header h2 { font-size:19px; }
  .points-ranking-row { grid-template-columns:82px minmax(70px,1fr) 50px; gap:7px; }
}

.subject-wheel-anchor { position:absolute; z-index:20; top:50%; left:50%; width:480px; height:58px; transform:translate(-50%,-50%); }
.subject-wheel-menu { position:relative; z-index:20; display:block; width:100%; height:100%; }
.subject-wheel-menu--floating { position:fixed; z-index:5201; }
.current-subject-scramble { position:absolute; z-index:2; top:50%; left:50%; transform:translate(-50%,-50%); color:#245c37; font:800 2rem/1.25 "Microsoft YaHei",sans-serif; white-space:nowrap; pointer-events:none; text-shadow:0 0 8px rgba(92,170,108,.28); }
:deep(.option-wheel) { position:relative; z-index:1; }
:deep(.option-wheel__item.is-active) { color:transparent!important; text-shadow:none; }

@media (max-width: 860px) {
  .junior-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 10px;
    padding: 10px 14px;
  }

  .header-tools {
    width: 100%;
    overflow-x: auto;
  }

  .sketch-dropdown {
    margin-left: 12px;
  }

  .level-chip {
    margin-left: 0;
  }
}
@keyframes logo-light-sweep {
  0%, 28% { transform: skewX(-23deg) translateX(-340%); opacity: 0; }
  34% { opacity: 1; }
  58%, 100% { transform: skewX(-23deg) translateX(880%); opacity: 0; }
}
</style>
