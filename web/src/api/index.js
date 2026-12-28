import request from './request'

// ============================================================ 认证
export const authApi = {
  captcha: () => request.get('/api/auth/captcha', { silent: true }),
  login: (data) => request.post('/api/auth/login', data),
  demoLogin: (role) => request.post('/api/auth/demo-login', { role }, { silent: true }),
  register: (data) => request.post('/api/auth/register', data),
  logout: () => request.post('/api/auth/logout', {}, { silent: true }),
  me: () => request.get('/api/auth/me', { silent: true }),
  qrTicket: () => request.post('/api/auth/qr/ticket', {}, { silent: true }),
  qrStatus: (ticket) => request.get('/api/auth/qr/status', { params: { ticket }, silent: true }),
  qrScan: (ticket) => request.post('/api/auth/qr/scan', { ticket }, { silent: true }),
  qrConfirm: (ticket) => request.post('/api/auth/qr/confirm', { ticket }, { silent: true }),
  updateProfile: (data) => request.put('/api/auth/profile', data),
  changePassword: (data) => request.put('/api/auth/password', data),
  updateAvatar: (url) => request.put('/api/auth/avatar', { url })
}

// ============================================================ 公共
export const publicApi = {
  config: () => request.get('/api/public/config', { silent: true }),
  notices: (limit = 6) => request.get('/api/public/notices', { params: { limit }, silent: true }),
  notice: (id) => request.get(`/api/public/notices/${id}`, { silent: true }),
  lanInfo: () => request.get('/api/public/lan-info', { silent: true })
}

export const pushApi = {
  status: () => request.get('/api/push/status', { silent: true })
}

// ============================================================ 统计与大屏
export const statsApi = {
  overview: () => request.get('/api/stats/overview'),
  dashboard: () => request.get('/api/stats/dashboard'),
  trend: (months = 12) => request.get('/api/stats/trend', { params: { months } }),
  category: () => request.get('/api/stats/category'),
  region: () => request.get('/api/stats/region'),
  topSpecies: (limit = 10) => request.get('/api/stats/top-species', { params: { limit } }),
  topUsers: (limit = 10) => request.get('/api/stats/top-users', { params: { limit } }),
  hourDist: () => request.get('/api/stats/hour-dist'),
  auditorRank: (limit = 8) => request.get('/api/stats/auditor-rank', { params: { limit } }),
  recent: (limit = 12) => request.get('/api/stats/recent', { params: { limit } }),
  aiAcc: () => request.get('/api/stats/ai-acc'),
  monitor: () => request.get('/api/stats/monitor'),
  systemInfo: () => request.get('/api/system/info')
}

// ============================================================ 文件
export const fileApi = {
  upload: (file) => {
    const fd = new FormData()
    fd.append('file', file)
    return request.post('/api/file/upload', fd, { headers: { 'Content-Type': 'multipart/form-data' } })
  }
}

// ============================================================ 物种
export const speciesApi = {
  page: (params) => request.get('/api/species/page', { params }),
  list: (category) => request.get('/api/species/list', { params: { category } }),
  categoryStats: () => request.get('/api/species/category-stats'),
  detail: (id) => request.get(`/api/species/${id}`),
  create: (data) => request.post('/api/species', data),
  update: (id, data) => request.put(`/api/species/${id}`, data),
  updateStatus: (id, status) => request.put(`/api/species/${id}/status`, { status }),
  setCover: (id, url) => request.put(`/api/species/${id}/cover`, { url }),
  remove: (id) => request.delete(`/api/species/${id}`),
  toggleFavorite: (id) => request.post(`/api/species/${id}/favorite`, {}),
  favorites: () => request.get('/api/species/favorites/mine')
}

// ============================================================ 观测
export const obsApi = {
  my: (params) => request.get('/api/observation/my', { params }),
  myStats: () => request.get('/api/observation/my/stats'),
  recent: (limit = 8) => request.get('/api/observation/recent', { params: { limit } }),
  adminPage: (params) => request.get('/api/observation/admin-page', { params }),
  detail: (id) => request.get(`/api/observation/${id}`),
  submit: (data) => request.post('/api/observation', data),
  update: (id, data) => request.put(`/api/observation/${id}`, data),
  remove: (id) => request.delete(`/api/observation/${id}`),
  exportUrl: (params) => {
    const q = new URLSearchParams()
    Object.entries(params || {}).forEach(([k, v]) => { if (v !== '' && v !== null && v !== undefined) q.append(k, v) })
    return '/api/observation/export?' + q.toString()
  }
}

// ============================================================ 审核
export const auditApi = {
  queue: (params) => request.get('/api/audit/queue', { params }),
  audit: (id, data) => request.post(`/api/audit/${id}`, data),
  batch: (data) => request.post('/api/audit/batch', data),
  logs: (params) => request.get('/api/audit/logs', { params })
}

