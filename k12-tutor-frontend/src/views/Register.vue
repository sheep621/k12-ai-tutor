<template>
  <div class="register-page">
    <video class="campus-video" autoplay muted loop playsinline aria-hidden="true">
      <source src="/media/campus.mp4" type="video/mp4" />
    </video>
    <div class="ambient ambient-one"></div>
    <div class="ambient ambient-two"></div>
    <div class="grid-lines"></div>

    <main class="register-shell">
      <header class="brand-bar">
        <div class="brand-logo-shell">
          <img class="brand-mark" src="@/assets/images/zhiban-ark-logo.png" alt="智伴方舟" />
        </div>
      </header>

      <section class="register-card">
        <div class="card-corner corner-tl"></div>
        <div class="card-corner corner-tr"></div>
        <div class="card-corner corner-bl"></div>
        <div class="card-corner corner-br"></div>

        <header class="card-header">
          <div class="eyebrow">// CREATE YOUR ACCOUNT</div>
          <h1>创建学习账号</h1>
          <p>填写年级和教材，系统会自动匹配对应的学习空间。</p>
        </header>

        <div class="step-bar">
          <div class="step active"><b>01</b><span>基础信息</span></div>
          <i></i>
          <div class="step active"><b>02</b><span>学习资料</span></div>
        </div>

        <el-form class="register-form" label-position="top" @submit.prevent="onRegister">
          <div class="form-section">
            <div class="section-title"><span>01</span><strong>基础信息</strong><i></i></div>
            <div class="field-grid">
              <el-form-item label="用户名" required>
                <el-input v-model="form.username" size="large" maxlength="20" autocomplete="username" placeholder="请输入 3-20 位字母、数字或下划线" />
              </el-form-item>
              <el-form-item label="昵称" required>
                <el-input v-model="form.nickname" size="large" maxlength="20" placeholder="AI 将如何称呼你？" />
              </el-form-item>
              <el-form-item label="密码" required>
                <el-input v-model="form.password" size="large" type="password" show-password autocomplete="new-password" placeholder="请输入至少 6 位密码" />
              </el-form-item>
              <el-form-item label="确认密码" required>
                <el-input v-model="confirmPassword" size="large" type="password" show-password autocomplete="new-password" placeholder="请再次输入密码" @keyup.enter="onRegister" />
              </el-form-item>
            </div>
          </div>

          <div class="form-section">
            <div class="section-title"><span>02</span><strong>学习资料</strong><i></i><em>用于匹配教材章节</em></div>
            <div class="field-grid">
              <el-form-item label="年级" required>
                <el-select v-model="form.grade" size="large" class="full-field" placeholder="请选择年级">
                  <el-option v-for="item in gradeOptions" :key="item.value" :label="item.label" :value="item.value" />
                </el-select>
              </el-form-item>
              <el-form-item label="教材版本" required>
                <el-select v-model="form.textbook" size="large" class="full-field" placeholder="请选择教材版本">
                  <el-option v-for="item in textbookOptions" :key="item.value" :label="item.label" :value="item.value" />
                </el-select>
              </el-form-item>
            </div>

            <div class="stage-preview">
              <span class="preview-label">自动匹配学习空间</span>
              <strong>{{ selectedStageMeta.emoji }} {{ selectedStageMeta.label }}</strong>
              <span>{{ selectedGradeLabel }} · {{ form.textbook }}</span>
            </div>
          </div>

          <el-button class="register-button" type="primary" size="large" :loading="loading" native-type="submit">
            {{ loading ? '正在创建账号…' : '立即注册' }}
          </el-button>
        </el-form>

        <footer class="card-footer">
          已有账号？<router-link to="/login">返回登录</router-link>
        </footer>
      </section>
    </main>
  </div>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register } from '@/api/user'
import { useUserStore } from '@/stores/user'
import { STAGES } from '@/config/stages'
import { GRADE_OPTIONS, TEXTBOOK_OPTIONS, gradeLabel, stageFromGrade } from '@/config/grades'

const router = useRouter()
const userStore = useUserStore()
const stages = STAGES
const gradeOptions = GRADE_OPTIONS
const textbookOptions = TEXTBOOK_OPTIONS
const loading = ref(false)
const confirmPassword = ref('')
const form = reactive({ username: '', password: '', nickname: '', grade: 1, textbook: '人教版教材' })
const selectedStage = computed(() => stageFromGrade(form.grade))
const selectedStageMeta = computed(() => stages.find(item => item.value === selectedStage.value) || stages[0])
const selectedGradeLabel = computed(() => gradeLabel(form.grade))

async function onRegister() {
  const username = form.username.trim()
  const nickname = form.nickname.trim() || username
  if (!/^[a-zA-Z0-9_]{3,20}$/.test(username)) return ElMessage.warning('用户名需为 3-20 位字母、数字或下划线')
  if (form.password.length < 6) return ElMessage.warning('密码长度不能少于 6 位')
  if (form.password !== confirmPassword.value) return ElMessage.warning('两次输入的密码不一致')
  if (!nickname) return ElMessage.warning('请输入昵称')

  loading.value = true
  try {
    await register({ username, password: form.password, nickname, grade: Number(form.grade), textbook: form.textbook, stage: selectedStage.value })
    userStore.logout()
    ElMessage.success('注册成功，请重新登录')
    await router.replace('/login')
  } catch { /* request interceptor shows the server message */ } finally {
    loading.value = false
  }
}
</script>

