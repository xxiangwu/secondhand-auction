import { reactive } from 'vue'

function readJson(key) {
  try {
    const raw = localStorage.getItem(key)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export const authState = reactive({
  userToken: localStorage.getItem('auction_user_token') || '',
  userInfo: readJson('auction_user_info'),
  adminToken: localStorage.getItem('auction_admin_token') || '',
  adminInfo: readJson('auction_admin_info')
})

export function setUserAuth(token, info) {
  authState.userToken = token || ''
  authState.userInfo = info || null
  if (token) {
    localStorage.setItem('auction_user_token', token)
  } else {
    localStorage.removeItem('auction_user_token')
  }
  if (info) {
    localStorage.setItem('auction_user_info', JSON.stringify(info))
  } else {
    localStorage.removeItem('auction_user_info')
  }
}

export function clearUserAuth() {
  setUserAuth('', null)
}

export function setAdminAuth(token, info) {
  authState.adminToken = token || ''
  authState.adminInfo = info || null
  if (token) {
    localStorage.setItem('auction_admin_token', token)
  } else {
    localStorage.removeItem('auction_admin_token')
  }
  if (info) {
    localStorage.setItem('auction_admin_info', JSON.stringify(info))
  } else {
    localStorage.removeItem('auction_admin_info')
  }
}

export function clearAdminAuth() {
  setAdminAuth('', null)
}

// Toast 通知
export const toastState = reactive({
  items: []
})

let toastSeq = 1
function pushToast(type, message, duration = 3500) {
  const id = toastSeq++
  toastState.items.push({ id, type, message })
  setTimeout(() => {
    const idx = toastState.items.findIndex((t) => t.id === id)
    if (idx !== -1) toastState.items.splice(idx, 1)
  }, duration)
}

export const toast = {
  success: (msg) => pushToast('success', msg),
  error: (msg) => pushToast('error', msg, 4800),
  warn: (msg) => pushToast('warn', msg, 4000),
  info: (msg) => pushToast('info', msg)
}

// 联调抓包日志面板状态
export const debugState = reactive({
  open: false,
  logs: []
})

let logSeq = 1
export function recordApiLog(entry) {
  debugState.logs.unshift({
    id: logSeq++,
    time: new Date().toLocaleTimeString('zh-CN', { hour12: false }),
    ...entry
  })
  if (debugState.logs.length > 50) {
    debugState.logs.length = 50
  }
}

export function clearApiLogs() {
  debugState.logs.splice(0, debugState.logs.length)
}
