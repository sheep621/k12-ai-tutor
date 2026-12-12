/**
 * Web Speech API 封装 composable
 * - useSpeechRecognition: 语音识别(webkitSpeechRecognition), 带能力检测, 不可用时 supported=false 优雅降级
 * - useSpeechSynthesis: 文本朗读（千问在线语音优先，speechSynthesis 兜底）
 * 任何浏览器不支持时绝不报错白屏, 只是功能不可用
 */
import { ref, onBeforeUnmount } from 'vue'
import { cancelTtsPlayback, isTtsPlaybackSupported, speakWithTts } from './ttsPlayer'

/** 语音识别 */
export function useSpeechRecognition() {
  // 能力检测: Chrome/Edge 提供 webkitSpeechRecognition
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
  const supported = !!SpeechRecognition
  const listening = ref(false)
  const transcript = ref('')
  let recognition = null

  if (supported) {
    recognition = new SpeechRecognition()
    recognition.lang = 'zh-CN'
    recognition.continuous = false
    recognition.interimResults = false
  }

  /**
   * 开始识别
   * @param {Function} onResult 识别成功回调(text)
   * @param {Function} onError  失败/无声音回调
   */
  function start(onResult, onError) {
    if (!supported || listening.value) return
    listening.value = true
    transcript.value = ''
    recognition.onresult = (e) => {
      const text = Array.from(e.results).map(r => r[0].transcript).join('')
      transcript.value = text
      listening.value = false
      onResult && onResult(text)
    }
    recognition.onerror = (e) => {
      listening.value = false
      onError && onError(e)
    }
    recognition.onend = () => { listening.value = false }
    try {
      recognition.start()
    } catch (e) {
      listening.value = false
      onError && onError(e)
    }
  }

  /** 停止识别 */
  function stop() {
    if (recognition && listening.value) {
      try { recognition.stop() } catch (e) { /* 忽略 */ }
    }
    listening.value = false
  }

  onBeforeUnmount(() => stop())

  return { supported, listening, transcript, start, stop }
}

/** 文本朗读 */
export function useSpeechSynthesis() {
  const supported = isTtsPlaybackSupported()
  const speaking = ref(false)

  /**
   * 朗读文本(自动去除 markdown 符号与 emoji 之外的干扰)
   * @param {string} text 文本
   */
  function speak(text) {
    if (!supported || !text) return
    cancel()
    // 去掉 markdown 标记, 朗读更自然
    const plain = String(text)
      .replace(/```[\s\S]*?```/g, '代码略。')
      .replace(/[#*`>\[\]()_~-]/g, '')
    speaking.value = true
    speakWithTts(plain, {
      rate: 0.95,
      pitch: 1,
      volume: 1,
      onend: () => { speaking.value = false },
      onerror: () => { speaking.value = false }
    })
  }

  /** 停止朗读 */
  function cancel() {
    if (supported) cancelTtsPlayback()
    speaking.value = false
  }

  onBeforeUnmount(() => cancel())

  return { supported, speaking, speak, cancel }
}
