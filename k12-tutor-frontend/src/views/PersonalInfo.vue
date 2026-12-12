<template>
  <div class="personal-info-page">
    <section class="personal-panel">
      <header>
        <span>个人信息</span>
        <small>更新后将自动切换到对应学段</small>
      </header>
      <dl>
        <div><dt>账号</dt><dd>{{ userStore.username }}</dd></div>
        <div><dt>名称</dt><dd>{{ displayName }}</dd></div>
      </dl>
      <el-form label-position="top" @submit.prevent="saveGrade">
        <el-form-item label="年级">
          <el-select v-model="grade" size="large" class="grade-select">
            <el-option v-for="item in GRADE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="教材版本">
          <el-select v-model="textbook" size="large" class="grade-select">
            <el-option v-for="item in TEXTBOOK_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-button type="primary" :loading="saving" native-type="submit">保存信息</el-button>
      </el-form>
    </section>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { updatePersonalInfo } from '@/api/user'
import { GRADE_OPTIONS, TEXTBOOK_OPTIONS } from '@/config/grades'

const userStore = useUserStore()
const grade = ref(Number(userStore.grade))
const textbook = ref(userStore.textbook)
const saving = ref(false)
const displayName = computed(() => String(userStore.nickname || userStore.username).replace(/（.*?）|\(.*?\)/g, '').trim())

async function saveGrade() {
  saving.value = true
  try {
    const info = await updatePersonalInfo({ userId: userStore.userId, grade: grade.value, textbook: textbook.value })
    userStore.setUser({ ...info, token: userStore.token, currentSubject: userStore.currentSubject })
    userStore.setGrade(info.grade, info.stage)
    ElMessage.success('个人信息已更新')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped lang="scss">
.personal-info-page { min-height:calc(100vh - 180px); display:grid; place-items:start center; padding:44px 20px; }
.personal-panel { width:min(500px,100%); padding:30px; color:var(--senior-text-main); background:rgba(255,255,255,.28); }
.personal-panel header { display:flex; align-items:baseline; justify-content:space-between; gap:12px; padding-bottom:14px; border-bottom:1px solid rgba(49,139,211,.18); }
.personal-panel header span { font-size:22px; font-weight:800; }.personal-panel header small { color:var(--senior-text-sub); font-size:11px; }
dl { margin:20px 0; display:grid; gap:10px; } dl div { display:flex; justify-content:space-between; gap:12px; padding:10px 0; border-bottom:1px solid rgba(49,139,211,.1); } dt { color:var(--senior-text-sub); } dd { margin:0; font-weight:700; }.grade-select { width:100%; }
</style>
