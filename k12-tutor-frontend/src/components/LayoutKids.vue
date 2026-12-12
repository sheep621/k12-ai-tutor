<!--
  低学段布局 (stage1/2)
  - 无顶部菜单, 全屏内容(首页=闯关地图)
   - 低年级右上角积分与用户菜单，高年级保留设置按钮
  - 左下角角色助手(大 emoji + 欢迎气泡)
  - 首页以外页面提供"回家"悬浮按钮
-->
<template>
  <div class="layout-kids" :class="'layout-stage' + userStore.stage">
    <div class="kids-brand" aria-label="智伴方舟">
      <div class="kids-brand-logo-shell">
        <img src="@/assets/images/zhiban-ark-logo.png" alt="智伴方舟" />
      </div>
    </div>
    <!-- 右上角用户区：低年级拆分积分与用户名，高年级保留原设置入口。 -->
    <div class="kids-topbar">
      <span v-if="userStore.stage === 1" class="kids-points dock-magnify-item" aria-label="当前积分" @mouseenter="celebratePointsOnHover">
        <span class="points-label">积分</span>
        <strong>{{ userStore.points }} 分</strong>
        <span :key="pointsCelebrationKey" class="points-celebration" aria-hidden="true">
          <i v-for="piece in 10" :key="piece" :class="`celebration-piece piece-${piece}`"></i>
        </span>
      </span>
      <span v-else class="kids-points kids-stage2-points dock-magnify-item" aria-label="当前积分" @mouseenter="celebratePointsOnHover">
        <strong>{{ userStore.points }} 分</strong>
        <span :key="pointsCelebrationKey" class="points-celebration stage2-points-celebration" aria-hidden="true">
          <i v-for="piece in 10" :key="piece" :class="`celebration-piece piece-${piece}`"></i>
        </span>
      </span>
      <el-dropdown trigger="click" @command="onCommand">
        <button class="kids-user kids-user-menu dock-magnify-item" title="打开用户菜单">
          {{ displayName }}<span class="kids-user-caret">⌄</span>
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="personal">个人信息</el-dropdown-item>
            <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>

    <!-- 小学学段统一使用当前学科居中、两侧相邻科目的轻量展示。 -->
    <div class="kids-subject-bar" :class="`kids-subject-bar--stage${userStore.stage}`" aria-label="课程选择">
      <button
        v-for="item in kidsSubjectItems"
        :key="item.subject.name"
        class="subject-btn"
        :class="{
          active: item.isCurrent,
          'subject-btn--left': item.position === 'left',
          'subject-btn--right': item.position === 'right'
        }"
        :style="item.isCurrent ? undefined : { background: item.subject.color, boxShadow: `0 2px 8px ${item.subject.color}66` }"
        :aria-current="item.isCurrent ? 'true' : undefined"
        @click="pickSubject(item.subject)"
      >
        <template v-if="item.isCurrent">
          <KidsSplitTitle
            :key="item.subject.name"
            :text="item.subject.name"
            :interval="10000"
            :delay="100"
            :duration="0.6"
            :show-pinyin="userStore.stage === 1"
            :color="userStore.stage === 2 ? '#168f92' : '#8e3e5b'"
          />
        </template>
        <template v-else>
          <span class="subject-emoji">{{ item.subject.emoji }}</span>
          <span class="subject-name" :class="{ 'subject-name--multiline': item.titleLines.length > 1 }">
            <span v-for="(line, lineIndex) in item.titleLines" :key="lineIndex" class="subject-name__line">{{ line }}</span>
          </span>
        </template>
      </button>
    </div>

    <!-- 页面内容 -->
    <div class="kids-content">
      <slot />
    </div>

    <!-- 非首页显示回家按钮 -->
    <button v-if="route.name !== 'Home'" class="kids-home-btn k-bounce" @click="router.push('/')" title="回到地图">🏠</button>

    <!-- 角色助手: 大 emoji + 气泡(仅首页显示, 避免遮挡) -->
    <div v-if="route.name === 'Home' && userStore.stage > 2" class="kids-mascot">
      <div class="mascot-bubble">{{ welcomeText }}</div>
      <div class="mascot-emoji k-bounce">🤖</div>
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { getSubjects } from '@/config/subjects'
import KidsSplitTitle from '@/components/KidsSplitTitle.vue'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const pointsCelebrationKey = ref(0)

