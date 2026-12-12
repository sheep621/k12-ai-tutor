<!--
  登录页
  - 用户名密码登录, 成功后 pinia 存用户信息, 按 stage 跳对应首页
-->
<template>
  <div class="login-page">
    <video class="campus-video" autoplay muted loop playsinline aria-hidden="true">
      <source src="/media/campus.mp4" type="video/mp4" />
    </video>
    <section class="login-brand-hero" aria-label="智伴方舟">
      <div class="logo-sweep-shell">
        <img class="hero-logo" src="@/assets/images/zhiban-ark-logo.png" alt="智伴方舟" />
      </div>
      <p>AI智能体伴您学习每一天，愿您在学业上乘风破浪！</p>
    </section>
    <div class="login-card k-card">
      <img class="login-logo" src="@/assets/images/zhiban-ark-logo.png" alt="智伴方舟" />
      <p class="login-sub">多模态AI智能学习助手</p>
      <el-form @submit.prevent="onLogin">
        <el-form-item>
          <el-input v-model="form.username" size="large" placeholder="用户名" :prefix-icon="User" />
        </el-form-item>
        <el-form-item>
          <el-input v-model="form.password" size="large" type="password" show-password
            placeholder="密码" :prefix-icon="Lock" @keyup.enter="onLogin" />
        </el-form-item>
        <el-button class="login-btn" type="primary" size="large" :disabled="loading" native-type="submit">登录</el-button>
      </el-form>
      <div class="login-footer">
        还没有账号? <router-link to="/register" class="link">立即注册</router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock } from '@element-plus/icons-vue'
import { login, getUserInfo } from '@/api/user'
import { useUserStore } from '@/stores/user'
import { DEFAULT_SUBJECT } from '@/config/subjects'

const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

/** 登录: 成功后保存用户信息并按学段跳首页(布局自动分发) */
async function onLogin() {
  if (loading.value) return
  if (!form.username || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    const data = await login({ username: form.username, password: form.password })
    userStore.setUser({
      userId: data.userId, username: data.username,
      nickname: data.nickname, stage: data.stage || 1, grade: data.grade || 1,
      textbook: data.textbook || '人教版教材', token: data.token || '',
      currentSubject: DEFAULT_SUBJECT
    })
    // 拉取积分等级信息(失败不阻塞)
    try {
      const info = await getUserInfo(data.userId)
      userStore.setPoints(info.points, info.level)
    } catch (e) { /* 忽略 */ }
    ElMessage.success('欢迎回来!')
    router.push('/')
  } catch (e) { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}
</script>

<style scoped lang="scss">
.login-page {
  position: relative;
  overflow: hidden;
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  padding: clamp(24px, 5vw, 88px);
  background: #a9dafa;
}
.campus-video {
  position: absolute;
  z-index: 0;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  object-position: center;
  pointer-events: none;
}
.login-page::before {
  content: '';
  position: absolute;
  z-index: 0;
  inset: 0;
  background: linear-gradient(90deg, rgba(10, 64, 118, .18) 0%, rgba(18, 116, 182, .05) 48%, rgba(255, 255, 255, .08) 100%);
}
.login-card {
  position: relative;
  z-index: 1;
  width: min(400px, 100%);
  margin-right: clamp(0px, 3vw, 56px);
  padding: 40px 36px;
  text-align: center;
  border: 1px solid rgba(255, 255, 255, .72);
  border-radius: 18px;
  background: rgba(250, 253, 255, .60);
  box-shadow: 0 18px 48px rgba(26, 80, 126, .20), inset 0 1px rgba(255, 255, 255, .68);
  backdrop-filter: blur(18px) saturate(125%);
  -webkit-backdrop-filter: blur(18px) saturate(125%);
}
.login-card::before,
.login-card::after {
  display: none !important;
}
.login-brand-hero {
  position: absolute;
  z-index: 1;
  top: clamp(18px, 2.8vh, 38px);
  left: clamp(250px, 21vw, 420px);
  width: min(280px, 20vw);
  color: #0c4d83;
  text-align: center;
  pointer-events: none;
}
.logo-sweep-shell {
  position: relative;
  overflow: hidden;
  filter: drop-shadow(0 10px 14px rgba(10, 74, 128, .20));
}
.hero-logo {
  display: block;
  width: 100%;
  height: auto;
  filter: saturate(1.52) contrast(1.4) brightness(.76) drop-shadow(0 2px 0 rgba(223, 246, 255, .92)) drop-shadow(0 7px 8px rgba(0, 37, 95, .46));
}
.logo-sweep-shell::after {
  content: '';
  position: absolute;
  top: -34%;
  bottom: -34%;
  left: -38%;
  width: 12%;
  transform: skewX(-23deg) translateX(-340%);
  background: linear-gradient(90deg, transparent, rgba(140, 232, 255, .16) 16%, rgba(255, 255, 255, .98) 50%, rgba(62, 151, 230, .44) 82%, transparent);
  animation: logo-light-sweep 4.8s ease-in-out infinite;
}
.login-brand-hero p {
  margin: 8px auto 0;
  color: #063e71;
  font-size: clamp(13px, 1.02vw, 16px);
  font-weight: 700;
  line-height: 1.65;
  white-space: nowrap;
  text-shadow: 0 1px 2px rgba(255, 255, 255, .78);
}
.login-logo { width:204px; height:auto; display:block; margin:0 auto 8px; filter:saturate(1.28) contrast(1.2) brightness(.84); }
.login-sub { margin:0 0 24px; color:#54728b; }
@keyframes logo-light-sweep {
  0%, 28% { transform: skewX(-23deg) translateX(-340%); opacity: 0; }
  34% { opacity: 1; }
  58%, 100% { transform: skewX(-23deg) translateX(880%); opacity: 0; }
}
.login-card :deep(.el-input__wrapper) { background: rgba(255, 255, 255, .78); box-shadow: 0 0 0 1px rgba(86, 137, 179, .20) inset; }
.login-card :deep(.el-input__inner) { color: #173d62; }
.login-btn,
.login-btn:hover,
.login-btn:focus,
.login-btn:focus-visible,
.login-btn:active,
.login-btn.is-disabled,
.login-btn.is-disabled:hover {
  position:relative;
  width:100%;
  height:48px;
  border-radius:12px;
  border-color:#409eff;
  background:#409eff;
  color:transparent;
  font-size:0;
  opacity:1;
  outline:0;
  box-shadow:0 10px 22px rgba(64, 158, 255, .34);
  transform:none;
}
.login-btn::before { content:'登录'; position:absolute; top:50%; left:50%; transform:translate(-50%,-50%); color:#fff; font-size:17px; font-weight:700; line-height:1; white-space:nowrap; }
.login-footer { margin-top: 18px; color: #54728b; }
.link { color: #167dc0; font-weight: 700; }
@media(max-width:680px) {
  .login-page { justify-content: center; padding: 20px; }
  .login-card { margin-right: 0; }
  .login-brand-hero { top: 18px; left: 50%; width: min(230px, calc(100vw - 42px)); transform: translateX(-50%); }
  .login-brand-hero p { margin-top: 4px; font-size: 11px; }
}
</style>
