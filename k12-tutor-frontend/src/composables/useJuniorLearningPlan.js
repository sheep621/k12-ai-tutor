import { confirmResourcePlan, generateResource, generateResourcePlan, listResources } from '@/api/resource'
import { updatePathProgress } from '@/api/path'

const PLAN_VERSION = 2
function storageKey(userStore) {
  return `k12_junior_learning_plan_v${PLAN_VERSION}_${userStore.userId || 'guest'}_${userStore.currentSubject || 'subject'}`
}

function normalizeNodeId(node, index) {
  return String(node.nodeId ?? node.id ?? `${index + 1}`)
}

function topicOf(node) {
  return node.knowledgePoint || node.topic || node.title || '当前知识点'
}

function isProgrammingTopic(subject, topic = '') {
  const text = `${subject || ''} ${topic || ''}`.toLowerCase()
  return /信息|计算机|编程|python|代码|算法|程序|javascript|java/.test(text)
}

function extractGeneratedResources(payload) {
  if (!payload) return []
  if (Array.isArray(payload)) return payload
  if (Array.isArray(payload.resources)) return payload.resources
  if (Array.isArray(payload.generatedResources)) return payload.generatedResources
  if (Array.isArray(payload.items)) return payload.items.filter(item => item.resourceId)
  if (payload.resourceId) return [payload]
  return []
}

function pickResourceForStep(resources, step) {
  if (!resources?.length) return null
  const resourceId = step.resourceId && String(step.resourceId)
  if (resourceId) {
    const hit = resources.find(item => String(item.resourceId) === resourceId)
    if (hit) return hit
  }

  const topic = String(step.topic || step.title || '').toLowerCase()
  return resources.find(item => {
    const text = `${item.topic || ''} ${item.title || ''}`.toLowerCase()
    return topic && (text.includes(topic) || topic.includes(String(item.topic || '').toLowerCase()))
  }) || resources[0]
}

function isStage2MediaResource(resource) {
  return resource?.type === 'video'
}

function existingStepsFollowNodeOrder(existing, nodes) {
  const expected = nodes
    .map((node, index) => ({
      nodeId: normalizeNodeId(node, index),
      seq: Number(node.seq ?? index + 1),
      index
    }))
    .sort((a, b) => a.seq - b.seq || a.index - b.index)
    .map(item => String(item.nodeId))
  const actual = (existing?.steps || []).map(step => String(step.nodeId))
  return expected.length === actual.length && expected.every((nodeId, index) => nodeId === actual[index])
}

function normalizeSequentialSteps(steps = []) {
  let canContinue = true
  return steps.map(step => {
    const normalized = { ...step }
    const resourceDone = Boolean(normalized.resourceDone || normalized.practiceDone || normalized.status === 'practice' || normalized.status === 'done')
    const practiceDone = Boolean(normalized.practiceDone || normalized.status === 'done')

    if (!canContinue) {
      normalized.resourceDone = false
      normalized.practiceDone = false
      normalized.status = 'resource'
      return normalized
    }

    normalized.resourceDone = resourceDone
    normalized.practiceDone = practiceDone
    normalized.status = practiceDone ? 'done' : resourceDone ? 'practice' : 'resource'
    canContinue = practiceDone
    return normalized
  })
}

export function getJuniorLearningPlan(userStore) {
  try {
    return JSON.parse(localStorage.getItem(storageKey(userStore)) || 'null')
  } catch {
    return null
  }
}

export function saveJuniorLearningPlan(userStore, plan) {
  localStorage.setItem(storageKey(userStore), JSON.stringify({
    ...plan,
    version: PLAN_VERSION,
    updatedAt: new Date().toISOString()
  }))
}

export function getActiveJuniorStep(plan) {
  return (plan?.steps || []).find(step => step.status !== 'done') || null
}

