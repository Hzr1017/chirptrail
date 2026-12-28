import { reactive } from 'vue'
import { getToken } from './api'

// 轻量全局状态（无需引入 Pinia）：令牌与用户信息持久化在 localStorage
export const store = reactive({
  token: getToken(),
  user: JSON.parse(localStorage.getItem('ct_m_user') || 'null'),
  config: null,
  setAuth(data) {
    this.token = data.token
    this.user = data.user
    localStorage.setItem('ct_m_token', data.token)
    localStorage.setItem('ct_m_user', JSON.stringify(data.user))
  },
  setUser(u) {
    this.user = u
    localStorage.setItem('ct_m_user', JSON.stringify(u))
  },
  logout() {
    this.token = ''
    this.user = null
    localStorage.removeItem('ct_m_token')
    localStorage.removeItem('ct_m_user')
  }
})

export const CATEGORY_COLORS = { 昆虫: '#2f9e6e', 鸟类: '#3b82c4', 植物: '#7aa93c', 两栖爬行: '#c98a2b', 真菌: '#9a6fb0' }
export const CATEGORIES = ['昆虫', '鸟类', '植物', '两栖爬行', '真菌']
export const STATUS_CN = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
export const RISK_CN = { 高: '高风险', 中: '中风险', 低: '低风险' }

export function imgUrl(u) {
  if (!u) return ''
  if (/^https?:\/\//.test(u) || u.startsWith('/') || u.startsWith('data:') || u.startsWith('blob:')) return u
  return '/' + u
}
export function pct(v, d = 0) { return (Number(v || 0) * 100).toFixed(d) + '%' }
export function fmt(t) { return t ? String(t).replace('T', ' ').slice(0, 16) : '' }
export function fmtDay(t) { return t ? String(t).replace('T', ' ').slice(0, 10) : '' }
