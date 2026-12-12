<template>
  <div v-if="info" class="generation-provenance" :class="[`is-${info.tone}`, { compact }]">
    <span class="status-dot" aria-hidden="true" />
    <strong>{{ info.label }}</strong>
    <span v-if="!compact && detail" class="detail">{{ detail }}</span>
    <span v-if="!compact && meta?.elapsedMs" class="elapsed">{{ meta.elapsedMs }} ms</span>
    <span v-if="!compact && meta?.requestId" class="request-id" :title="meta.requestId">
      #{{ String(meta.requestId).slice(0, 8) }}
    </span>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  meta: { type: Object, default: null },
  source: { type: String, default: '' },
  compact: { type: Boolean, default: false }
})

const status = computed(() => {
  if (props.meta?.status) return String(props.meta.status).toUpperCase()
  const source = String(props.source || '').toLowerCase()
  if (source === 'agent-generated') return 'AGENT_GENERATED'
  if (source === 'local-fallback') return 'LOCAL_FALLBACK'
  if (source === 'uploaded') return 'UPLOADED'
  if (source === 'builtin') return 'BUILTIN'
  return source ? 'UNKNOWN' : ''
})

const info = computed(() => ({
  AGENT_GENERATED: { label: '智能体真实生成', tone: 'agent' },
  LOCAL_FALLBACK: { label: '本地演示降级内容', tone: 'fallback' },
  SAFETY_BLOCKED: { label: '本地安全策略处理', tone: 'safety' },
  UPLOADED: { label: '用户上传资源', tone: 'uploaded' },
  BUILTIN: { label: '系统内置资源', tone: 'builtin' },
  UNKNOWN: { label: '历史来源未记录', tone: 'unknown' }
}[status.value] || null))

const detail = computed(() => {
  if (status.value === 'LOCAL_FALLBACK') return props.meta?.fallbackReason || '智能体未返回可用结果'
  if (status.value === 'AGENT_GENERATED') return [props.meta?.agent, props.meta?.model].filter(Boolean).join(' · ')
  if (status.value === 'SAFETY_BLOCKED') return props.meta?.fallbackReason || '请求未提交给大模型'
  if (status.value === 'UNKNOWN') return props.meta?.fallbackReason || '旧数据无法证明由智能体生成'
  return props.meta?.agent || ''
})
</script>

<style scoped>
.generation-provenance {
  display: flex;
  align-items: center;
  gap: 7px;
  width: fit-content;
  max-width: 100%;
  min-height: 28px;
  padding: 5px 9px;
  border: 1px solid #b9d9c4;
  background: #f4fbf6;
  color: #17653a;
  font-size: 12px;
  line-height: 1.35;
}
.status-dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; flex: 0 0 auto; }
.detail { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: inherit; opacity: .82; }
.elapsed, .request-id { white-space: nowrap; opacity: .68; }
.is-fallback { border-color: #edb46b; background: #fff7eb; color: #934b00; }
.is-safety { border-color: #e3a2a2; background: #fff3f3; color: #9b2525; }
.is-uploaded { border-color: #9cc6ec; background: #f2f8ff; color: #245f96; }
.is-builtin, .is-unknown { border-color: #c8cdd4; background: #f7f8fa; color: #58616d; }
.compact { min-height: 23px; padding: 3px 7px; font-size: 11px; }
</style>