export function getPracticeRouteForStep(step) {
  if (!step) return { path: '/path' }
  if (step.practiceType === 'code') {
    return {
      path: '/codelab',
      query: { topic: step.topic || step.title, planStep: step.stepId }
    }
  }
  return {
    path: '/quiz',
    query: { topic: step.topic || step.title, auto: 1, planStep: step.stepId }
  }
}

export function getResourceRouteForStep(step) {
  if (!step?.resourceId) {
    return { path: '/resources', query: { topic: step?.topic || step?.title || '' } }
  }
  return {
    path: `/resource/${step.resourceId}`,
    query: { planStep: step.stepId, juniorPlan: 1 }
  }
}

export function sortResourcesByJuniorPlan(resources, plan) {
  const steps = plan?.steps || []
  if (!steps.length) return resources || []
  const priorityMap = new Map(steps.map(step => [String(step.resourceId), step.priority]))
  return [...(resources || [])].sort((a, b) => {
    const ap = priorityMap.get(String(a.resourceId)) ?? 999
    const bp = priorityMap.get(String(b.resourceId)) ?? 999
    if (ap !== bp) return ap - bp
    return String(b.createdAt || '').localeCompare(String(a.createdAt || ''))
  })
}

export async function ensureJuniorResourcePlan(path, userStore, options = {}) {
  const nodes = path?.nodes || []
  if (!nodes.length) return null

const existing = getJuniorLearningPlan(userStore)
  const pathId = String(path.pathId || path.id || path.goal || '')
  const existingMatchesStage2Media = userStore.stage !== 2 ||
    existing?.steps?.every(step => step.resourceType === 'video')
  const existingMatchesNodeOrder = userStore.stage !== 2 || existingStepsFollowNodeOrder(existing, nodes)
  if (!options.force && existing?.pathId === pathId && existing?.steps?.length && existingMatchesStage2Media && existingMatchesNodeOrder) {
    const normalized = {
      ...existing,
      steps: normalizeSequentialSteps(existing.steps)
    }
    saveJuniorLearningPlan(userStore, normalized)
    return normalized
  }

  const orderedNodes = nodes
    .map((node, index) => ({ node, index }))
    .sort((a, b) => {
      const as = Number(a.node.seq ?? a.index + 1)
      const bs = Number(b.node.seq ?? b.index + 1)
      return as - bs || a.index - b.index
    })

  const generatedResources = []
  try {
    const plan = await generateResourcePlan({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject,
      pathId,
      goal: path.goal,
      nodes: nodes.map((node, index) => ({
        nodeId: normalizeNodeId(node, index),
        title: node.title,
        topic: topicOf(node),
        status: node.status
      })),
      auto: true,
      source: 'junior-path-auto'
    })
    if (plan?.planId && plan.status !== 'CONFIRMED') {
      generatedResources.push(...extractGeneratedResources(await confirmResourcePlan(plan.planId)))
    }
    generatedResources.push(...extractGeneratedResources(plan))
  } catch {
    // 后端未实现资源策划接口时，降级为逐节点生成轻量讲解资源。
  }

  for (const { node } of orderedNodes) {
    const topic = topicOf(node)
    const alreadyGenerated = generatedResources.some(item => {
      if (userStore.stage === 2 && !isStage2MediaResource(item)) return false
      const text = `${item.topic || ''} ${item.title || ''}`
      const itemTopic = item.topic || ''
      return text.includes(topic) || (itemTopic && topic.includes(itemTopic))
    })
    if (alreadyGenerated) continue
    try {
      generatedResources.push(await generateResource({
        userId: userStore.userId,
        stage: userStore.stage,
        subject: userStore.currentSubject,
        type: userStore.stage === 2 ? 'video' : 'doc',
        topic
      }))
    } catch {
      // 单个节点资源生成失败不阻塞整体规划，页面会回退到资源中心。
    }
  }

  let allResources = []
  try {
    allResources = await listResources({
      userId: userStore.userId,
      stage: userStore.stage,
      subject: userStore.currentSubject
    }) || []
  } catch {
    allResources = []
  }

  const resourcePool = [...generatedResources.filter(Boolean), ...allResources]
    .filter(item => {
      if (!item) return false
      if (userStore.stage === 2) return isStage2MediaResource(item)
      return !['quiz', 'code'].includes(item.type)
    })

  const oldStepMap = new Map((existing?.steps || []).map(step => [String(step.nodeId), step]))
  const steps = normalizeSequentialSteps(orderedNodes.map(({ node, index }, priorityIndex) => {
    const nodeId = normalizeNodeId(node, index)
    const old = oldStepMap.get(nodeId) || {}
    const base = {
      stepId: `${pathId || 'path'}-${nodeId}`,
      nodeId,
      priority: priorityIndex + 1,
      title: node.title || `第 ${priorityIndex + 1} 步`,
      topic: topicOf(node),
      pathStatus: node.status || 'pending',
      practiceType: isProgrammingTopic(userStore.currentSubject, topicOf(node)) ? 'code' : 'quiz',
      resourceDone: Boolean(old.resourceDone || node.status === 'done'),
      practiceDone: Boolean(old.practiceDone || node.status === 'done')
    }
    const resource = pickResourceForStep(resourcePool, { ...base, resourceId: old.resourceId })
    const canReuseOldResource = userStore.stage !== 2 || old.resourceType === 'video'
    return {
      ...base,
      resourceId: resource?.resourceId || (canReuseOldResource ? old.resourceId : '') || '',
      resourceTitle: resource?.title || (canReuseOldResource ? old.resourceTitle : '') || `${base.topic}${userStore.stage === 2 ? '教学视频' : '讲解资源'}`,
      resourceType: resource?.type || (canReuseOldResource ? old.resourceType : '') || (userStore.stage === 2 ? 'video' : 'doc'),
      status: node.status === 'done' || base.practiceDone ? 'done' : base.resourceDone ? 'practice' : 'resource'
    }
  }))

  const plan = {
    pathId,
    goal: path.goal || `${userStore.currentSubject}学习路径`,
    subject: userStore.currentSubject,
    steps
  }
  saveJuniorLearningPlan(userStore, plan)
  return plan
}

