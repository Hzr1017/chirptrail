// 扫码互联：支持两类二维码（连接电脑服务器 / 手机授权电脑网页端登录），并支持手动粘贴地址兜底
import http from './http'
import { setApiBase, setLocal } from './config'

export function normalizeServerUrl(raw) {
  let u = String(raw || '').trim().replace(/\/+$/, '')
  if (!u) return ''
  if (!/^https?:\/\//i.test(u)) u = 'http://' + u
  return u
}

export function parseQrContent(text) {
  const s = String(text || '').trim()
  if (!s) return { kind: 'unknown' }
  try {
    const o = JSON.parse(s)
    if (o && o.t === 'connect' && o.url) return { kind: 'connect', url: normalizeServerUrl(o.url) }
    if (o && o.t === 'login' && o.ticket) return { kind: 'login', ticket: String(o.ticket) }
  } catch (e) { /* 非 JSON 则尝试按纯 URL 处理 */ }
  if (/^https?:\/\//i.test(s)) return { kind: 'connect', url: normalizeServerUrl(s) }
  return { kind: 'unknown' }
}

export function connectServer(rawUrl) {
  const url = normalizeServerUrl(rawUrl)
  if (!url) return Promise.resolve(false)
  setApiBase(url)
  setLocal(false)
  return http.get('/api/public/config', { silent: true, timeout: 10000 }).then((r) => {
    uni.$emit('ct_server_changed', url)
    uni.showModal({
      title: '已连接电脑后端',
      content: `服务器地址：${url}\n已自动切换到联网模式，可以直接登录。`,
      showCancel: false,
      confirmColor: '#1f7a5a'
    })
    return true
  }).catch(() => {
    uni.$emit('ct_server_changed', url)
    uni.showModal({
      title: '已保存地址，但暂时无法连通',
      content: `地址：${url}\n请确认手机与电脑连接同一 Wi-Fi、电脑后端已启动。若校园网有隔离，可插数据线使用 adb reverse 直连 http://127.0.0.1:8080。`,
      showCancel: false,
      confirmColor: '#1f7a5a'
    })
    return false
  })
}

export function authorizePcLogin(ticket) {
  let token = ''
  try { token = uni.getStorageSync('ct_m_token') || '' } catch (e) { /* ignore */ }
  if (!token) {
    uni.showModal({
      title: '请先登录手机 App',
      content: '扫码授权电脑登录需要先在本手机上登录账号。请先登录手机端后再扫电脑上的登录二维码。',
      showCancel: false,
      confirmColor: '#1f7a5a'
    })
    return
  }
  let nickname = '当前账号'
  try { const u = JSON.parse(uni.getStorageSync('ct_m_user') || 'null'); if (u && u.nickname) nickname = u.nickname } catch (e) { /* ignore */ }
  http.post('/api/auth/qr/scan', { ticket }, { silent: true }).catch(() => {})
  uni.showModal({
    title: '确认登录电脑网页端',
    content: `确认以「${nickname}」身份登录当前电脑上的虫鸣鸟迹网页端吗？`,
    confirmText: '确认登录',
    cancelText: '取消',
    confirmColor: '#1f7a5a',
    success: (r) => {
      if (!r.confirm) return
      http.post('/api/auth/qr/confirm', { ticket }, { silent: true }).then(() => {
        uni.showModal({
          title: '授权成功',
          content: '电脑网页端将在 1~2 秒内自动完成登录。',
          showCancel: false,
          confirmColor: '#1f7a5a'
        })
      }).catch((e) => {
        uni.showModal({ title: '授权失败', content: (e && e.msg) || '二维码已过期，请刷新电脑上的二维码后重试', showCancel: false, confirmColor: '#1f7a5a' })
      })
    }
  })
}

export function handleQrText(text) {
  const parsed = parseQrContent(text)
  if (parsed.kind === 'connect') return connectServer(parsed.url)
  if (parsed.kind === 'login') { authorizePcLogin(parsed.ticket); return Promise.resolve(true) }
  uni.showModal({
    title: '无法识别的二维码',
    content: '该二维码不是虫鸣鸟迹的服务器连接码或电脑登录码。也可以直接在下方输入服务器地址。',
    confirmText: '手动输入地址',
    cancelText: '取消',
    confirmColor: '#1f7a5a',
    success: (r) => { if (r.confirm) inputServerManually() }
  })
  return Promise.resolve(false)
}

export function inputServerManually() {
  uni.showModal({
    title: '输入电脑服务器地址',
    editable: true,
    placeholderText: '如 http://10.121.193.115:8080',
    content: '',
    confirmColor: '#1f7a5a',
    success: (res) => {
      if (res.confirm && res.content && res.content.trim()) connectServer(res.content)
    }
  })
}

export function scanOrConnect() {
  uni.showActionSheet({
    itemList: ['摄像头扫一扫', '手动输入 / 粘贴电脑地址'],
    success: (res) => {
      if (res.tapIndex === 0) {
        uni.scanCode({
          onlyFromCamera: false,
          success: (r) => handleQrText(r.result),
          fail: (err) => {
            const msg = (err && err.errMsg) || ''
            if (!/cancel/i.test(msg)) {
              uni.showModal({
                title: '无法调用摄像头扫码',
                content: '可改为手动输入电脑服务器地址，或检查相机权限是否已开启。',
                confirmText: '手动输入',
                cancelText: '取消',
                confirmColor: '#1f7a5a',
                success: (r) => { if (r.confirm) inputServerManually() }
              })
            }
          }
        })
      } else {
        inputServerManually()
      }
    }
  })
}
