// 实时推送客户端（uni-app 端）：与电脑网页共用后端 /ws/push 通道
// 支持：JWT 鉴权、25s 心跳、断线 5s 自动重连、按 seq 补发断线期间漏收的消息、本地持久化消息记录
import { reactive } from 'vue'
import { apiBase, isLocal } from './config'

const ITEMS_KEY = 'ct_uni_push_items'
const SEQ_KEY = 'ct_uni_push_seq'

function loadItems() {
  try { return JSON.parse(uni.getStorageSync(ITEMS_KEY) || '[]') } catch (e) { return [] }
}
function loadSeq() {
  try { return Number(uni.getStorageSync(SEQ_KEY) || 0) } catch (e) { return 0 }
}

export const pushState = reactive({
  connected: false,
  unread: 0,
  items: loadItems(),
  lastSeq: loadSeq()
})

let task = null
let hbTimer = null
let reTimer = null
let stopped = true

function saveItems() {
  try {
    uni.setStorageSync(ITEMS_KEY, JSON.stringify(pushState.items.slice(0, 50)))
    uni.setStorageSync(SEQ_KEY, String(pushState.lastSeq || 0))
  } catch (e) { /* ignore */ }
}

function wsUrl() {
  const base = apiBase().replace(/^http:/, 'ws:').replace(/^https:/, 'wss:').replace(/\/+$/, '')
  const t = uni.getStorageSync('ct_m_token') || ''
  return `${base}/ws/push?token=${encodeURIComponent(t)}&since=${pushState.lastSeq || 0}`
}

export function startPush() {
  stopped = false
  if (isLocal()) { closeTask(); pushState.connected = false; return }
  const token = uni.getStorageSync('ct_m_token')
  if (!token) return
  if (task) return
  try {
    task = uni.connectSocket({
      url: wsUrl(),
      complete: () => {}
    })
  } catch (e) { task = null; scheduleReconnect(); return }

  task.onOpen(() => {
    pushState.connected = true
    clearInterval(hbTimer)
    hbTimer = setInterval(() => {
      if (task) { try { task.send({ data: 'ping' }) } catch (e) { /* ignore */ } }
    }, 25000)
  })
  task.onMessage((res) => {
    const txt = res.data
    if (!txt || txt === 'pong') return
    let msg
    try { msg = JSON.parse(txt) } catch (e) { return }
    handlePushMessage(msg)
  })
  task.onClose(() => {
    task = null
    pushState.connected = false
    clearInterval(hbTimer)
    scheduleReconnect()
  })
  task.onError(() => {
    try { task && task.close({}) } catch (e) { /* ignore */ }
  })
}

function closeTask() {
  clearTimeout(reTimer)
  clearInterval(hbTimer)
  if (task) {
    const old = task
    task = null
    try { old.close({}) } catch (e) { /* ignore */ }
  }
}

function scheduleReconnect() {
  if (stopped || isLocal()) return
  clearTimeout(reTimer)
  reTimer = setTimeout(() => {
    task = null
    startPush()
  }, 5000)
}

export function stopPush() {
  stopped = true
  closeTask()
  pushState.connected = false
}

export function markMessagesRead() {
  pushState.unread = 0
}

export function clearMessages() {
  pushState.items = []
  pushState.unread = 0
  saveItems()
}

function addItem(item) {
  pushState.items.unshift(Object.assign({ key: Date.now() + '_' + Math.random().toString(36).slice(2, 6) }, item))
  if (pushState.items.length > 50) pushState.items.length = 50
  pushState.unread++
  saveItems()
}

function handlePushMessage(msg) {
  if (msg.seq && msg.seq > pushState.lastSeq) {
    pushState.lastSeq = msg.seq
    saveItems()
  }
  uni.$emit('ct_push', msg)
  const d = msg.data || {}
  const time = msg.time || ''
  if (msg.type === 'observation.audited') {
    const ok = !!d.approved
    addItem({
      type: 'audit',
      title: ok ? '观测审核通过' : '观测审核未通过',
      desc: `${d.speciesName || '观测记录'} ${ok ? '审核通过，获得积分 +' + (d.points || 0) : '未通过：' + (d.remark || '')}`,
      time,
      route: '/pages/my-obs/my-obs'
    })
    uni.showModal({
      title: ok ? '审核结果通知 · 已通过' : '审核结果通知 · 未通过',
      content: `${d.speciesName || '你的观测'} ${ok ? `审核通过！\n积分 +${d.points || 0}` : `\n原因：${d.remark || '请补充更清晰的照片后重试'}`}`,
      showCancel: false,
      confirmText: '知道了',
      confirmColor: '#1f7a5a'
    })
  } else if (msg.type === 'notice.created') {
    addItem({
      type: 'notice',
      title: '新公告发布',
      desc: d.title || '',
      time,
      route: '/pages/notices/notices'
    })
    uni.showModal({
      title: '新公告通知',
      content: d.title || '',
      confirmText: '查看',
      cancelText: '稍后',
      confirmColor: '#1f7a5a',
      success: (r) => {
        if (r.confirm) uni.navigateTo({ url: '/pages/notices/notices' })
      }
    })
  } else if (msg.type === 'observation.created') {
    addItem({
      type: 'obs',
      title: '新观测上报提醒',
      desc: `${d.userNickname || '观测员'} 上报了 ${d.name || '新物种观测'}，请及时审核`,
      time,
      route: '/pages/my-obs/my-obs'
    })
  }
}
