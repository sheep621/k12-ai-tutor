<!--
  高中 banner
  - 左侧: 学科选择框, 替代问候语位置
  - 左侧: 智伴方舟系统品牌与学科选择
  - 右侧: 时间、在线状态、积分等级、用户下拉菜单
  - 背景透明/半透明, 不做实体卡片
-->
<template>
  <header class="senior-banner">
    <div class="banner-brand" @click="router.push('/')">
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
            text-color="#66717d"
            active-color="#126fb9"
            inactive-color="#85919c"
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
    <div class="banner-right">
      <div class="text-frame-chip level-chip dock-magnify-item">
        <span class="chip-frame" aria-hidden="true"><i class="subject-edge subject-edge--top">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--right">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--bottom">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--left">{{ subjectBorderLoop }}</i></span>
        <span>Lv.{{ userStore.level }} · {{ userStore.points }} 分</span>
      </div>
      <el-dropdown class="user-dropdown" trigger="click" @command="onCommand">
        <button class="text-frame-chip user-chip dock-magnify-item" type="button">
          <span class="chip-frame" aria-hidden="true"><i class="subject-edge subject-edge--top">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--right">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--bottom">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--left">{{ subjectBorderLoop }}</i></span>
          <span>{{ userDisplayName }}</span>
        </button>
        <template #dropdown>
          <el-dropdown-menu class="user-card-menu">
            <span class="subject-menu-text-frame" aria-hidden="true"><i class="subject-edge subject-edge--top">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--right">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--bottom">{{ subjectBorderLoop }}</i><i class="subject-edge subject-edge--left">{{ subjectBorderLoop }}</i></span>
            <el-dropdown-item command="personal">个人信息</el-dropdown-item>
            <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </header>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { getSubjects, isWorkflowSubjectAvailable } from '@/config/subjects'
import OptionWheel from '@/components/OptionWheel.vue'
import ScrambledText from '@/components/ScrambledText.vue'
import artificialIntelligenceFormulaText from '@/assets/senior-border/artificial-intelligence.txt?raw'

const router = useRouter()
const userStore = useUserStore()
const subjects = computed(() => getSubjects(userStore.stage))
const subjectNames = computed(() => subjects.value.map(subject => subject.name))
const currentSubjectIndex = computed(() => Math.max(subjectNames.value.indexOf(userStore.currentSubject), 0))
const subjectWheelAnchor = ref(null)
const guideVisible = ref(false)
const floatingSubjectStyle = ref({})
let subjectWheelObserver
function borderTextFor(subject) {
  if (subject.includes('人工智能')) return artificialIntelligenceFormulaText.replace(/\s+/g, ' ').trim() + ' · '
  if (subject.includes('数学')) return 'f(x)=ax²+bx+c · sin²θ+cos²θ=1 · lim f(x) · ∫ f(x)dx · '
  if (subject.includes('英语')) return 'Knowledge grows when you ask questions. · Learn a little every day. · '
  if (subject.includes('物理')) return 'F=ma · E=mc² · U=IR · p=mv · W=Fs · '
  if (subject.includes('历史')) return '夏商周 · 秦汉 · 隋唐 · 宋元明清 · 世界文明 · '
  if (subject.includes('语文')) return '大江东去，浪淘尽，千古风流人物。 · 学而不思则罔。 · '
  return 'def learn(topic): return practice(topic) · print("AI learning") · for step in path: grow() · '
}
const subjectBorderText = computed(() => borderTextFor(userStore.currentSubject || ''))
const subjectBorderLoop = computed(() => subjectBorderText.value.repeat(80))
const userDisplayName = computed(() => String(userStore.nickname || userStore.username).replace(/（.*?）|\(.*?\)/g, '').trim())
function onSubjectChange(name, notify = true) {
  if (name === userStore.currentSubject) return
  userStore.setSubject(name)
  if (notify) {
    if (isWorkflowSubjectAvailable(userStore.stage, name)) ElMessage.success(`已切换到${name}`)
    else if (!guideVisible.value) ElMessage.warning({
        message: `${name}暂未开放完整学习流程，请切换其他已开放科目。`,
        customClass: 'senior-unavailable-message',
        duration: 2600,
        showClose: true
      })
  }
}

function onSubjectWheelChange(_, name) {
  onSubjectChange(name, true)
}

function syncFloatingSubjectPosition() {
  const rect = subjectWheelAnchor.value?.getBoundingClientRect()
  if (!rect) return
  floatingSubjectStyle.value = {
    top: `${rect.top}px`,
    left: `${rect.left}px`,
    width: `${rect.width}px`,
    height: `${rect.height}px`
  }
}

function onGuideVisibility(event) {
  guideVisible.value = Boolean(event.detail?.visible)
  if (guideVisible.value) nextTick(syncFloatingSubjectPosition)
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
})

async function onCommand(cmd) {
  if (cmd === 'personal') router.push('/personal-info')
  if (cmd === 'logout') {
    userStore.logout()
    await router.replace('/login')
  }
}

</script>

