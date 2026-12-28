import axios from 'axios'
import { showToast } from 'vant'
import router from './router'
import { localAdapter } from './local/adapter'

// 移动端接口层：与 PC 端共用同一套 REST 接口，令牌单独保存在 ct_m_token
const IS_LOCAL = import.meta.env.VITE_LOCAL === '1'
const http = IS_LOCAL
  ? axios.create({ baseURL: '', timeout: 300000, adapter: localAdapter })
  : axios.create({ baseURL: '', timeout: 120000 })

export function getToken() { return localStorage.getItem('ct_m_token') || '' }

http.interceptors.request.use((cfg) => {
  const t = getToken()
  if (t) cfg.headers.Authorization = 'Bearer ' + t
  return cfg
})

http.interceptors.response.use(
  (res) => {
    const r = res.data
    if (r && typeof r === 'object' && 'code' in r) {
      if (r.code === 200) return r
      if (r.code === 401) {
        localStorage.removeItem('ct_m_token')
        localStorage.removeItem('ct_m_user')
        if (router.currentRoute.value.path !== '/login') router.replace('/login')
      }
      if (!res.config.silent) showToast(r.msg || '请求失败')
      return Promise.reject(r)
    }
    return r
  },
  (err) => {
    const st = err.response?.status
    const msg = err.response?.data?.msg || (st === 401 ? '请先登录' : st === 413 ? '图片过大' : '网络异常，请稍后重试')
    if (st === 401) {
      localStorage.removeItem('ct_m_token')
      localStorage.removeItem('ct_m_user')
      if (router.currentRoute.value.path !== '/login') router.replace('/login')
    }
    if (!err.config?.silent) showToast(msg)
    return Promise.reject(err.response?.data || { code: st || 500, msg })
  }
)

export default http
