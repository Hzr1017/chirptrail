import { h, reactive } from 'vue'
import { ElNotification, ElMessage } from 'element-plus'
import router from '@/router'

/**
 * 电脑端实时推送客户端（与手机端共用 /ws/push 通道）。
 * 支持：JWT 鉴权连接、25s 心跳、断线自动重连、按 seq 补发离线消息。
 */
export const pushState = reactive({
  connected: false,
  unread: 0,
  items: []
})

let ws = null
let curToken = ''
let timer = null
let hbTimer = null
let stopped = true
let manualClose = false

const SEQ_KEY = 'ct_ws_last_seq'

function getLastSeq() {
  try { return Number(localStorage.getItem(SEQ_KEY) || 0) } catch (e) { return 0 }
}
function setLastSeq(v) {
  try { localStorage.setItem(SEQ_KEY, String(v || 0)) } catch (e) { /* ignore */ }
}

function pushItem(item) {
  pushState.items.unshift({ ...item, key: Date.now() + '_' + Math.random().toString(36).slice(2, 6) })
  if (pushState.items.length > 30) pushState.items.length = 30
  pushState.unread++
}

export function markAllRead() { pushState.unread = 0 }
export function clearPushItems() { pushState.items = []; pushState.unread = 0 }

export function stopPush() {
  stopped = true
  manualClose = true
  clearTimeout(timer)
  clearInterval(hbTimer)
  if (ws) {
    try { ws.close() } catch (e) { /* ignore */ }
    ws = null
  }
  pushState.connected = false
}

export function startPush(token) {
  const tk = token || localStorage.getItem('ct_token') || ''
  if (!tk) { stopPush(); return }
  if (ws && curToken === tk && (ws.readyState === 0 || ws.readyState === 1)) return
  stopPush()
  curToken = tk
  stopped = false
  openSocket()
}

function openSocket() {
  if (stopped || !curToken) return
  manualClose = false
  const proto = location.protocol === 'https:' ? 'wss://' : 'ws://'
  const url = `${proto}${location.host}/ws/push?token=${encodeURIComponent(curToken)}&since=${getLastSeq()}`
  try { ws = new WebSocket(url) } catch (e) { scheduleReconnect(); return }

  ws.onopen = () => {
    pushState.connected = true
    clearInterval(hbTimer)
    hbTimer = setInterval(() => {
      if (ws && ws.readyState === 1) { try { ws.send('ping') } catch (e) { /* ignore */ } }
    }, 25000)
  }
  ws.onmessage = (ev) => {
    const txt = ev.data
    if (!txt || txt === 'pong') return
    let msg
    try { msg = JSON.parse(txt) } catch (e) { return }
    if (msg.seq && msg.seq > getLastSeq()) setLastSeq(msg.seq)
    handleEvent(msg)
  }
  ws.onclose = () => {
    pushState.connected = false
    clearInterval(hbTimer)
    if (!manualClose) scheduleReconnect()
  }
  ws.onerror = () => { /* onclose 会触发重连 */ }
}

function scheduleReconnect() {
  if (stopped) return
  clearTimeout(timer)
  timer = setTimeout(() => openSocket(), 4000)
}

function handleEvent(msg) {
  const t = msg.type
  const d = msg.data || {}
  window.dispatchEvent(new CustomEvent('ct-push', { detail: msg }))

  if (t === 'observation.created') {
    const title = `${d.userNickname || '用户'} 新上报：${d.name || '待鉴定物种'}`
    pushItem({ type: t, title: '手机端新上报', desc: title, time: msg.time || '', imageUrl: d.imageUrl || '', route: '/audit' })
    let inst
    inst = ElNotification({
      type: 'success',
      position: 'bottom-right',
      duration: 15000,
      customClass: 'ct-push-notify',
      message: buildNotifyNode(d, title, () => { inst.close(); router.push('/audit') }),
      showClose: true
    })
  } else if (t === 'observation.audited') {
    const ok = d.approved
    pushItem({ type: t, title: '观测审核结果', desc: `${d.speciesName} ${ok ? '已通过' : '未通过'}${ok ? ' 积分+' + (d.points || 0) : ''}`, time: msg.time || '', route: '/mine' })
    ElNotification({
      title: ok ? '观测审核通过' : '观测未通过',
      type: ok ? 'success' : 'warning',
      position: 'bottom-right',
      duration: 10000,
      message: `${d.speciesName}（${d.auditorName || '审核员'}）${ok ? '，积分 +' + (d.points || 0) : '：' + (d.remark || '')}`
    })
  } else if (t === 'notice.created') {
    pushItem({ type: t, title: '公告已实时同步', desc: d.title || '', time: msg.time || '', route: '/notices' })
    ElMessage.success(`公告「${d.title || ''}」已实时推送给在线手机端`)
  }
}

// 构建 VNode 通知卡片（点击直接跳转审核页）
function buildNotifyNode(d, title, onGoAudit) {
  const children = []
  if (d.imageUrl) {
    children.push(h('img', {
      src: d.imageUrl.startsWith('/') ? d.imageUrl : '/' + d.imageUrl,
      style: 'width:52px;height:52px;border-radius:8px;object-fit:cover;flex-shrink:0;background:#eef5f0;'
    }))
  }
  children.push(h('div', null, [
    h('div', { style: 'font-weight:600;font-size:14px;color:#1f7a5a;margin-bottom:4px;' }, title),
    h('div', { style: 'font-size:12px;color:#666;' }, (d.regionName ? `地点：${d.regionName} · ` : '') + '点击此处前往审核 →')
  ]))
  return h('div', {
    style: 'cursor:pointer;display:flex;gap:10px;align-items:center;padding-top:4px;',
    onClick: onGoAudit
  }, children)
}