<style scoped lang="scss">
.register-page { position:relative; min-height:100vh; overflow:hidden; color:#173d62; background:#a9dafa; }
.campus-video { position:fixed; z-index:0; inset:0; width:100vw; height:100vh; object-fit:cover; object-position:center; pointer-events:none; }
.register-page::before { content:''; position:absolute; z-index:0; inset:0; background:linear-gradient(90deg,rgba(10,58,104,.30),rgba(16,110,173,.08) 50%,rgba(255,255,255,.06)); }
.ambient,.grid-lines { display:none; }
.register-shell { position:relative; z-index:1; width:min(760px,calc(100% - 32px)); margin:0 auto; padding:30px 0 20px; }
.brand-bar { display:flex; align-items:center; justify-content:center; margin-bottom:20px; }
.brand-logo-shell { position:relative; width:210px; overflow:hidden; filter:drop-shadow(0 4px 8px rgba(9,51,91,.28)); }
.brand-mark { display:block; width:100%; height:auto; filter:saturate(.82) contrast(1.16) brightness(1.08) drop-shadow(0 2px 0 rgba(255,255,255,.85)); }
.brand-logo-shell::after { content:''; position:absolute; top:-38%; bottom:-38%; left:-32%; width:18%; transform:skewX(-23deg) translateX(-340%); background:linear-gradient(90deg,transparent,rgba(255,255,255,.92),rgba(89,167,216,.24),transparent); animation:logo-light-sweep 5s ease-in-out infinite; }
.register-card { position:relative; padding:34px 42px 22px; border:1px solid rgba(255,255,255,.76); background:rgba(248,253,255,.64); box-shadow:0 24px 80px rgba(10,57,97,.23),inset 0 1px rgba(255,255,255,.76); backdrop-filter:blur(18px) saturate(125%); -webkit-backdrop-filter:blur(18px) saturate(125%); }
.card-corner { position:absolute; width:24px; height:24px; border-color:rgba(22,126,194,.82); border-style:solid; opacity:.9; }
.corner-tl { top:-1px; left:-1px; border-width:2px 0 0 2px; }.corner-tr { top:-1px; right:-1px; border-width:2px 2px 0 0; }.corner-bl { bottom:-1px; left:-1px; border-width:0 0 2px 2px; }.corner-br { right:-1px; bottom:-1px; border-width:0 2px 2px 0; }
.card-header { text-align:center; }.eyebrow { color:#167ec1; font-size:10px; letter-spacing:2px; }.card-header h1 { margin:9px 0 5px; color:#173d62; font-size:28px; }.card-header p { margin:0; color:#54728b; font-size:12px; }
.step-bar { display:flex; align-items:center; justify-content:center; gap:12px; margin:24px 0 20px; }.step { display:flex; align-items:center; gap:7px; color:#638199; font-size:11px; }.step b { display:grid; place-items:center; width:25px; height:25px; border:1px solid rgba(22,126,193,.55); color:#167ec1; font-size:10px; }.step.active span { color:#173d62; }.step-bar i { width:70px; height:1px; background:linear-gradient(90deg,#248fcf,rgba(36,143,207,.15)); }
.form-section { padding:18px 0 4px; border-top:1px solid rgba(78,132,172,.20); }.section-title { display:flex; align-items:center; gap:8px; margin-bottom:14px; }.section-title span { color:#167ec1; font-size:10px; }.section-title strong { color:#173d62; font-size:13px; }.section-title i { flex:1; height:1px; background:rgba(78,132,172,.22); }.section-title em { color:#648299; font-size:10px; font-style:normal; }
.field-grid { display:grid; grid-template-columns:1fr 1fr; gap:0 18px; }.register-form :deep(.el-form-item) { margin-bottom:15px; }.register-form :deep(.el-form-item__label) { padding-bottom:6px; color:#355b78; font-size:11px; }.register-form :deep(.el-input__wrapper),.register-form :deep(.el-select__wrapper) { min-height:40px; border:1px solid rgba(74,133,176,.30); border-radius:3px; background:rgba(255,255,255,.82); box-shadow:none; }.register-form :deep(.el-input__inner),.register-form :deep(.el-select__selected-item) { color:#173d62; }.register-form :deep(.el-input__inner::placeholder) { color:#7692a6; }.full-field { width:100%; }
.stage-preview { display:flex; align-items:center; gap:10px; margin:2px 0 14px; padding:11px 13px; border-left:2px solid #258dca; background:rgba(66,154,209,.12); }.preview-label { color:#638199; font-size:10px; }.stage-preview strong { color:#173d62; font-size:12px; }.stage-preview > span:last-child { margin-left:auto; color:#52718a; font-size:10px; }
.register-button { width:100%; height:46px; margin-top:14px; border:0; border-radius:3px; color:#fff; font-weight:800; background:linear-gradient(100deg,#167ec1,#4c9fe0); box-shadow:0 8px 24px rgba(24,119,183,.24); }.card-footer { margin-top:18px; color:#54728b; font-size:11px; text-align:center; }.card-footer a { margin-left:5px; color:#167ec1; font-weight:700; text-decoration:none; }.page-footer { margin-top:16px; color:#eff9ff; font-size:9px; letter-spacing:1px; text-align:center; text-shadow:0 1px 5px rgba(9,51,91,.52); }
@media(max-width:620px){.register-page{background-size:auto 100vh}.register-shell{width:calc(100% - 20px);padding-top:16px}.register-card{padding:28px 20px 18px}.field-grid{grid-template-columns:1fr}.card-header h1{font-size:24px}.stage-preview{align-items:flex-start;flex-wrap:wrap}.stage-preview>span:last-child{width:100%;margin-left:0}.step-bar i{width:35px}}
@keyframes logo-light-sweep { 0%,28%{transform:skewX(-23deg) translateX(-340%);opacity:0}34%{opacity:1}58%,100%{transform:skewX(-23deg) translateX(880%);opacity:0} }
</style>
