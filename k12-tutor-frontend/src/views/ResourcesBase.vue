<!--
  资源中心基础版 (stage3 及以下)
  - 类型筛选 tab + 学科筛选
  - 资源卡片列表
  - AI生成 / 上传资源 弹窗
  - 不使用高中玻璃风
-->
<template>
  <div class="res-page">
    <div class="res-head">
      <h2 class="k-title">📦 资源中心</h2>
      <div v-if="userStore.stage !== 1" class="head-ops">
        <el-button type="primary" @click="genDlg = true">✨ AI 生成资源</el-button>
        <el-button @click="uploadDlg = true">📤 上传资源</el-button>
      </div>
    </div>

    <div class="filter-row">
      <el-tabs v-model="curType" class="type-tabs" @tab-change="loadList">
        <el-tab-pane v-for="t in typeTabs" :key="t.value" :label="t.label" :name="t.value" />
      </el-tabs>
      <el-select v-model="curSubject" class="subject-filter" @change="loadList">
        <el-option label="📚 全部学科" value="" />
        <el-option v-for="s in subjects" :key="s.name" :value="s.name" :label="`${s.emoji} ${s.name}`" />
      </el-select>
    </div>

    <div v-loading="loading" class="res-grid">
      <div v-for="r in list" :key="r.resourceId" class="res-card k-card" @click="openResource(r)">
        <span v-if="r.subject" class="subject-badge"
          :style="{ background: getSubjectMeta(r.subject).color }" :title="r.subject">
          {{ getSubjectMeta(r.subject).emoji }}
        </span>
        <div class="res-cover">{{ r.coverEmoji || typeEmoji(r.type) }}</div>
        <div class="res-title">{{ r.title }}</div>
        <div class="res-meta">
          <el-tag size="small" :type="sourceTag(r.source)">{{ sourceLabel(r.source) }}</el-tag>
          <span class="k-sub res-topic">{{ r.topic }}</span>
        </div>
      </div>
      <el-empty v-if="!loading && !list.length" description="暂无资源" style="grid-column: 1 / -1" />
    </div>

    <!-- AI 生成 -->
    <el-dialog v-model="genDlg" title="✨ AI 生成资源" width="440px" align-center>
      <el-form label-position="top">
        <el-form-item label="资源类型">
          <el-radio-group v-model="genForm.type">
            <el-radio-button v-if="userStore.stage !== 2" value="doc">📄 文档</el-radio-button>
            <el-radio-button v-if="userStore.stage !== 2" value="ppt">📊 PPT</el-radio-button>
            <el-radio-button value="video">🎞️ 视频脚本</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="学科">
          <el-select v-model="genForm.subject" style="width: 100%">
            <el-option v-for="s in subjects" :key="s.name" :value="s.name" :label="`${s.emoji} ${s.name}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="主题">
          <el-input v-model="genForm.topic" :placeholder="topicPlaceholder(genForm.subject, '如: 机器学习入门')" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="genDlg = false">取消</el-button>
        <el-button type="primary" :loading="genLoading" @click="doGenerate">开始生成</el-button>
      </template>
    </el-dialog>

    <!-- 上传 -->
    <el-dialog v-model="uploadDlg" title="📤 上传资源" width="440px" align-center>
      <el-form label-position="top">
        <el-form-item label="标题">
          <el-input v-model="upForm.title" placeholder="资源标题" />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="upForm.type" style="width: 100%">
            <el-option v-for="t in typeTabs.filter(x => x.value !== 'all')" :key="t.value"
              :label="t.label" :value="t.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="学科">
          <el-select v-model="upForm.subject" style="width: 100%">
            <el-option v-for="s in subjects" :key="s.name" :value="s.name" :label="`${s.emoji} ${s.name}`" />
          </el-select>
        </el-form-item>
        <el-form-item label="主题">
          <el-input v-model="upForm.topic" placeholder="所属主题(可选)" />
        </el-form-item>
        <el-form-item label="文件">
          <el-upload ref="uploadRef" :auto-upload="false" :limit="1" :on-change="onFileChange" drag>
            <div style="padding: 16px">📁 点击或拖拽文件到此处</div>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="uploadDlg = false">取消</el-button>
        <el-button type="primary" :loading="upLoading" @click="doUpload">上传</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { getSubjects, getSubjectMeta, topicPlaceholder } from '@/config/subjects'
import { listResources, generateResource, uploadResource } from '@/api/resource'
import { useStudyTimer } from '@/composables/useStudyTimer'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
useStudyTimer('resource')

const typeTabs = userStore.stage === 1
  ? [{ value: 'all', label: '全部' }, { value: 'storybook', label: '📖 绘本' }, { value: 'quiz', label: '🎮 练习小游戏' }]
  : [
      { value: 'all', label: '全部' }, { value: 'doc', label: '📄 文档' }, { value: 'ppt', label: '📊 PPT' },
      { value: 'video', label: '🎞️ 视频脚本' }, { value: 'storybook', label: '📖 绘本' }, { value: 'animation', label: '🎬 动画' }
    ]

