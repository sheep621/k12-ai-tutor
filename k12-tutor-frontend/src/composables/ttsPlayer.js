/**
 * Unified speech player.
 *
 * Online audio remains the preferred path. profile_onboarding audio is also
 * persisted by the backend, so fixed guide phrases are synthesized once and
 * reused after page refreshes and backend restarts. Long text is split into sentence
 * sized jobs so the first sentence can start quickly while later sentences
 * are fetched in the background. The public cancel/onend/onerror contract is
 * kept at the level of one speakWithTts call.
 */
const queue = []
let activeJob = null
let activeAudio = null
let activeObjectUrl = ''
let cancelActiveAudio = null
let cancelBrowserSpeech = null
let cancelGestureWait = null
let playbackGeneration = 0

const FIRST_SEGMENT_TIMEOUT_MS = 2500
// 固定引导语音可能需要从后端磁盘缓存读取，首次未命中时也要给在线语音足够时间，
// 避免刚发起请求就切换到浏览器 TTS。
const PROFILE_GUIDE_TIMEOUT_MS = 30000
const PROFILE_AUTOPLAY_RETRY_TIMEOUT_MS = 30000
const AUDIO_CACHE_TTL_MS = 30 * 60 * 1000
const AUDIO_CACHE_MAX = 128
const audioCache = new Map()

export function isTtsPlaybackSupported() {
  return typeof window !== 'undefined' && (
    typeof window.Audio === 'function' ||
    (!!window.speechSynthesis && !!window.SpeechSynthesisUtterance)
  )
}

export function speakWithTts(text, options = {}) {
  const content = String(text || '').trim()
  if (!content || !isTtsPlaybackSupported()) return false
  if (options.interrupt) cancelTtsPlayback()

  const scene = String(options.scene || '')
  // 引导页文案与预热脚本按“完整文案”建立缓存键，不能像动态对话一样拆成多个片段。
  const segments = scene === 'profile_onboarding' ? [content] : splitSpeechText(content)
  queue.push({
    text: content,
    segments: segments.length ? segments : [content],
    stage: currentStage(),
    scene,
    rate: Number(options.rate ?? 1),
    pitch: Number(options.pitch ?? 1),
    volume: Number(options.volume ?? 1),
    onend: options.onend,
    onerror: options.onerror,
    controllers: new Set(),
    segmentPromises: new Map()
  })
  playNext()
  return true
}

export function cancelTtsPlayback() {
  playbackGeneration += 1
  queue.splice(0)
  abortJobRequests(activeJob)
  cancelGestureWait?.()
  cancelGestureWait = null
  cancelBrowserSpeech?.()
  cancelBrowserSpeech = null
  cancelActiveAudio?.()
  cancelActiveAudio = null
  if (activeAudio) stopAudioElement(activeAudio)
  activeAudio = null
  revokeObjectUrl()
  if (typeof window !== 'undefined' && window.speechSynthesis) {
    try { window.speechSynthesis.cancel() } catch (e) { /* 忽略 */ }
  }
  activeJob = null
}

async function playNext() {
  if (activeJob || !queue.length) return
  const job = queue.shift()
  const generation = playbackGeneration
  activeJob = job
  try {
    await playJob(job, generation)
  } catch (error) {
    if (generation !== playbackGeneration || activeJob !== job) return
    fallbackToBrowser(job, generation)
  }
}

async function playJob(job, generation) {
  let firstBlob
  try {
    const timeoutMs = job.scene === 'profile_onboarding'
      ? PROFILE_GUIDE_TIMEOUT_MS
      : FIRST_SEGMENT_TIMEOUT_MS
    firstBlob = await loadAudio(job, 0, generation, timeoutMs)
  } catch (error) {
    if (generation !== playbackGeneration || activeJob !== job) return
    // 首段等待超过阈值时，整段切换到浏览器语音；迟到的在线音频会被取消。
    fallbackToBrowser(job, generation)
    return
  }
  if (generation !== playbackGeneration || activeJob !== job) return

  prefetchRemaining(job, generation)
  for (let index = 0; index < job.segments.length; index += 1) {
    if (generation !== playbackGeneration || activeJob !== job) return
    let blob = index === 0 ? firstBlob : null
    if (index > 0) {
      const result = await job.segmentPromises.get(index)
      blob = result?.blob || null
    }

    if (generation !== playbackGeneration || activeJob !== job) return
    if (!blob) {
      await speakBrowserText(job.segments[index])
      continue
    }
    try {
      await playBlobWithAutoplayRetry(blob, job, generation)
    } catch (error) {
      if (generation !== playbackGeneration || activeJob !== job) return
      // 后续某一句在线合成失败，只回退这一句，保持后面的朗读队列。
      await speakBrowserText(job.segments[index])
    }
  }
  finishJob(job, generation, false)
}

