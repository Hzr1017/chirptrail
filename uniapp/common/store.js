import { reactive } from 'vue'
import { apiBase, isLocal } from './config'

function readUser() {
  try { const u = uni.getStorageSync('ct_m_user'); return u ? (typeof u === 'string' ? JSON.parse(u) : u) : null } catch (e) { return null }
}
function readToken() {
  try { return uni.getStorageSync('ct_m_token') || '' } catch (e) { return '' }
}

// 轻量全局状态（无需 Pinia）：令牌与用户信息持久化在本地存储
export const store = reactive({
  token: readToken(),
  user: readUser(),
  config: null,
  setAuth(data) {
    this.token = data.token
    this.user = data.user
    uni.setStorageSync('ct_m_token', data.token)
    uni.setStorageSync('ct_m_user', JSON.stringify(data.user))
  },
  setUser(u) {
    this.user = u
    uni.setStorageSync('ct_m_user', JSON.stringify(u))
  },
  logout() {
    this.token = ''
    this.user = null
    try { uni.removeStorageSync('ct_m_token'); uni.removeStorageSync('ct_m_user') } catch (e) { /* ignore */ }
    try { localStorage.removeItem('ct_m_token'); localStorage.removeItem('ct_m_user') } catch (e) { /* ignore */ }
  }
})

export const CATEGORY_COLORS = { 昆虫: '#2f9e6e', 鸟类: '#3b82c4', 植物: '#7aa93c', 两栖爬行: '#c98a2b', 真菌: '#9a6fb0' }
export const CATEGORIES = ['昆虫', '鸟类', '植物', '两栖爬行', '真菌']
export const STATUS_CN = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
export const RISK_CN = { 高: '高风险', 中: '中风险', 低: '低风险' }

export function imgUrl(u) {
  if (!u) return ''
  const s = String(u)
  if (/^https?:\/\//.test(s) || s.startsWith('data:') || s.startsWith('blob:')) return s
  const rel = s.replace(/^\/+/, '')
  if (isLocal()) {
    // 离线模式：种子图片随包放在 static/uploads 下
    return '/static/' + rel
  }
  return apiBase() + '/' + rel
}
export function pct(v, d = 0) { return (Number(v || 0) * 100).toFixed(d) + '%' }
export function fmt(t) { return t ? String(t).replace('T', ' ').slice(0, 16) : '' }
export function fmtDay(t) { return t ? String(t).replace('T', ' ').slice(0, 10) : '' }

// 简易 Markdown：**粗体**、> 引用、换行 → HTML（用于 v-html）
export function renderRich(text, opts) {
  const boldStyle = (opts && opts.boldStyle) || 'color:#1f7a5a'
  const esc = String(text || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  return esc
    .replace(/!\[([^\]]*)\]\(([^)\s]+)\)/g, (m, alt, url) => {
      const u = imgUrl(url.replace(/&amp;/g, '&'))
      return '<img src="' + u + '" alt="' + alt + '" style="display:block;max-width:100%;width:100%;border-radius:10px;margin:6px 0;background:#eef3f0;object-fit:cover"/>'
    })
    .replace(/\*\*(.+?)\*\*/g, '<b style="' + boldStyle + '">$1</b>')
    .replace(/^&gt;\s?(.+)$/gm, '<span style="display:inline-block;font-size:11.5px;color:#8a9a93;margin-top:4px">📎 $1</span>')
    .replace(/\n/g, '<br/>')
}
