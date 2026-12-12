import request from './request'

export const getJuniorState = (params) => request.get('/junior/state', { params })
export const submitJuniorOnboarding = (data) => request.post('/junior/onboarding', data)
export const restartFailedJuniorOnboarding = (data) => request.post('/junior/onboarding/restart', data)
export const regenerateJuniorWorkflow = (data) => request.post('/junior/regenerate', data)
export const generateJuniorResourcePlan = (data) => request.post('/junior/resource-plan', data)
export const confirmJuniorResourcePlan = (data) => request.post('/junior/resource-plan/confirm', data)
export const markJuniorProgress = (data) => request.put('/junior/progress', data)