const displayName = computed(() => String(userStore.nickname || userStore.username || '小朋友')
  .replace(/（.*?）|\(.*?\)/g, '')
  .replace(/小学?(?:低|高)年级/g, '')
  .trim() || '小朋友')

// 页面进入或路由切换时重建礼花层，确保积分提示完整播放三次抖动。
watch(() => route.fullPath, () => {
  pointsCelebrationKey.value += 1
}, { immediate: true })

function celebratePointsOnHover() {
  pointsCelebrationKey.value += 1
}

// 当前学段可选学科列表(切学段自动刷新)
const subjects = computed(() => getSubjects(userStore.stage))
function splitSubjectTitle(name) {
  const characters = Array.from(String(name || ''))
  if (characters.join('') === '人工智能通识') return ['人工智能', '通识']
  if (characters.length <= 3) return [characters.join('')]
  const splitIndex = Math.ceil(characters.length / 2)
  return [characters.slice(0, splitIndex).join(''), characters.slice(splitIndex).join('')]
}

const kidsSubjectItems = computed(() => {
  const list = subjects.value
  if (!list.length) return []
  const currentIndex = Math.max(list.findIndex(subject => subject.name === userStore.currentSubject), 0)
  const previous = list[(currentIndex - 1 + list.length) % list.length]
  const current = list[currentIndex]
  const next = list[(currentIndex + 1) % list.length]
  return [previous, current, next].map((subject, index) => ({
    subject,
    isCurrent: subject.name === current.name,
    position: index === 0 ? 'left' : index === 2 ? 'right' : 'center',
    titleLines: splitSubjectTitle(subject.name)
  }))
})

// 欢迎气泡文案带当前学科, 切换学科即时更新
const welcomeText = computed(() =>
  userStore.stage === 1
    ? `嗨, ${userStore.nickname || '小朋友'}! 今天一起玩着学${userStore.currentSubject}吧! 🎈`
    : `你好, ${userStore.nickname || '同学'}! 继续${userStore.currentSubject}闯关吧! 🚀`)

/** 点击学科大按钮: 切换全局当前学科(store 持久化, 各页面联动) */
function pickSubject(s) {
  if (s.name === userStore.currentSubject) return
  userStore.setSubject(s.name)
  ElMessage.success(`${s.emoji} 已切换到${s.name}`)
}

/** 下拉菜单命令: 个人信息 / 退出 */
async function onCommand(cmd) {
  if (cmd === 'personal') {
    router.push('/personal-info')
    return
  }
  if (cmd === 'logout') {
    userStore.logout()
    await router.replace('/login')
  }
}
</script>