async function playBlobWithAutoplayRetry(blob, job, generation) {
  try {
    await playBlob(blob, job, generation)
  } catch (error) {
    if (job.scene !== 'profile_onboarding' || !isAutoplayBlocked(error)) throw error
    // 引导页通常在弹窗打开后延迟朗读，浏览器可能尚未获得用户播放授权。
    // 等待用户第一次点击、触摸或按键后重播同一份缓存音频，避免直接改用浏览器 TTS。
    await waitForUserGesture(PROFILE_AUTOPLAY_RETRY_TIMEOUT_MS, generation, job)
    await playBlob(blob, job, generation)
  }
}

function isAutoplayBlocked(error) {
  return error?.name === 'NotAllowedError'
    || /not.?allowed|user.?gesture|autoplay/i.test(String(error?.message || ''))
}

function waitForUserGesture(timeoutMs, generation, job) {
  if (typeof window === 'undefined') return Promise.reject(new Error('当前环境不支持等待用户操作'))
  return new Promise((resolve, reject) => {
    const events = ['pointerdown', 'touchstart', 'keydown', 'click']
    let timer = null
    let settled = false
    const cleanup = () => {
      events.forEach(event => window.removeEventListener(event, onGesture, true))
      if (timer) clearTimeout(timer)
      if (cancelGestureWait === cancel) cancelGestureWait = null
    }
    const finish = callback => {
      if (settled) return
      settled = true
      cleanup()
      callback()
    }
    const onGesture = () => {
      if (generation !== playbackGeneration || activeJob !== job) {
        finish(() => reject(new DOMException('语音任务已取消', 'AbortError')))
        return
      }
      finish(resolve)
    }
    const cancel = () => finish(() => reject(createAbortError()))
    cancelGestureWait = cancel
    events.forEach(event => window.addEventListener(event, onGesture, true))
    timer = setTimeout(() => finish(() => reject(new Error('等待语音播放授权超时'))), timeoutMs)
  })
}

function prefetchRemaining(job, generation) {
  for (let index = 1; index < job.segments.length; index += 1) {
    const promise = loadAudio(job, index, generation)
      .then(blob => ({ blob }))
      .catch(error => ({ error }))
    job.segmentPromises.set(index, promise)
  }
}

async function loadAudio(job, index, generation, timeoutMs = 0) {
  const text = job.segments[index]
  const key = cacheKey(text, job)
  const cached = readCache(key)
  if (cached) return cached

  if (generation !== playbackGeneration || activeJob !== job) {
    throw new DOMException('语音任务已取消', 'AbortError')
  }

  const controller = typeof AbortController === 'function' ? new AbortController() : null
  if (controller) job.controllers.add(controller)
  let timer = null
  try {
    const request = fetch('/api/voice/tts', {
      method: 'POST',
      headers: requestHeaders(),
      body: JSON.stringify({
        text,
        stage: job.stage,
        rate: job.rate,
        pitch: job.pitch,
        volume: job.volume,
        scene: job.scene
      }),
      signal: controller?.signal
    })
    const response = timeoutMs > 0
      ? await Promise.race([
          request,
          new Promise((resolve, reject) => {
            timer = setTimeout(() => {
              try { controller?.abort() } catch (e) { /* 忽略 */ }
              const timeout = new Error('首段在线语音等待超时')
              timeout.name = 'TimeoutError'
              reject(timeout)
            }, timeoutMs)
          })
        ])
      : await request

    if (!response.ok || !String(response.headers.get('content-type') || '').startsWith('audio/')) {
      throw new Error('Online TTS unavailable')
    }
    const blob = await response.blob()
    if (!blob.size) throw new Error('Online TTS returned empty audio')
    writeCache(key, blob)
    return blob
  } finally {
    if (timer) clearTimeout(timer)
    if (controller) job.controllers.delete(controller)
  }
}

function playBlob(blob, job, generation) {
  return new Promise((resolve, reject) => {
    if (generation !== playbackGeneration || activeJob !== job) {
      reject(new DOMException('语音任务已取消', 'AbortError'))
      return
    }
    revokeObjectUrl()
    activeObjectUrl = URL.createObjectURL(blob)
    const audio = new Audio(activeObjectUrl)
    activeAudio = audio
    audio.volume = Math.max(0, Math.min(1, job.volume))
    let settled = false
    const settle = (error = null) => {
      if (settled) return
      settled = true
      if (cancelActiveAudio === cancel) cancelActiveAudio = null
      cleanupRemoteAudio()
      if (error) reject(error)
      else resolve()
    }
    const cancel = () => {
      stopAudioElement(audio)
      settle(createAbortError())
    }
    cancelActiveAudio = cancel
    audio.onended = () => settle()
    audio.onerror = () => settle(new Error('在线音频播放失败'))
    audio.play().catch(error => settle(error))
  })
}

function fallbackToBrowser(job, generation) {
  if (generation !== playbackGeneration || activeJob !== job) return
  abortJobRequests(job)
  cleanupRemoteAudio()
  speakBrowserText(job.text)
    .then(() => finishJob(job, generation, false))
}