export async function markJuniorResourceLearned(userStore, stepId) {
  const plan = getJuniorLearningPlan(userStore)
  if (!plan?.steps?.length) return null
  const stepIndex = plan.steps.findIndex(item => item.stepId === stepId)
  const step = plan.steps[stepIndex]
  if (!step) return null
  if (!canStartJuniorStep(plan, stepIndex)) return null
  step.resourceDone = true
  if (step.status !== 'done') step.status = 'practice'
  saveJuniorLearningPlan(userStore, plan)
  return step
}

export async function markJuniorPracticeDone(userStore, stepId) {
  const plan = getJuniorLearningPlan(userStore)
  if (!plan?.steps?.length) return null
  const stepIndex = plan.steps.findIndex(item => item.stepId === stepId)
  const step = plan.steps[stepIndex]
  if (!step) return null
  if (!canStartJuniorStep(plan, stepIndex) || !step.resourceDone) return null

  try {
    if (/^\d+$/.test(String(step.nodeId))) {
      await updatePathProgress({ userId: userStore.userId, nodeId: step.nodeId, status: 'done' })
    }
  } catch {
    return null
  }

  step.resourceDone = true
  step.practiceDone = true
  step.status = 'done'
  const normalizedPlan = {
    ...plan,
    steps: normalizeSequentialSteps(plan.steps)
  }
  saveJuniorLearningPlan(userStore, normalizedPlan)
  return normalizedPlan.steps[stepIndex]
}

function canStartJuniorStep(plan, stepIndex) {
  if (stepIndex < 0) return false
  return (plan.steps || []).slice(0, stepIndex).every(step => step.practiceDone || step.status === 'done')
}
