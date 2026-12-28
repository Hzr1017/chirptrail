// 接口层：统一封装 uni.request（联网模式）与本地适配器（离线模式），响应结构与后端 { code, msg, data } 一致
import { apiBase, isLocal } from './config'
import { localAdapter } from './local/adapter'
import { pathToDataUrl } from './image'

export function getToken() {
  try { return uni.getStorageSync('ct_m_token') || '' } catch (e) { return '' }
}

function toLogin() {
  try { uni.removeStorageSync('ct_m_token'); uni.removeStorageSync('ct_m_user') } catch (e) { /* ignore */ }
  try { localStorage.removeItem('ct_m_token'); localStorage.removeItem('ct_m_user') } catch (e) { /* ignore */ }
  const stack = getCurrentPages()
  const cur = stack && stack.length ? stack[stack.length - 1].route : ''
  if (cur !== 'pages/login/login') uni.reLaunch({ url: '/pages/login/login' })
}

function toast(title) {
  uni.showToast({ title: String(title || '请求失败'), icon: 'none', duration: 1800 })
}

function processBody(body, opts, resolve, reject) {
  if (body && typeof body === 'object' && 'code' in body) {
    if (body.code === 200) return resolve(body)
    if (body.code === 401) toLogin()
    if (!(opts && opts.silent)) toast(body.msg || '请求失败')
    return reject(body)
  }
  return resolve(body)
}

function qs(params) {
  if (!params) return ''
  const arr = []
  Object.keys(params).forEach((k) => {
    const v = params[k]
    if (v === undefined || v === null) return
    arr.push(encodeURIComponent(k) + '=' + encodeURIComponent(v))
  })
  return arr.length ? '?' + arr.join('&') : ''
}

// 离线模式：交给本地适配器（种子数据 + IndexedDB/本地存储 + 规则兜底 AI）
function localRequest(method, url, opts) {
  return new Promise((resolve, reject) => {
    const cfg = {
      method,
      url,
      params: (opts && opts.params) || {},
      data: (opts && opts.data !== undefined) ? opts.data : null,
      headers: (opts && opts.headers) || {},
      silent: !!(opts && opts.silent)
    }
    localAdapter(cfg).then((resp) => {
      const body = resp && resp.data !== undefined ? resp.data : resp
      processBody(body, opts, resolve, reject)
    }).catch((e) => {
      const body = { code: 500, msg: '本机处理出错：' + ((e && e.message) || e) }
      if (!(opts && opts.silent)) toast(body.msg)
      reject(body)
    })
  })
}

// 联网模式：uni.request 调用后端 REST 接口
function onlineRequest(method, url, opts) {
  return new Promise((resolve, reject) => {
    const header = Object.assign({ 'Content-Type': 'application/json' }, (opts && opts.headers) || {})
    const t = getToken()
    if (t) header.Authorization = 'Bearer ' + t
    const upper = String(method || 'get').toUpperCase()
    let full = apiBase() + url
    let data
    if (upper === 'GET' || upper === 'DELETE') {
      full += qs(opts && opts.params)
    } else {
      data = (opts && opts.data !== undefined) ? opts.data : {}
    }
    uni.request({
      url: full,
      method: upper,
      data,
      header,
      timeout: (opts && opts.timeout) || 120000,
      success: (res) => {
        const st = res.statusCode
        let body = res.data
        if (typeof body === 'string') { try { body = JSON.parse(body) } catch (e) { /* keep string */ } }
        if (st === 401) {
          toLogin()
          if (!(opts && opts.silent)) toast((body && body.msg) || '请先登录')
          return reject(body || { code: 401, msg: '请先登录' })
        }
        if (st >= 400 && !(body && typeof body === 'object' && 'code' in body)) {
          const msg = st === 413 ? '图片过大' : st === 404 ? '接口不存在' : '网络异常（' + st + '）'
          if (!(opts && opts.silent)) toast(msg)
          return reject({ code: st, msg })
        }
        processBody(body, opts, resolve, reject)
      },
      fail: (err) => {
        const msg = '网络异常，请检查服务器地址与后端是否已启动'
        if (!(opts && opts.silent)) toast(msg)
        reject({ code: 500, msg, err })
      }
    })
  })
}

function request(method, url, opts) {
  if (isLocal()) return localRequest(method, url, opts)
  return onlineRequest(method, url, opts)
}

// 上传图片：离线模式走本地适配器（dataURL 入库），联网模式走 uni.uploadFile
export function uploadImage(filePath) {
  if (isLocal()) {
    return pathToDataUrl(filePath).then((dataUrl) => {
      const name = 'photo_' + Date.now() + '.jpg'
      return http.post('/api/file/upload', { dataUrl, name, size: 0 }, { silent: true }).then((r) => r.data)
    })
  }
  return new Promise((resolve, reject) => {
    const header = {}
    const t = getToken()
    if (t) header.Authorization = 'Bearer ' + t
    uni.uploadFile({
      url: apiBase() + '/api/file/upload',
      filePath,
      name: 'file',
      header,
      success: (res) => {
        let body = res.data
        if (typeof body === 'string') { try { body = JSON.parse(body) } catch (e) { /* keep */ } }
        if (body && body.code === 200) return resolve(body.data)
        if (body && body.code === 401) toLogin()
        reject(body || { code: res.statusCode || 500, msg: '图片上传失败' })
      },
      fail: () => reject({ code: 500, msg: '图片上传失败，请检查网络' })
    })
  })
}

const http = {
  get(url, opts) { return request('get', url, opts) },
  post(url, data, opts) { return request('post', url, Object.assign({}, opts, { data })) },
  put(url, data, opts) { return request('put', url, Object.assign({}, opts, { data })) },
  delete(url, opts) { return request('delete', url, opts) }
}

export default http