<style scoped lang="scss">
.layout-kids { min-height: 100vh; position: relative; }
.layout-kids.layout-stage1 {
  height: 100vh;
  overflow: hidden;
}
.layout-kids.layout-stage2 {
  height: 100vh;
  overflow: hidden;
}
.kids-brand {
  position: fixed;
  top: 12px;
  left: 16px;
  z-index: 100;
  pointer-events: none;
}
.kids-brand-logo-shell {
  position: relative;
  width: 142px;
  overflow: hidden;
  filter: drop-shadow(0 3px 7px rgba(90, 47, 69, .18));
}
.kids-brand img {
  display: block;
  width: 100%;
  height: auto;
}
.layout-stage1 .kids-brand img {
  filter: hue-rotate(132deg) saturate(1.5) brightness(1.08);
}
.layout-stage2 .kids-brand img {
  filter: hue-rotate(-22deg) saturate(1.28) brightness(1.06);
}
.kids-brand-logo-shell::after {
  content: '';
  position: absolute;
  top: -38%;
  bottom: -38%;
  left: -32%;
  width: 18%;
  transform: skewX(-23deg) translateX(-340%);
  background: linear-gradient(90deg, transparent, rgba(255, 255, 255, .88), transparent);
  animation: kids-logo-light-sweep 5.2s ease-in-out infinite;
}
.kids-topbar {
  position: fixed; top: 12px; right: 16px; z-index: 100;
  display: flex; align-items: center; gap: 10px;
}
.dock-magnify-item {
  scale: 1;
  translate: 0 0;
  transform-origin: center bottom;
  will-change: scale, translate;
  transition: scale .32s cubic-bezier(.22, 1.35, .36, 1), translate .32s cubic-bezier(.22, 1.35, .36, 1);
}
.dock-magnify-item:hover,
.dock-magnify-item:focus-visible {
  scale: 1.14;
  translate: 0 -4px;
}
.kids-user {
  background: var(--bg-card); border-radius: 999px; padding: 8px 16px;
  font-weight: 700; box-shadow: var(--shadow); font-size: var(--font-base);
}
.kids-gear {
  width: 46px; height: 46px; border-radius: 50%; border: none; cursor: pointer;
  background: var(--bg-card); font-size: 22px; box-shadow: var(--shadow);
}
.layout-stage1 .kids-topbar { gap: 12px; }
.layout-stage1 .kids-user,
.layout-stage1 .kids-points {
  position: relative;
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 8px 14px;
  border: 2px solid #ed8eae;
  border-radius: 14px 17px 12px 16px / 16px 12px 17px 14px;
  color: #a94c71;
  background: rgba(255, 250, 253, .9);
  box-shadow: 2px 2px 0 rgba(218, 103, 145, .28);
  font-size: 15px;
  font-weight: 800;
  line-height: 1;
}
.layout-stage1 .kids-user::before,
.layout-stage1 .kids-points::before {
  position: absolute;
  inset: 3px;
  border: 1px dashed rgba(238, 129, 168, .58);
  border-radius: 12px 15px 10px 14px / 14px 10px 15px 12px;
  content: '';
  pointer-events: none;
  transform: rotate(-.35deg);
}
.layout-stage1 .kids-user-menu {
  gap: 7px;
  cursor: pointer;
  font-family: inherit;
}
.kids-user-caret { position: relative; z-index: 1; font-size: 13px; }
.kids-points { gap: 6px; }
.points-label,
.kids-points strong { position: relative; z-index: 1; }
.points-label { color: #cf668d; font-size: 12px; }
.points-celebration { position: absolute; inset: -18px -20px; z-index: 2; pointer-events: none; }
.celebration-piece {
  position: absolute;
  top: 50%; left: 50%;
  width: 6px; height: 11px;
  border-radius: 2px 4px 2px 4px;
  opacity: 0;
  background: #ff6f9b;
  animation: stage1-points-confetti 1.6s ease-out both;
}
.piece-1 { --burst-x: -31px; --burst-y: -30px; background: #ff83ab; animation-delay: .04s; }
.piece-2 { --burst-x: -5px; --burst-y: -38px; background: #ffd166; animation-delay: .09s; }
.piece-3 { --burst-x: 28px; --burst-y: -27px; background: #8fd7ff; animation-delay: .14s; }
.piece-4 { --burst-x: 39px; --burst-y: -2px; background: #caa2ff; animation-delay: .19s; }
.piece-5 { --burst-x: 27px; --burst-y: 24px; background: #ff8b73; animation-delay: .24s; }
.piece-6 { --burst-x: 2px; --burst-y: 31px; background: #ffd166; animation-delay: .29s; }
.piece-7 { --burst-x: -28px; --burst-y: 23px; background: #8fd7ff; animation-delay: .34s; }
.piece-8 { --burst-x: -39px; --burst-y: 0; background: #ff83ab; animation-delay: .39s; }
.piece-9 { --burst-x: -20px; --burst-y: -17px; background: #caa2ff; animation-delay: .44s; }
.piece-10 { --burst-x: 19px; --burst-y: -15px; background: #ff8b73; animation-delay: .49s; }
@keyframes stage1-points-celebrate {
  0%, 18%, 36%, 54%, 100% { transform: translateX(0) rotate(0); }
  9%, 45% { transform: translateX(-3px) rotate(-1deg); }
  27% { transform: translateX(3px) rotate(1deg); }
}
@keyframes stage1-points-confetti {
  0% { opacity: 0; transform: translate(-50%, -50%) scale(.4) rotate(0deg); }
  14% { opacity: 1; }
  78% { opacity: 1; transform: translate(calc(-50% + var(--burst-x)), calc(-50% + var(--burst-y))) scale(1) rotate(240deg); }
  100% { opacity: 0; transform: translate(calc(-50% + var(--burst-x)), calc(-50% + var(--burst-y))) scale(.8) rotate(300deg); }
}
.layout-stage1 .kids-points { animation: stage1-points-celebrate .82s ease-in-out both; }
.layout-stage2 .kids-stage2-points { animation: stage2-points-celebrate .62s ease-in-out both; }
.layout-stage2 .stage2-points-celebration .celebration-piece { animation-name: stage2-points-confetti; }
.layout-stage2 .stage2-points-celebration .piece-1 { background: #22b8cf; }
.layout-stage2 .stage2-points-celebration .piece-2 { background: #ffd166; }
.layout-stage2 .stage2-points-celebration .piece-3 { background: #4dabf7; }
.layout-stage2 .stage2-points-celebration .piece-4 { background: #63e6be; }
.layout-stage2 .stage2-points-celebration .piece-5 { background: #ff922b; }
.layout-stage2 .stage2-points-celebration .piece-6 { background: #74c0fc; }
.layout-stage2 .stage2-points-celebration .piece-7 { background: #ffe066; }
.layout-stage2 .stage2-points-celebration .piece-8 { background: #38d9a9; }
.layout-stage2 .stage2-points-celebration .piece-9 { background: #4dabf7; }
.layout-stage2 .stage2-points-celebration .piece-10 { background: #ffd43b; }
@keyframes stage2-points-celebrate {
  0%, 100% { transform: translateX(0) rotate(0); }
  25% { transform: translateX(-3px) rotate(-1.5deg); }
  50% { transform: translateX(3px) rotate(1.5deg); }
  75% { transform: translateX(-2px) rotate(-1deg); }
}
@keyframes stage2-points-confetti {
  0% { opacity: 0; transform: translate(-50%, -50%) scale(.35) rotate(0deg); }
  16% { opacity: 1; }
  76% { opacity: 1; transform: translate(calc(-50% + var(--burst-x)), calc(-50% + var(--burst-y))) scale(.95) rotate(210deg); }
  100% { opacity: 0; transform: translate(calc(-50% + var(--burst-x)), calc(-50% + var(--burst-y))) scale(.72) rotate(290deg); }
}
.layout-stage2 .kids-topbar { gap: 12px; }
.layout-stage2 .kids-user-menu,
.layout-stage2 .kids-stage2-points {
  position: relative;
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 8px 14px;
  border: 2px solid rgba(47, 158, 143, .56);
  border-radius: 15px 12px 16px 13px / 13px 16px 12px 15px;
  color: #267b70;
  background: rgba(255, 255, 255, .88);
  box-shadow: 2px 2px 0 rgba(47, 158, 143, .16);
  font-size: 15px;
  font-weight: 800;
  line-height: 1;
}
.layout-stage2 .kids-user-menu { gap: 7px; cursor: pointer; font-family: inherit; }
.layout-stage2 .kids-stage2-points { white-space: nowrap; }
.layout-stage2 .kids-user-menu::before,
.layout-stage2 .kids-stage2-points::before {
  position: absolute;
  inset: 3px;
  border: 1px dashed rgba(47, 158, 143, .38);
  border-radius: 12px 10px 14px 11px / 11px 14px 10px 12px;
  content: '';
  pointer-events: none;
}
.kids-content { min-height: 100vh; }
.layout-stage1 .kids-content {
  min-height: calc(100vh - 70px);
  box-sizing: border-box;
  padding-top: 66px;
}
.layout-stage2 .kids-content {
  height: calc(100vh - 74px);
  min-height: 0;
  overflow: hidden;
}

/* 学科大按钮条: 横向滚动, 避开左上回家/右上设置按钮 */
.kids-subject-bar {
  position: relative; z-index: 95;
  display: flex; gap: 14px; overflow-x: auto;
  padding: 14px 90px 6px 90px;
  -webkit-overflow-scrolling: touch;
  &::-webkit-scrollbar { height: 6px; }
  &::-webkit-scrollbar-thumb { background: var(--border-color); border-radius: 3px; }
}
.layout-stage1 .kids-subject-bar {
  position: fixed;
  top: 7px;
  left: 50%;
  width: min(420px, calc(100vw - 330px));
  min-width: 250px;
  height: 60px;
  transform: translateX(-50%);
  display: grid;
  grid-template-columns: 66px minmax(122px, auto) 66px;
  align-items: center;
  justify-content: center;
  gap: 14px;
  padding: 0;
  overflow: visible;
}
:global(body.junior-guide-open .layout-stage1 .kids-subject-bar),
:global(body.junior-guide-open .layout-stage2 .kids-subject-bar) {
  z-index: 10001;
}
.layout-stage2 .kids-subject-bar {
  position: relative;
  width: min(420px, calc(100vw - 330px));
  min-width: 250px;
  height: 72px;
  margin: 0 auto;
  transform: none;
  display: grid;
  grid-template-columns: 66px minmax(122px, auto) 66px;
  align-items: center;
  justify-content: center;
  gap: 14px;
  padding: 0;
  overflow: visible;
}
/* 学科圆形大按钮: emoji + 学科名, 选中态放大发光并以学科色做底 */
.subject-btn {
  flex-shrink: 0; display: flex; flex-direction: column; align-items: center; gap: 2px;
  width: 72px; height: 72px; border-radius: 50%; border: 3px solid #fff;
  background: var(--bg-card); cursor: pointer; box-shadow: var(--shadow);
  scale: 1;
  translate: 0 0;
  transform-origin: center bottom;
  will-change: transform, scale, translate;
  transition: transform 0.2s, scale .32s cubic-bezier(.22, 1.35, .36, 1), translate .32s cubic-bezier(.22, 1.35, .36, 1), box-shadow 0.2s, background 0.2s;
  justify-content: center;
  &:not(.active):hover, &:not(.active):focus-visible { scale: 1.12; translate: 0 -5px; }
  &.active:hover, &.active:focus-visible { scale: 1.04; translate: 0 -5px; }
  &.active { transform: scale(1.18); color: #fff; font-weight: 800; }
}
.subject-emoji { font-size: 26px; line-height: 1; }
.subject-name { font-size: 11px; font-weight: 700; white-space: nowrap; }
.subject-name--multiline { display:flex; flex-direction:column; align-items:center; justify-content:center; line-height:10px; white-space:normal; }
.subject-name__line { display:block; white-space:nowrap; }
.layout-stage1,
.layout-stage2 {
  .subject-btn {
    justify-self: center;
    width: 44px;
    height: 44px;
    border-width: 2px;
    border-color: rgba(255, 255, 255, .84);
    color: #fff;
    filter: none;
    opacity: 1;
    &.active {
      width: auto;
      min-width: 122px;
      height: 48px;
      padding: 0;
      border: 0;
      border-radius: 0;
      background: transparent;
      box-shadow: none;
      color: #8e3e5b;
      filter: none;
      opacity: 1;
      transform: none;
      cursor: default;
    }
    &:not(.active) {
      align-self: end;
    }
  }
  .subject-emoji { font-size: 17px; }
  .subject-name { font-size: 10px; }
  .subject-btn.active .subject-name { font-size: 48px; font-weight: 800; }
}
.layout-stage1 .subject-btn.active {
  height:60px;
}
.layout-stage1 .subject-btn:not(.active),
.layout-stage2 .subject-btn:not(.active) { opacity:.65; }
.layout-stage1 .subject-btn:not(.active).subject-btn--left,
.layout-stage2 .subject-btn:not(.active).subject-btn--left { transform:rotate(-30deg); }
.layout-stage1 .subject-btn:not(.active).subject-btn--right,
.layout-stage2 .subject-btn:not(.active).subject-btn--right { transform:rotate(30deg); }
.layout-stage2 .subject-btn.active { color: #168f92; }
.kids-home-btn {
  position: fixed; left: 172px; top: 14px; z-index: 100;
  width: 56px; height: 56px; border-radius: 50%; border: none; cursor: pointer;
  font-size: 28px; background: var(--bg-card); box-shadow: var(--shadow);
}
@media (max-width: 560px) {
  .kids-brand-logo-shell { width: 118px; }
  .kids-home-btn { left: 142px; width: 48px; height: 48px; font-size: 23px; }
}
@keyframes kids-logo-light-sweep {
  0%, 28% { transform: skewX(-23deg) translateX(-340%); opacity: 0; }
  34% { opacity: 1; }
  58%, 100% { transform: skewX(-23deg) translateX(880%); opacity: 0; }
}
.kids-mascot {
  position: fixed; left: 20px; bottom: 20px; z-index: 90;
  display: flex; flex-direction: column; align-items: flex-start; gap: 6px;
  pointer-events: none;
}
.mascot-emoji { font-size: 64px; }
.mascot-bubble {
  background: var(--bg-card); border-radius: var(--radius-sm);
  padding: 10px 16px; max-width: 240px; box-shadow: var(--shadow);
  font-size: var(--font-base); font-weight: 600;
}
</style>
