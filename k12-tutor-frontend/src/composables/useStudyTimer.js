/**
 * 学习时长埋点 composable
 * 用法: 在页面 setup 中调用 useStudyTimer('chat')
 * - 组件挂载时开始计时
 * - 组件卸载时若累计时长 > 5 秒, POST /api/study/record 上报
 * - 页面关闭(beforeunload)时也尝试用 sendBeacon 上报
 */
import { onMounted, onBeforeUnmount } from 'vue'
import { recordStudy } from '@/api/study'
import { useUserStore } from '@/stores/user'

export function useStudyTimer(module) {
  const userStore = useUserStore()
  let startTime = 0
  let reported = false

  /** 上报学习时长(>5秒才上报) */
  function report(useBeacon = false) {
    if (reported || !userStore.userId || !startTime) return
    const seconds = Math.round((Date.now() - startTime) / 1000)
    if (seconds <= 5) return
    reported = true
    const payload = { userId: userStore.userId, module, subject: userStore.currentSubject, seconds }
    if (useBeacon && navigator.sendBeacon) {
      // 页面关闭场景用 sendBeacon 保证请求发出
      try {
        navigator.sendBeacon('/api/study/record',
          new Blob([JSON.stringify(payload)], { type: 'application/json' }))
        return
      } catch (e) { /* 降级为普通请求 */ }
    }
    recordStudy(payload).catch(() => {})
  }

  const onUnload = () => report(true)

  onMounted(() => {
    startTime = Date.now()
    window.addEventListener('beforeunload', onUnload)
  })

  onBeforeUnmount(() => {
    window.removeEventListener('beforeunload', onUnload)
    report(false)
  })
}