if (userStore.stage === 2) {
  typeTabs.splice(0, typeTabs.length,
    { value: 'all', label: '全部' },
    { value: 'video', label: '教学视频' },
    { value: 'quiz', label: '配套练习' }
  )
}

const curType = ref(String(route.query.type || 'all'))
const curSubject = ref(userStore.stage <= 2 ? userStore.currentSubject : '')
const subjects = computed(() => getSubjects(userStore.stage))
const list = ref([])
const loading = ref(false)
const genDlg = ref(false)
const genLoading = ref(false)
const genForm = reactive({ type: userStore.stage === 2 ? 'video' : 'doc', topic: String(route.query.topic || ''), subject: userStore.currentSubject })
const uploadDlg = ref(false)
const upLoading = ref(false)
const upForm = reactive({ title: '', type: 'doc', topic: '', subject: userStore.currentSubject })
let upFile = null

function typeEmoji(type) {
  return { doc: '📄', ppt: '📊', video: '🎞️', storybook: '📖', animation: '🎬', quiz: '🎮', code: '💻' }[type] || '📦'
}
function sourceLabel(s) { return { generated: 'AI生成', uploaded: '上传', builtin: '内置' }[s] || s }
function sourceTag(s) { return { generated: 'success', uploaded: 'warning', builtin: 'info' }[s] || 'info' }

async function loadList() {
  loading.value = true
  try {
    const params = { userId: userStore.userId, stage: userStore.stage, subject: userStore.stage <= 2 ? userStore.currentSubject : undefined }
    if (curType.value !== 'all') params.type = curType.value
    if (curSubject.value) params.subject = curSubject.value
    const allowed = userStore.stage === 2 ? ['video', 'quiz'] : null
    list.value = ((await listResources(params)) || []).filter(item => !allowed || allowed.includes(item.type))
  } catch (e) { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

function openResource(r) {
  if (r.type === 'storybook') {
    router.push({ path: '/storybook', query: { resourceId: r.resourceId } })
  } else if (r.type === 'quiz') {
    router.push({ path: '/quiz', query: { topic: r.topic || r.title, auto: 1 } })
  } else if (r.type === 'animation') {
    router.push({ path: '/animation', query: { topic: r.topic || r.title, auto: 1 } })
  } else {
    router.push(`/resource/${r.resourceId}`)
  }
}

async function doGenerate() {
  if (!genForm.topic.trim()) {
    ElMessage.warning('请输入主题')
    return
  }
  genLoading.value = true
  try {
    const data = await generateResource({
      userId: userStore.userId, stage: userStore.stage,
      topic: genForm.topic.trim(), type: genForm.type,
      subject: genForm.subject
    })
    ElMessage.success('生成成功!')
    genDlg.value = false
    await loadList()
    if (data?.resourceId) router.push(`/resource/${data.resourceId}`)
  } catch (e) { /* 拦截器已提示 */ } finally {
    genLoading.value = false
  }
}

function onFileChange(file) { upFile = file.raw }

async function doUpload() {
  if (!upFile) { ElMessage.warning('请选择文件'); return }
  if (!upForm.title.trim()) { ElMessage.warning('请输入标题'); return }
  upLoading.value = true
  try {
    const fd = new FormData()
    fd.append('file', upFile)
    fd.append('userId', userStore.userId)
    fd.append('title', upForm.title.trim())
    fd.append('type', upForm.type)
    fd.append('topic', upForm.topic.trim())
    fd.append('stage', userStore.stage)
    fd.append('subject', upForm.subject)
    await uploadResource(fd)
    ElMessage.success('上传成功!')
    uploadDlg.value = false
    upFile = null
    loadList()
  } catch (e) { /* 拦截器已提示 */ } finally {
    upLoading.value = false
  }
}

onMounted(loadList)
watch(() => userStore.currentSubject, () => {
  if (userStore.stage <= 2) curSubject.value = userStore.currentSubject
  loadList()
})
</script>

<style scoped lang="scss">
.res-page { max-width: 1100px; margin: 0 auto; padding: 0 16px 30px; }
.res-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px; }
.res-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 14px; min-height: 120px; }
.filter-row { display: flex; align-items: flex-start; gap: 14px; }
.type-tabs { flex: 1; min-width: 0; }
.subject-filter { width: 140px; flex-shrink: 0; margin-top: 4px; }
.res-card {
  cursor: pointer; text-align: center; transition: transform 0.15s; padding: 22px 14px;
  position: relative;
  &:hover { transform: translateY(-4px); }
}
.subject-badge {
  position: absolute; top: 8px; right: 8px;
  width: 24px; height: 24px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  font-size: 13px; box-shadow: var(--shadow);
}
.res-cover { font-size: 46px; }
.res-title { font-weight: 800; margin: 8px 0 6px; font-size: var(--font-base); }
.res-meta { display: flex; align-items: center; justify-content: center; gap: 8px; }
.res-topic { font-size: 12px; max-width: 100px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
</style>