<style scoped lang="scss">
.senior-banner {
  display: grid;
  grid-template-columns: 205px minmax(0, 1fr);
  height: 68px;
  box-sizing: border-box;
  align-items: center;
  gap: 24px;
  padding: 10px 24px;
  background: transparent;
  position: relative;
}

.senior-banner::after {
  content: '';
  position: absolute;
  left: 24px;
  right: 24px;
  bottom: 0;
  height: 1px;
  background: linear-gradient(90deg, transparent, rgba(22, 137, 255, 0.25), transparent);
}

.banner-brand {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  cursor: pointer;
}

.brand-logo-shell {
  position: relative;
  width: 150px;
  overflow: hidden;
  filter: drop-shadow(0 4px 9px rgba(22, 137, 255, .20));
}
.brand-logo {
  width: 100%;
  height: auto;
  display: block;
  flex: 0 0 auto;
  filter: hue-rotate(8deg) saturate(.96) brightness(1.34) contrast(1.05);
}
.brand-logo-shell::after {
  content: '';
  position: absolute;
  top: -38%; bottom: -38%; left: -32%; width: 18%;
  transform: skewX(-23deg) translateX(-340%);
  background: linear-gradient(90deg, transparent, rgba(255, 255, 255, .84), transparent);
  animation: logo-light-sweep 5s ease-in-out infinite;
}

.banner-right {
  --header-tool-gap: 10px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: var(--header-tool-gap);
}

.user-dropdown {
  margin-left: 12px;
}

.subject-wheel-anchor { position:absolute; z-index:20; top:50%; left:50%; width:480px; height:58px; transform:translate(-50%,-50%); }
.subject-wheel-menu { position:relative; z-index:20; display:block; width:100%; height:100%; }
.subject-wheel-menu--floating { position:fixed; z-index:5201; }
.current-subject-scramble { position:absolute; z-index:2; top:50%; left:50%; transform:translate(-50%,-50%); color:#126fb9; font:800 2rem/1.25 "Microsoft YaHei",sans-serif; white-space:nowrap; pointer-events:none; text-shadow:0 0 8px rgba(91,190,255,.28); }
:deep(.option-wheel) { position:relative; z-index:1; }
:deep(.option-wheel__item.is-active) { color:transparent!important; text-shadow:none; }
.subject-menu-text-frame { position:absolute; z-index:1; inset:0; overflow:hidden; color:#318bd3; opacity:.68; font-size:7px; font-weight:700; line-height:1; pointer-events:none; }
.subject-edge { position:absolute; display:block; overflow:hidden; white-space:nowrap; max-width:calc(100% - 12px); font-style:normal; }
.subject-edge--top,.subject-edge--bottom { right:6px; left:6px; }
.subject-edge--top { top:0; }.subject-edge--bottom { bottom:0; transform:rotate(180deg); }
.subject-edge--right,.subject-edge--left { top:7px; bottom:7px; writing-mode:vertical-rl; text-orientation:mixed; }
.subject-edge--right { right:0; }.subject-edge--left { left:0; transform:rotate(180deg); }

.text-frame-chip { position:relative; display:grid; place-items:center; min-height:46px; padding:6px 10px; overflow:hidden; border:0; color:var(--senior-text-main); background:transparent; font-size:12px; white-space:nowrap; }
.level-chip {
  margin-left: 4px;
}
.chip-frame { position:absolute; z-index:1; inset:0; overflow:hidden; color:#318bd3; opacity:.68; font-size:7px; font-weight:700; line-height:1; pointer-events:none; }
.text-frame-chip>span:last-child { position:relative; z-index:2; }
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
.user-chip {
  cursor:pointer;
  font:inherit;
  font-weight:700;
}
.user-card-menu { position:relative; min-width:126px; padding:8px 9px!important; border:0!important; border-radius:0!important; background:rgba(246,252,255,.88)!important; box-shadow:0 14px 32px rgba(23,89,142,.14)!important; backdrop-filter:blur(12px); overflow:hidden; }
.user-card-menu :deep(.el-dropdown-menu__item) { position:relative; z-index:2; display:block; min-height:38px; margin:0; padding:7px 8px; border-radius:0; color:var(--senior-text-main); line-height:normal; }
.user-card-menu :deep(.el-dropdown-menu__item:hover) { background:rgba(218,241,255,.36); }
/* Legacy selectors retained for other header chips. */
.status-pill {
  padding: 8px 12px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.30);
  border: 1px solid var(--senior-border-soft);
  backdrop-filter: blur(12px);
  color: var(--senior-text-main);
  font-size: 12px;
  white-space: nowrap;
}

.online-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--senior-success);
  box-shadow: 0 0 10px var(--senior-success);
  margin-right: 5px;
}

@media (max-width: 1000px) {
  .senior-banner {
    grid-template-columns: 1fr;
    justify-items: stretch;
  }

  .banner-brand {
    justify-content: flex-start;
  }

  .banner-right {
    flex-wrap: wrap;
  }

  .user-dropdown {
    margin-left: 10px;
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