// ============================================================ AI
export const aiApi = {
  recognizeFile: (file, extra = {}) => {
    const fd = new FormData()
    fd.append('file', file)
    Object.entries(extra).forEach(([k, v]) => { if (v) fd.append(k, v) })
    return request.post('/api/ai/recognize', fd, { headers: { 'Content-Type': 'multipart/form-data' } })
  },
  recognizeUrl: (data) => request.post('/api/ai/recognize', data),
  speciesIntro: (id) => request.get(`/api/ai/species/${id}/intro`),
  auditAdvice: (obsId) => request.get(`/api/ai/audit-advice/${obsId}`),
  polish: (text, category) => request.post('/api/ai/polish', { text, category }),
  weeklyReport: () => request.get('/api/ai/weekly-report'),
  tip: () => request.get('/api/ai/tip', { silent: true }),
  logs: (params) => request.get('/api/ai/logs', { params }),
  stats: () => request.get('/api/ai/stats'),
  ping: () => request.get('/api/ai/ping', { timeout: 130000 })
}

// ============================================================ 智能问答
export const chatApi = {
  send: (data) => request.post('/api/chat/send', data, { timeout: 130000 }),
  sessions: () => request.get('/api/chat/sessions'),
  messages: (sessionId) => request.get('/api/chat/messages', { params: { sessionId } }),
  remove: (id) => request.delete(`/api/chat/sessions/${id}`),
  feedback: (msgId, feedback) => request.post(`/api/chat/messages/${msgId}/feedback`, { feedback })
}

// ============================================================ 活动
export const activityApi = {
  page: (params) => request.get('/api/activity/page', { params }),
  list: (status) => request.get('/api/activity/list', { params: { status } }),
  detail: (id) => request.get(`/api/activity/${id}`),
  create: (data) => request.post('/api/activity', data),
  update: (id, data) => request.put(`/api/activity/${id}`, data),
  updateStatus: (id, status) => request.put(`/api/activity/${id}/status`, { status }),
  remove: (id) => request.delete(`/api/activity/${id}`),
  signup: (id, remark) => request.post(`/api/activity/${id}/signup`, { remark }),
  cancel: (id) => request.delete(`/api/activity/${id}/signup`),
  checkin: (id) => request.put(`/api/activity/${id}/checkin`, {}),
  signups: (id, params) => request.get(`/api/activity/${id}/signups`, { params })
}

// ============================================================ 用户 / 反馈 / 公告 / 字典 / 区域 / 日志
export const userApi = {
  page: (params) => request.get('/api/user/page', { params }),
  options: (role) => request.get('/api/user/options', { params: { role } }),
  create: (data) => request.post('/api/user', data),
  update: (id, data) => request.put(`/api/user/${id}`, data),
  updateStatus: (id, status) => request.put(`/api/user/${id}/status`, { status }),
  resetPassword: (id) => request.post(`/api/user/${id}/reset-password`, {}),
  remove: (id) => request.delete(`/api/user/${id}`),
  ranking: (limit = 10) => request.get('/api/user/ranking', { params: { limit } })
}

export const feedbackApi = {
  submit: (data) => request.post('/api/feedback', data),
  my: () => request.get('/api/feedback/my'),
  page: (params) => request.get('/api/feedback/page', { params }),
  stats: () => request.get('/api/feedback/stats'),
  reply: (id, reply) => request.post(`/api/feedback/${id}/reply`, { reply }),
  remove: (id) => request.delete(`/api/feedback/${id}`)
}

export const noticeApi = {
  page: (params) => request.get('/api/notice/page', { params }),
  detail: (id) => request.get(`/api/notice/${id}`),
  create: (data) => request.post('/api/notice', data),
  update: (id, data) => request.put(`/api/notice/${id}`, data),
  remove: (id) => request.delete(`/api/notice/${id}`)
}

export const dictApi = {
  list: (type) => request.get('/api/dict/list', { params: { type } }),
  page: (params) => request.get('/api/dict/page', { params }),
  prompts: () => request.get('/api/dict/prompts'),
  reload: () => request.post('/api/dict/reload', {}),
  create: (data) => request.post('/api/dict', data),
  update: (id, data) => request.put(`/api/dict/${id}`, data),
  remove: (id) => request.delete(`/api/dict/${id}`)
}

export const regionApi = {
  list: () => request.get('/api/region/list'),
  create: (data) => request.post('/api/region', data),
  update: (id, data) => request.put(`/api/region/${id}`, data),
  remove: (id) => request.delete(`/api/region/${id}`)
}

export const logApi = {
  oper: (params) => request.get('/api/log/oper', { params }),
  login: (params) => request.get('/api/log/login', { params }),
  summary: () => request.get('/api/log/summary')
}
