/**
 * 路由配置
 * - /login /register 独立页面
 * - 其余页面挂在 Layout 分发器下(根据 stage 自动选择儿童版/高年级版布局)
 * - 全局守卫: 未登录跳转登录页
 */
import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { cancelTtsPlayback } from '@/composables/ttsPlayer'

// Prevent the browser from restoring a previous scroll offset after a refresh.
if ('scrollRestoration' in window.history) {
  window.history.scrollRestoration = 'manual'
}

const routes = [
  { path: '/login', name: 'Login', component: () => import('@/views/Login.vue') },
  { path: '/register', name: 'Register', component: () => import('@/views/Register.vue') },
  {
    path: '/',
    component: () => import('@/components/Layout.vue'),
    children: [
      // 首页: Home.vue 内部按 stage 分发 HomeKids / HomeSenior
      { path: '', name: 'Home', component: () => import('@/views/Home.vue') },
      { path: 'chat', name: 'Chat', component: () => import('@/views/Chat.vue') },
      { path: 'knowledge', name: 'KnowledgeSenior', component: () => import('@/views/KnowledgeSenior.vue') },
      { path: 'storybook', name: 'Storybook', component: () => import('@/views/Storybook.vue') },
      { path: 'animation', name: 'Animation', component: () => import('@/views/Animation.vue') },
      { path: 'course', name: 'CourseJunior', component: () => import('@/views/CourseJunior.vue') },
      { path: 'quiz', name: 'Quiz', component: () => import('@/views/Quiz.vue') },
      { path: 'wrong-review', name: 'WrongReviewJunior', component: () => import('@/views/WrongReviewJunior.vue') },
      { path: 'history-paths', name: 'HistoryPathsJunior', component: () => import('@/views/HistoryPathsJunior.vue') },
      { path: 'wrong-review-senior', name: 'WrongReviewSenior', component: () => import('@/views/WrongReviewSenior.vue') },
      { path: 'codelab', name: 'CodeLab', component: () => import('@/views/CodeLab.vue') },
      { path: 'resources', name: 'Resources', component: () => import('@/views/Resources.vue') },
      { path: 'resources/doc/:id', name: 'ResourceDocSenior', component: () => import('@/views/ResourceDetail.vue') },
      { path: 'resources/video/:id', name: 'ResourceVideoSenior', component: () => import('@/views/ResourceDetail.vue') },
      { path: 'resources/mindmap/:id', name: 'ResourceMindmapSenior', component: () => import('@/views/ResourceDetail.vue') },
      { path: 'resource/:id', name: 'ResourceDetail', component: () => import('@/views/ResourceDetail.vue') },
      { path: 'profile', name: 'Profile', component: () => import('@/views/Profile.vue') },
      { path: 'personal-info', name: 'PersonalInfo', component: () => import('@/views/PersonalInfo.vue') },
      { path: 'path', name: 'LearningPath', component: () => import('@/views/LearningPath.vue') },
      { path: 'evaluation', name: 'LearningEvaluation', component: () => import('@/views/LearningEvaluation.vue') }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 登录守卫
router.beforeEach((to) => {
  // 路由开始切换时立即停止当前页面的所有语音，避免等待组件卸载才清理。
  cancelTtsPlayback()
  const userStore = useUserStore()
  if (!userStore.isLogin && to.name !== 'Login' && to.name !== 'Register') {
    return { name: 'Login' }
  }
  return true
})

// Every new page starts at its top. Individual scrollable resource panes keep
// their own position because this only moves the document viewport.
router.afterEach(() => {
  requestAnimationFrame(() => window.scrollTo({ top: 0, left: 0, behavior: 'auto' }))
})

export default router
