// 通用格式化工具与小常量（PC 端）

export function imgUrl(u) {
  if (!u) return ''
  if (/^https?:\/\//.test(u) || u.startsWith('/')) return u
  return '/' + u
}

export const CATEGORIES = ['昆虫', '鸟类', '植物', '两栖爬行', '真菌']
export const CATEGORY_COLORS = { 昆虫: '#2f9e6e', 鸟类: '#3b82c4', 植物: '#7aa93c', 两栖爬行: '#c98a2b', 真菌: '#9a6fb0' }
export const CATEGORY_ICONS = { 昆虫: '🦋', 鸟类: '🐦', 植物: '🌿', 两栖爬行: '🐸', 真菌: '🍄' }

export const STATUS_MAP = {
  PENDING: { text: '待审核', type: 'warning' },
  APPROVED: { text: '已通过', type: 'success' },
  REJECTED: { text: '已驳回', type: 'danger' }
}

export const RISK_MAP = {
  高: { text: '高风险', type: 'danger' },
  中: { text: '中风险', type: 'warning' },
  低: { text: '低风险', type: 'info' },
  HIGH: { text: '高风险', type: 'danger' },
  MID: { text: '中风险', type: 'warning' },
  LOW: { text: '低风险', type: 'info' }
}

export const ROLE_MAP = {
  ADMIN: { text: '管理员', type: 'danger' },
  EXPERT: { text: '审核专家', type: 'warning' },
  USER: { text: '观测员', type: 'success' }
}

export const ACTIVITY_STATUS = {
  DRAFT: { text: '草稿', type: 'info' },
  SIGNUP: { text: '报名中', type: 'success' },
  ONGOING: { text: '进行中', type: 'warning' },
  FINISHED: { text: '已结束', type: 'info' }
}

export const NOTICE_TYPES = { ANNOUNCE: '公告', RULE: '规则', EVENT: '活动' }
export const FEEDBACK_TYPES = { EVAL: '平台评价', SUGGEST: '功能建议', ISSUE: '问题反馈' }
export const DICT_TYPES = { AI_PROMPT: 'AI 提示词', SYS_PARAM: '系统参数', CATEGORY: '类群字典' }

export function fmtDateTime(v) {
  if (!v) return '-'
  return String(v).replace('T', ' ').slice(0, 19)
}
export function fmtDate(v) {
  if (!v) return '-'
  return String(v).replace('T', ' ').slice(0, 10)
}
export function shortTime(v) {
  if (!v) return ''
  return String(v).replace('T', ' ').slice(5, 16)
}
export function pct(v, digits = 1) {
  const n = Number(v || 0)
  return (n * 100).toFixed(digits) + '%'
}
export function numberWithCommas(n) {
  if (n === null || n === undefined || n === '') return '0'
  return String(n).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
}
export function avatarColor(name) {
  const colors = ['#2f9e6e', '#3b82c4', '#c98a2b', '#9a6fb0', '#d9534f', '#2a9d8f', '#5c7cfa', '#e07a5f']
  let h = 0
  const s = String(name || '?')
  for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) >>> 0
  return colors[h % colors.length]
}
export function initial(name) { return String(name || '?').trim().slice(0, 1).toUpperCase() }