function speakBrowserText(text) {
  if (typeof window === 'undefined' || !window.speechSynthesis || !window.SpeechSynthesisUtterance) {
    return Promise.resolve()
  }
  return new Promise(resolve => {
    let settled = false
    let utterance = null
    const finish = () => {
      if (settled) return
      settled = true
      if (cancelBrowserSpeech === cancel) cancelBrowserSpeech = null
      if (utterance) {
        utterance.onend = null
        utterance.onerror = null
      }
      resolve()
    }
    const cancel = () => {
      finish()
    }
    try {
      utterance = new window.SpeechSynthesisUtterance(text)
      utterance.lang = 'zh-CN'
      utterance.rate = activeJob?.rate ?? 1
      utterance.pitch = activeJob?.pitch ?? 1
      utterance.volume = activeJob?.volume ?? 1
      utterance.onend = finish
      utterance.onerror = finish
      cancelBrowserSpeech = cancel
      window.speechSynthesis.speak(utterance)
    } catch (e) {
      finish()
    }
  })
}

function finishJob(job, generation, failed) {
  if (generation !== playbackGeneration || activeJob !== job) return
  cleanupRemoteAudio()
  abortJobRequests(job)
  activeJob = null
  try {
    try {
      if (failed) job.onerror?.()
      else job.onend?.()
    } catch (e) { /* 页面回调异常不能阻断后续语音任务 */ }
  } finally {
    playNext()
  }
}

function abortJobRequests(job) {
  if (!job?.controllers) return
  for (const controller of job.controllers) {
    try { controller.abort() } catch (e) { /* 忽略 */ }
  }
  job.controllers.clear()
}

function cleanupRemoteAudio() {
  if (activeAudio) {
    activeAudio.onended = null
    activeAudio.onerror = null
  }
  activeAudio = null
  revokeObjectUrl()
}

function stopAudioElement(audio) {
  if (!audio) return
  audio.onended = null
  audio.onerror = null
  try { audio.pause() } catch (e) { /* 语音取消失败不影响页面 */ }
  try { audio.removeAttribute('src') } catch (e) { /* 忽略 */ }
  try { audio.load?.() } catch (e) { /* 忽略 */ }
}

function createAbortError() {
  if (typeof DOMException === 'function') return new DOMException('语音任务已取消', 'AbortError')
  const error = new Error('语音任务已取消')
  error.name = 'AbortError'
  return error
}

function revokeObjectUrl() {
  if (!activeObjectUrl) return
  try { URL.revokeObjectURL(activeObjectUrl) } catch (e) { /* 忽略 */ }
  activeObjectUrl = ''
}

function readCache(key) {
  const entry = audioCache.get(key)
  if (!entry) return null
  if (entry.expiresAt <= Date.now()) {
    audioCache.delete(key)
    return null
  }
  audioCache.delete(key)
  audioCache.set(key, entry)
  return entry.blob
}

function writeCache(key, blob) {
  audioCache.delete(key)
  audioCache.set(key, { blob, expiresAt: Date.now() + AUDIO_CACHE_TTL_MS })
  while (audioCache.size > AUDIO_CACHE_MAX) audioCache.delete(audioCache.keys().next().value)
}

function cacheKey(text, job) {
  return JSON.stringify([text, job.stage, job.rate, job.pitch, job.volume, job.scene])
}

function splitSpeechText(text) {
  const normalized = String(text || '')
    .replace(/```[\s\S]*?```/g, '代码略。')
    .replace(/<[^>]*>/g, '')
    .replace(/[#*`>\[\]()_~-]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
  if (!normalized) return []
  if (normalized.length <= 120) return [normalized]

  const sentences = normalized.match(/[^。！？!?；;，,]+[。！？!?；;，,]?/g) || [normalized]
  const segments = []
  let current = ''
  const firstTarget = 50
  const normalTarget = 80

  const flush = () => {
    if (current.trim()) segments.push(current.trim())
    current = ''
  }
  for (const sentence of sentences) {
    if (!sentence) continue
    if (sentence.length > 120) {
      flush()
      for (let start = 0; start < sentence.length; start += 120) {
        segments.push(sentence.slice(start, start + 120))
      }
      continue
    }
    current += sentence
    const target = segments.length === 0 ? firstTarget : normalTarget
    if (current.length >= target) flush()
  }
  flush()
  return segments.length ? segments : [normalized]
}

function requestHeaders() {
  const headers = { 'Content-Type': 'application/json;charset=utf-8' }
  try {
    const user = JSON.parse(sessionStorage.getItem('k12_user') || '{}')
    if (user.token) headers.Authorization = `Bearer ${user.token}`
  } catch (e) { /* 保持匿名请求 */ }
  return headers
}

function currentStage() {
  try {
    const user = JSON.parse(sessionStorage.getItem('k12_user') || '{}')
    const stage = Number(user.stage)
    return [1, 2, 3, 4].includes(stage) ? stage : null
  } catch (e) {
    return null
  }
}

// 统一处理浏览器切页、刷新、关闭标签页等场景，避免语音脱离当前页面继续播放。
if (typeof window !== 'undefined') {
  const stopWhenPageLeaves = () => cancelTtsPlayback()
  window.addEventListener('pagehide', stopWhenPageLeaves)
  window.addEventListener('beforeunload', stopWhenPageLeaves)
  window.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden') stopWhenPageLeaves()
  })
}
