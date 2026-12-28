// 单机版（离线）本地接口适配器：接管 axios 请求，全部在端内用种子数据 + IndexedDB 增量数据完成业务逻辑
// 与在线版 REST 接口保持同一响应包结构 { code, msg, data }，页面组件无需改动
import * as D from './data'
import * as bridge from './bridge'

const ok = (data) => ({ data: { code: 200, msg: 'ok', data: data === undefined ? null : data }, status: 200, statusText: 'OK', headers: {}, config: {} })
const fail = (code, msg) => ({ data: { code, msg }, status: 200, statusText: 'OK', headers: {}, config: {} })
const clone = (o) => JSON.parse(JSON.stringify(o))
const num = (v, d = 0) => { const n = Number(v); return Number.isFinite(n) ? n : d }
const has = (s, k) => String(s || '').toLowerCase().includes(String(k || '').toLowerCase())
const pct = (v, d = 2) => Number(Number(v || 0).toFixed(d))

function me() { return D.currentUser() }
function need() { const u = me(); return u || null }

// ============ 业务字典 / 配置 ============
function configObj() {
  const cats = D.dicts('CATEGORY')
  return {
    siteName: D.dictValue('SYS_PARAM', 'site_name', '虫鸣鸟迹'),
    uploadMaxMb: num(D.dictValue('SYS_PARAM', 'upload_max_mb', 5), 5),
    confidenceHigh: num(D.dictValue('SYS_PARAM', 'ai_confidence_high', 0.6), 0.6),
    confidenceLow: num(D.dictValue('SYS_PARAM', 'ai_confidence_low', 0.3), 0.3),
    pointsPerApproved: num(D.dictValue('SYS_PARAM', 'points_per_approved', 10), 10),
    observeRules: D.dictValue('SYS_PARAM', 'observe_rules', '不采摘、不捕捉、不投喂、不打扰。'),
    categories: cats,
    demoMode: true,
    aiModel: 'Qwen3.5-4B (端侧) + MobileNetV2',
    aiProvider: '本地推理',
    captchaEnabled: false,
    offline: true,
  }
}

// ============ 物种 ============
function speciesCard(s) {
  return {
    id: s.id, nameCn: s.nameCn, nameLatin: s.nameLatin, category: s.category, family: s.family, aliases: s.aliases,
    habitat: s.habitat, appearance: s.appearance, protectionLevel: s.protectionLevel, rarity: s.rarity,
    description: s.description, coverImage: s.coverImage, aiClassIndex: s.aiClassIndex,
    viewCount: num(s.viewCount) + num(D.state.speciesViews[s.id]), status: s.status,
    createTime: s.createTime, updateTime: s.updateTime, obsCount: D.approvedCountBySpecies(s.id),
  }
}
function speciesDetail(id, user) {
  const s = D.speciesById(id)
  if (!s) return null
  const d = speciesCard(s)
  const uid = user ? user.id : 0
  d.createBy = s.createBy
  d.favorited = !!uid && D.favSet(uid).has(Number(id))
  d.favoriteCount = D.favCountOf(id)
  const recs = D.allObs().filter((o) => o.status === 'APPROVED' && Number(o.speciesId) === Number(id))
    .sort((a, b) => String(b.observedAt).localeCompare(String(a.observedAt))).slice(0, 5)
  d.recentObservations = recs.map((o) => ({
    id: o.id, observedAt: o.observedAt, regionId: o.regionId, regionName: D.regionById(o.regionId)?.name || '校园',
    userNickname: D.userById(o.userId)?.nickname || '观测员', count: o.count || 1, cover: (D.imagesOf(o.id)[0] || {}).url || null,
  }))
  return d
}

// ============ 观测 ============
function myRecord(o) {
  const u = D.userById(o.auditUserId)
  return {
    id: o.id, obsNo: o.obsNo, proposedName: o.proposedName, category: o.category, regionName: D.regionById(o.regionId)?.name || '校园',
    count: o.count, observedAt: o.observedAt, status: o.status, rejectReason: o.rejectReason || '', createTime: o.createTime,
    auditUserName: u ? u.nickname : '', auditTime: o.auditTime || '', speciesName: D.speciesById(o.speciesId)?.nameCn || '',
    cover: (D.imagesOf(o.id)[0] || {}).url || null, description: o.description || '',
  }
}
function recentObj(o) {
  const sp = D.speciesById(o.speciesId)
  return {
    id: o.id, proposedName: o.proposedName, speciesName: sp?.nameCn || '', category: o.category,
    regionName: D.regionById(o.regionId)?.name || '校园', userNickname: D.userById(o.userId)?.nickname || '观测员',
    observedAt: o.observedAt, createTime: o.createTime, auditTime: o.auditTime || '',
    cover: (D.imagesOf(o.id)[0] || {}).url || null, speciesCover: sp?.coverImage || null,
  }
}
function obsDetail(o, user) {
  const sp = D.speciesById(o.speciesId)
  const u = D.userById(o.userId) || {}
  const au = D.userById(o.auditUserId) || null
  const rg = D.regionById(o.regionId) || {}
  const imgs = D.imagesOf(o.id).map((im, i) => ({ id: i + 1, url: im.url, originalName: im.originalName || '', sizeKb: im.sizeKb || 0, width: im.width || 0, height: im.height || 0, createTime: o.createTime }))
  const logs = D.logsOf(o.id).map((l, i) => {
    const lu = D.userById(l.auditorId) || {}
    return { id: i + 1, action: l.action, remark: l.remark || '', createTime: l.createTime, auditorName: lu.nickname || '审核专家', auditorRole: lu.role || 'EXPERT' }
  })
  const top1 = D.speciesById(o.aiTop1SpeciesId)
  return {
    id: o.id, obsNo: o.obsNo, userId: o.userId, userNickname: u.nickname || '观测员', username: u.username || '', userAvatar: u.avatar || '', userRole: u.role || 'USER',
    speciesId: o.speciesId || null, speciesName: sp?.nameCn || '', speciesLatin: sp?.nameLatin || '', speciesFamily: sp?.family || '', speciesCover: sp?.coverImage || '',
    proposedName: o.proposedName, category: o.category, regionId: o.regionId, regionName: rg.name || '校园', regionType: rg.areaType || '',
    count: o.count, observedAt: o.observedAt, habitat: o.habitat || '', weather: o.weather || '', description: o.description || '',
    lng: rg.centerLng || null, lat: rg.centerLat || null, aiCandidates: o.aiCandidates || [], aiTop1SpeciesId: o.aiTop1SpeciesId || null,
    aiConfidence: o.aiConfidence ?? null, status: o.status, rejectReason: o.rejectReason || '', auditUserId: o.auditUserId || null,
    auditUserName: au ? au.nickname : '', auditTime: o.auditTime || '', riskLevel: o.riskLevel || '', version: o.version || 1,
    createTime: o.createTime, updateTime: o.updateTime || o.createTime, images: imgs, logs, owner: !!user && Number(user.id) === Number(o.userId),
    aiTop1Name: top1?.nameCn || '',
  }
}
function myStats(user) {
  const list = D.allObs().filter((o) => Number(o.userId) === Number(user.id))
  const c = { total: list.length, approved: 0, pending: 0, rejected: 0 }
  list.forEach((o) => { if (c[String(o.status).toLowerCase()] !== undefined) c[String(o.status).toLowerCase()]++ })
  return { ...c, points: D.pointsOf(D.userById(user.id) || user) }
}
function riskOf(conf, desc) {
  if (conf == null || conf < 0.45 || String(desc || '').length < 8) return '高'
  if (conf < 0.72 || String(desc || '').length < 20) return '中'
  return '低'
}

// ============ AI 规则兜底 ============
function matchSpecies(text) {
  const t = String(text || '')
  const hits = []
  for (const s of (D.seed.species || [])) {
    const keys = [s.nameCn, s.nameLatin, ...String(s.aliases || '').split(/[,，、]/), s.family].filter((x) => x && x.length >= 2)
    if (keys.some((k) => has(t, k))) hits.push(s)
  }
  return hits
}
function ruleRecognize(kind, hintCategory, hintText) {
  let hits = matchSpecies(hintText)
  if (hintCategory) hits = hits.filter((s) => s.category === hintCategory).concat(hits.filter((s) => s.category !== hintCategory))
  const out = []
  for (const s of hits.slice(0, 3)) out.push({ speciesId: s.id, name: s.nameCn, category: s.category, confidence: pct(0.5 - out.length * 0.1), source: 'RULE' })
  if (out.length < 3) {
    const pool = (D.seed.species || []).filter((s) => !hintCategory || s.category === hintCategory).filter((s) => !out.some((c) => c.speciesId === s.id))
      .sort((a, b) => D.approvedCountBySpecies(b.id) - D.approvedCountBySpecies(a.id))
    for (const s of pool) {
      if (out.length >= 3) break
      out.push({ speciesId: s.id, name: s.nameCn, category: s.category, confidence: pct(Math.max(0.12, 0.32 - out.length * 0.06)), source: 'RULE' })
    }
  }
  return { candidates: out, model: '规则兜底（端侧模型未就绪）', fallback: true, costMs: 0 }
}

function rulePolish(text) {
  let t = String(text || '').trim().replace(/\s+/g, ' ')
  if (!/[。！？.!?]$/.test(t)) t += '。'
  if (t.length < 30) t += '个体状态良好，周边生境适宜，已拍照留存供进一步鉴定。'
  return t
}

function ruleReply(scene, msg, hits) {
  const m = String(msg || '')
  const tipAdd = '\n\n> 提示：当前为端侧规则问答（未检测到端侧大模型文件时自动启用）'
  if (hits.length) {
    const s = hits[0]
    return `**${s.nameCn}**（${s.nameLatin}，${s.family}）：${s.description || ''}\n\n**形态特征**：${s.appearance || '暂无'}\n\n**生境与习性**：${s.habitat || '暂无'}\n\n**别名**：${s.aliases || '无'}，校园内已记录 ${D.approvedCountBySpecies(s.id)} 条观测。` + tipAdd
  }
  if (scene === 'AUDIT') {
    if (has(m, '风险') || has(m, '高风险')) return '观测记录被判为高风险通常有这些原因：① AI 识别置信度低于 0.45；② 描述少于 8 个字或与图片明显不符；③ 物种名称与图片、类群不一致；④ 图片疑似非本人拍摄或重复上传。建议退回补充信息后再提交。' + tipAdd
    if (has(m, '驳回') || has(m, '理由')) return '撰写驳回理由可遵循三步：先肯定记录价值，再指出具体问题（如“图片与所填物种不符，建议改为 ××”），最后给出修改建议。示例：“感谢记录！经核对图片更接近宽边黄粉蝶，建议修改物种名称后重新提交。”' + tipAdd
    return '审核时请重点核对三处：物种名称是否与图片形态一致、描述中的数量/生境/时间是否自洽、AI 候选置信度是否偏低。对低置信度记录可在驳回理由中给出相近物种建议。' + tipAdd
  }
  if (scene === 'GUIDE') {
    if (has(m, '积分')) return `每条观测经审核通过后 +${num(D.dictValue('SYS_PARAM', 'points_per_approved', 10), 10)} 积分；报名活动并到场签到还可获得活动积分。积分会累计到「我的」页面。` + tipAdd
    if (has(m, '提交') || has(m, '上报') || has(m, '怎么')) return '提交一条观测：① 进入「识物上报」，拍照或从相册选择 1~3 张清晰照片；② 查看 AI 候选并确认物种名称与类群；③ 选择观测区域、观察时间、天气与生境；④ 写清形态特征与数量，提交即可。' + tipAdd
    if (has(m, '观鸟') || has(m, '准备')) return '第一次观鸟建议：清晨 6~9 点最佳；带 8 倍望远镜、遮阳帽和水；穿暗色衣物、保持 10 米以上距离、不投喂不驱赶；先听声再找鸟，记录数量与行为。' + tipAdd
    if (has(m, '昆虫')) return '校园里适合观察昆虫的区域：' + (D.seed.regions || []).filter((r) => r.status === 1).slice(0, 3).map((r) => r.name).join('、') + '。花坛边缘、灌丛叶背和树干向阳面是常见昆虫停留处。' + tipAdd
    if (has(m, '区域') || has(m, '哪里')) return '校园常见观测区域有：' + (D.seed.regions || []).map((r) => r.name + '（' + r.areaType + '）').join('、') + '。可在「识物上报」里选择对应区域。' + tipAdd
    return '我是观测指引助手：可以问我如何提交观测、积分规则、观鸟准备、校园观测区域等问题；也可以直接进入「识物上报」开始记录。' + tipAdd
  }
  // SPECIES
  const cats = ['昆虫', '鸟类', '植物', '两栖爬行', '真菌']
  for (const c of cats) {
    if (has(m, c)) {
      const top = (D.seed.species || []).filter((s) => s.category === c).sort((a, b) => D.approvedCountBySpecies(b.id) - D.approvedCountBySpecies(a.id)).slice(0, 4)
      return `校园里常见的**${c}**有：` + top.map((s) => `${s.nameCn}（${s.family}，观测 ${D.approvedCountBySpecies(s.id)} 条）`).join('、') + '。可进入「物种图鉴」按类群筛选查看详细资料。' + tipAdd
    }
  }
  if (has(m, '菜粉蝶') || has(m, '粉蝶')) return '**菜粉蝶**（Pieris rapae）：翅白色，前翅顶角有黑斑，翅反面淡黄绿色，体长 16~20 毫米；常在菜地与花坛低飞访花。易混淆物种为宽边黄粉蝶（翅缘黄边更宽）与矍眼蝶。' + tipAdd
  if (has(m, '真菌') || has(m, '雨后')) return '雨后 1~2 天是观察真菌的好时机，可在潮湿的林缘、腐木和草坪边缘寻找。观察时只拍照不采摘，尤其不要食用野生菌；校园真菌记录多见于雨后灌丛与树干基部。' + tipAdd
  return '可以告诉我你想了解的物种名称，或直接问“校园常见的鸟类有哪些”。我会结合物种图鉴为你介绍形态特征、习性与易混淆物种。' + tipAdd
}

function llmModel() {
  const st = bridge.modelStatus()
  if (!st || !st.bridge) return 'Qwen3.5-4B (端侧)'
  return st.model || 'Qwen3.5-4B (Q4_K_M)'
}

function callLlm(messages, maxTokens) {
  const r = bridge.chat(messages, maxTokens || 380)
  return r && r.ok && r.reply ? r : null
}

function speciesContext(s) {
  return `【${s.nameCn}】学名 ${s.nameLatin}；类群 ${s.category}；科 ${s.family}；别名 ${s.aliases || '无'}；生境 ${s.habitat || '无'}；形态 ${s.appearance || '无'}；简介 ${s.description || '无'}；校园观测 ${D.approvedCountBySpecies(s.id)} 条。`
}

// ============ 文件上传（压缩为 dataURL 存 IndexedDB） ============
function readAsDataURL(file) {
  return new Promise((res, rej) => { const r = new FileReader(); r.onload = () => res(r.result); r.onerror = () => rej(r.error); r.readAsDataURL(file) })
}
function compressDataUrl(dataUrl, maxDim = 1080, quality = 0.82) {
  return new Promise((res) => {
    try {
      const img = new Image()
      img.onload = () => {
        let w = img.naturalWidth || img.width; let h = img.naturalHeight || img.height
        if (Math.max(w, h) > maxDim) { const k = maxDim / Math.max(w, h); w = Math.round(w * k); h = Math.round(h * k) }
        const cv = document.createElement('canvas'); cv.width = w; cv.height = h
        cv.getContext('2d').drawImage(img, 0, 0, w, h)
        res({ dataUrl: cv.toDataURL('image/jpeg', quality), width: w, height: h })
      }
      img.onerror = () => res({ dataUrl, width: 0, height: 0 })
      img.src = dataUrl
    } catch (e) { res({ dataUrl, width: 0, height: 0 }) }
  })
}
async function handleUpload(body) {
  const u = need(); if (!u) return fail(401, '请先登录')
  // uni-app 离线模式：页面已取到 dataURL（{ dataUrl, name, size }），直接压缩后入库
  if (body && typeof body === 'object' && body.dataUrl) {
    const c = await compressDataUrl(body.dataUrl)
    const id = ++D.state.imgSeq
    D.state.imgStore[id] = c.dataUrl
    D.save()
    return ok({ imageId: id, path: 'localimg:' + id, url: c.dataUrl, originalName: body.name || ('image' + id + '.jpg'), sizeKb: Math.round((c.dataUrl.length * 0.75) / 1024), width: c.width, height: c.height })
  }
  let file = null
  try { file = body && typeof body.get === 'function' ? body.get('file') : (body && body.file) } catch (e) { /* ignore */ }
  if (!file) return fail(400, '未选择图片')
  const maxMb = num(D.dictValue('SYS_PARAM', 'upload_max_mb', 5), 5)
  if (file.size && file.size > maxMb * 1048576) return fail(400, `单张图片不能超过 ${maxMb}MB`)
  const raw = await readAsDataURL(file)
  const c = await compressDataUrl(raw)
  const id = ++D.state.imgSeq
  D.state.imgStore[id] = c.dataUrl
  D.save()
  return ok({ imageId: id, path: 'localimg:' + id, url: c.dataUrl, originalName: file.name || ('image' + id + '.jpg'), sizeKb: Math.round((c.dataUrl.length * 0.75) / 1024), width: c.width, height: c.height })
}

// ============ 主路由 ============
async function route(method, path, query, body) {
  const u = need()
  let m

  // ---------- 认证 ----------
  if (method === 'get' && path === '/api/auth/captcha') {
    const svg = "data:image/svg+xml;utf8," + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="88" height="32"><rect width="88" height="32" rx="6" fill="#eef5f1"/><text x="44" y="21" font-size="13" text-anchor="middle" fill="#1f7a5a">单机版免验证</text></svg>')
    return ok({ captchaId: 'local', image: svg, tip: '单机版无需验证码' })
  }
  if (method === 'post' && path === '/api/auth/demo-login') {
    const role = String(body?.role || 'USER').toUpperCase()
    const uname = role === 'ADMIN' ? 'admin' : role === 'EXPERT' ? 'lixiang' : 'xianghz'
    const user = D.allUsers().find((x) => x.username === uname) || D.allUsers()[0]
    if (!user) return fail(500, '种子用户缺失')
    return ok({ token: 'local-' + user.id + '-' + Date.now(), user: D.publicUser(user) })
  }
  if (method === 'post' && path === '/api/auth/login') {
    const username = String(body?.username || '').trim(); const password = String(body?.password || '')
    const user = D.allUsers().find((x) => x.username === username)
    if (!user) return fail(400, '账号或密码错误')
    const expect = D.state.pw[username] || '123456'
    if (password !== expect) return fail(400, '账号或密码错误（内置演示账号密码为 123456）')
    return ok({ token: 'local-' + user.id + '-' + Date.now(), user: D.publicUser(user) })
  }
  if (method === 'post' && path === '/api/auth/register') {
    const { username = '', nickname = '', email = '', password = '' } = body || {}
    const un = String(username).trim(); const nn = String(nickname).trim()
    if (!/^[A-Za-z][A-Za-z0-9_]{3,19}$/.test(un)) return fail(400, '账号需 4~20 位、字母开头，可含数字和下划线')
    if (nn.length < 2 || nn.length > 16) return fail(400, '昵称需 2~16 个字符')
    if (!/^(?=.*[A-Za-z])(?=.*\d).{6,20}$/.test(password)) return fail(400, '密码需 6~20 位且同时包含字母和数字')
    if (D.allUsers().some((x) => x.username === un)) return fail(400, '账号已存在')
    const id = ++D.state.seq.user
    const user = { id, username: un, nickname: nn, avatar: '', role: 'USER', email: String(email || ''), phone: '', bio: '', points: 0, status: 1, lastLoginTime: D.now(), createTime: D.now() }
    D.state.usersExtra.push(user); D.state.pw[un] = password; D.state.userDelta[id] = { points: 0 }; D.save()
    return ok({ token: 'local-' + id + '-' + Date.now(), user: D.publicUser(user) })
  }
  if (method === 'post' && path === '/api/auth/logout') return ok(null)

  // ---------- 公开数据 ----------
  if (method === 'get' && path === '/api/public/config') return ok(configObj())
  if (method === 'get' && path === '/api/public/notices') {
    let list = clone(D.seed.notices || [])
    list.forEach((n) => { n.views = num(n.views) + num(D.state.noticeViews[n.id]); n.summary = D.stripHtml(n.content).slice(0, 46) + '…' })
    list.sort((a, b) => (num(b.top) - num(a.top)) || String(b.publishTime || b.createTime).localeCompare(String(a.publishTime || a.createTime)))
    const limit = num(query.limit, 30)
    return ok(list.slice(0, limit).map((n) => ({ id: n.id, title: n.title, type: n.type, top: n.top, views: n.views, publishTime: n.publishTime || n.createTime, summary: n.summary })))
  }
  if (method === 'get' && (m = path.match(/^\/api\/public\/notices\/(\d+)$/))) {
    const n = (D.seed.notices || []).find((x) => Number(x.id) === Number(m[1]))
    if (!n) return fail(404, '公告不存在')
    D.state.noticeViews[n.id] = num(D.state.noticeViews[n.id]) + 1; D.save()
    const c = clone(n); c.views = num(n.views) + num(D.state.noticeViews[n.id]); c.createTime = n.createTime || n.publishTime
    return ok(c)
  }
  if (method === 'get' && path === '/api/region/list') {
    return ok((D.seed.regions || []).map((r) => ({ ...r, obsCount: D.approvedCountByRegion(r.id) })))
  }

  // ---------- 物种 ----------
  if (method === 'get' && path === '/api/species/page') {
    const kw = String(query.keyword || '').trim(); const cat = String(query.category || '').trim()
    const page = Math.max(1, num(query.page, 1)); const size = Math.max(1, Math.min(50, num(query.size, 12)))
    let list = (D.seed.species || []).filter((s) => num(s.status, 1) === 1)
    if (cat) list = list.filter((s) => s.category === cat)
    if (kw) list = list.filter((s) => [s.nameCn, s.nameLatin, s.aliases, s.family, s.category].some((x) => has(x, kw)))
    list.sort((a, b) => num(b.viewCount) - num(a.viewCount))
    const total = list.length; const pages = Math.max(1, Math.ceil(total / size)); const cur = Math.min(page, pages)
    return ok({ total, pages, current: cur, size, records: list.slice((cur - 1) * size, cur * size).map(speciesCard) })
  }
  if (method === 'get' && path === '/api/species/favorites/mine') {
    if (!u) return fail(401, '请先登录')
    const ids = Array.from(D.favSet(u.id))
    const seedFav = {}; (D.seed.favorites || []).forEach((f) => { if (Number(f.userId) === Number(u.id)) seedFav[f.speciesId] = f.createTime })
    const out = []
    for (const id of ids) {
      const s = D.speciesById(id); if (!s) continue
      out.push({ id: s.id, nameCn: s.nameCn, nameLatin: s.nameLatin, category: s.category, family: s.family, rarity: s.rarity, coverImage: s.coverImage, habitat: s.habitat, favoriteTime: seedFav[id] || D.now() })
    }
    return ok(out.sort((a, b) => String(b.favoriteTime).localeCompare(String(a.favoriteTime))))
  }
  if (method === 'get' && (m = path.match(/^\/api\/species\/(\d+)$/))) {
    const d = speciesDetail(Number(m[1]), u)
    if (!d) return fail(404, '物种不存在')
    D.state.speciesViews[m[1]] = num(D.state.speciesViews[m[1]]) + 1; D.save()
    return ok(d)
  }
  if (method === 'post' && (m = path.match(/^\/api\/species\/(\d+)\/favorite$/))) {
    if (!u) return fail(401, '请先登录')
    const sid = num(m[1]); if (!D.speciesById(sid)) return fail(404, '物种不存在')
    const arr = D.state.favDelta[u.id] || (D.state.favDelta[u.id] = [])
    const seedHas = (D.seed.favorites || []).some((f) => Number(f.userId) === Number(u.id) && Number(f.speciesId) === sid)
    let fav
    if (seedHas) {
      // 种子已收藏：本地点按取消处理（记入 favDelta 的取消列表）
      if (arr.includes(sid)) { arr.splice(arr.indexOf(sid), 1); fav = true } else { arr.push(sid); fav = false }
    } else if (arr.includes(sid)) { arr.splice(arr.indexOf(sid), 1); fav = false } else { arr.push(sid); fav = true }
    D.save(); return ok(fav)
  }

  // ---------- 文件 ----------
  if (method === 'post' && path === '/api/file/upload') return handleUpload(body)

  // ---------- AI ----------
  if (method === 'get' && path === '/api/ai/tip') {
    const tips = ['夏季清晨是观鸟的黄金时段，注意防晒补水。', '雨后 1~2 天留意树干基部与腐木，常能发现真菌。', '拍摄昆虫时先拍整体再拍翅脉或触角特写，便于鉴定。', '不采摘、不捕捉、不投喂、不打扰，是校园观察的第一原则。', '记录时写清数量、生境和天气，审核会更快通过。', '花坛边缘与灌丛叶背，是寻找蝴蝶与甲虫的好位置。']
    const idx = Math.floor(Date.now() / 86400000) % tips.length
    return ok({ tip: tips[idx] })
  }
  if (method === 'post' && path === '/api/ai/recognize') {
    if (!u) return fail(401, '请先登录')
    const imageUrl = String(body?.imageUrl || ''); const hintCategory = String(body?.hintCategory || ''); const hintText = String(body?.hintText || '')
    const key = imageUrl.replace(/^localimg:/, '')
    const dataUrl = D.state.imgStore[key]
    let res = null
    if (dataUrl) {
      const r = bridge.classify(dataUrl)
      if (r && r.ok && Array.isArray(r.top)) {
        const cands = []; const used = new Set()
        for (const t of r.top) {
          const sp = (D.seed.species || []).find((s) => Number(s.aiClassIndex) === Number(t.index))
          if (sp && !used.has(sp.id)) { used.add(sp.id); cands.push({ speciesId: sp.id, name: sp.nameCn, category: sp.category, confidence: pct(t.prob, 4), source: 'IMAGE' }) }
          if (cands.length >= 3) break
        }
        const top1 = cands[0]?.confidence || 0
        if (cands.length < 3) {
          const baseCat = cands[0]?.category || hintCategory
          const pool = (D.seed.species || []).filter((s) => (!baseCat || s.category === baseCat) && !used.has(s.id)).sort((a, b) => D.approvedCountBySpecies(b.id) - D.approvedCountBySpecies(a.id))
          for (const s of pool) {
            if (cands.length >= 3) break
            used.add(s.id); cands.push({ speciesId: s.id, name: s.nameCn, category: s.category, confidence: pct(Math.max(0.03, (1 - top1) * 0.35 - (cands.length - 1) * 0.05), 4), source: 'RULE' })
          }
        }
        res = { candidates: cands, model: r.model || 'MobileNetV2 (ONNX Runtime Mobile)', fallback: false, costMs: num(r.costMs), topImageNet: r.top?.[0]?.label || '' }
      }
    }
    if (!res) res = ruleRecognize('rule', hintCategory, hintText)
    return ok(res)
  }
  if (method === 'post' && path === '/api/ai/polish') {
    if (!u) return fail(401, '请先登录')
    const text = String(body?.text || '').trim(); const category = String(body?.category || '')
    if (text.length < 4) return fail(400, '请先填写观测描述')
    const sys = D.dictValue('AI_PROMPT', 'polish', '请把下面这段观测描述润色为规范、客观的观测记录文字：第三人称、约 60~100 字，保留原文中的数量、地点与时间信息，不要编造未提供的事实。')
    const r = callLlm([{ role: 'system', content: sys }, { role: 'user', content: `类群：${category || '未指定'}\n原文：${text}` }], 220)
    if (r) return ok({ content: String(r.reply).trim().slice(0, 500), fallback: false, costMs: num(r.costMs), model: r.model || llmModel() })
    return ok({ content: rulePolish(text), fallback: true, costMs: 0, model: '规则兜底' })
  }
  if (method === 'get' && (m = path.match(/^\/api\/ai\/species\/(\d+)\/intro$/))) {
    if (!u) return fail(401, '请先登录')
    const s = D.speciesById(Number(m[1])); if (!s) return fail(404, '物种不存在')
    const sys = D.dictValue('AI_PROMPT', 'species_intro', '请为给定的校园物种撰写一段科普简介，约 120~160 字，包含 1 个识别要点。')
    const r = callLlm([{ role: 'system', content: sys }, { role: 'user', content: speciesContext(s) }], 260)
    if (r) return ok({ content: String(r.reply).trim(), costMs: num(r.costMs), fallback: false, model: r.model || llmModel(), tip: '' })
    const content = `${s.description || ''}${s.appearance ? '\n\n**形态特征**：' + s.appearance : ''}${s.habitat ? '\n\n**生境与习性**：' + s.habitat : ''}`
    return ok({ content, costMs: 0, fallback: true, model: llmModel(), tip: '端侧大模型未就绪，已返回物种库简介' })
  }

  // ---------- 大模型问答 ----------
  if (method === 'get' && path === '/api/chat/sessions') {
    if (!u) return fail(401, '请先登录')
    return ok(clone(D.state.sessions).sort((a, b) => String(b.updateTime).localeCompare(String(a.updateTime))))
  }
  if (method === 'get' && path === '/api/chat/messages') {
    if (!u) return fail(401, '请先登录')
    const sid = num(query.sessionId)
    return ok(clone(D.state.messages.filter((x) => Number(x.sessionId) === sid).map((x) => ({ id: x.id, role: x.role, content: x.content, costMs: x.costMs || 0, feedback: x.feedback || 0, createTime: x.createTime, fallback: !!x.fallback }))))
  }
  if (method === 'post' && path === '/api/chat/send') {
    if (!u) return fail(401, '请先登录')
    const text = String(body?.message || '').trim(); let sid = body?.sessionId ? num(body.sessionId) : null
    const scene = String(body?.scene || 'GUIDE').toUpperCase()
    if (!text) return fail(400, '请输入问题')
    const sc = ['GUIDE', 'SPECIES', 'AUDIT'].includes(scene) ? scene : 'GUIDE'
    if (!sid) {
      sid = ++D.state.seq.session
      D.state.sessions.push({ id: sid, title: text.slice(0, 22), scene: sc, messageCount: 0, createTime: D.now(), updateTime: D.now() })
    }
    const sess = D.state.sessions.find((s) => Number(s.id) === sid)
    if (!sess) return fail(404, '会话不存在')
    D.state.messages.push({ id: ++D.state.seq.message, sessionId: sid, role: 'user', content: text, costMs: 0, feedback: 0, createTime: D.now() })
    const hist = D.state.messages.filter((x) => Number(x.sessionId) === sid)
    const hits = matchSpecies(text)
    const refs = hits.slice(0, 3).map((s) => s.nameCn)
    const label = sc === 'SPECIES' ? 'chat_species' : sc === 'AUDIT' ? 'chat_audit' : 'chat_guide'
    const sys = D.dictValue('AI_PROMPT', label, '') + (hits.length ? '\n\n可参考的物种资料：\n' + hits.slice(0, 3).map(speciesContext).join('\n') : '')
    let reply = ''; let costMs = 0; let fb = true; let model = llmModel()
    if (sc === 'AUDIT' && !['EXPERT', 'ADMIN'].includes(String(u.role || '').toUpperCase())) {
      // 非专家回落 GUIDE
    }
    const msgs = [{ role: 'system', content: sys || '你是校园生物多样性平台的智能助手，请用简洁中文回答。' }]
    hist.slice(-7, -1).forEach((h) => msgs.push({ role: h.role, content: h.content }))
    msgs.push({ role: 'user', content: text })
    const r = callLlm(msgs, 380)
    if (r) { reply = String(r.reply).trim(); costMs = num(r.costMs); fb = false; model = r.model || model }
    else { reply = ruleReply(sc, text, hits); fb = true; model = '规则兜底' }
    D.state.messages.push({ id: ++D.state.seq.message, sessionId: sid, role: 'assistant', content: reply, costMs, feedback: 0, fallback: fb, createTime: D.now() })
    sess.messageCount = D.state.messages.filter((x) => Number(x.sessionId) === sid).length
    sess.updateTime = D.now(); if (!sess.title) sess.title = text.slice(0, 22)
    D.save()
    return ok({ sessionId: sid, reply, refs, costMs, fallback: fb, model })
  }
  if (method === 'post' && (m = path.match(/^\/api\/chat\/messages\/(\d+)\/feedback$/))) {
    if (!u) return fail(401, '请先登录')
    const msg = D.state.messages.find((x) => Number(x.id) === Number(m[1]))
    if (!msg) return fail(404, '消息不存在')
    msg.feedback = num(body?.feedback, 0); D.save(); return ok(null)
  }

  // ---------- 观测 ----------
  if (method === 'get' && path === '/api/observation/my/stats') {
    if (!u) return fail(401, '请先登录')
    return ok(myStats(u))
  }
  if (method === 'get' && path === '/api/observation/my') {
    if (!u) return fail(401, '请先登录')
    const st = String(query.status || '').trim(); const page = Math.max(1, num(query.page, 1)); const size = Math.max(1, Math.min(50, num(query.size, 10)))
    let list = D.allObs().filter((o) => Number(o.userId) === Number(u.id))
    if (st) list = list.filter((o) => o.status === st)
    list.sort((a, b) => num(b.id) - num(a.id))
    const total = list.length; const pages = Math.max(1, Math.ceil(total / size)); const cur = Math.min(page, pages)
    return ok({ total, pages, current: cur, size, records: list.slice((cur - 1) * size, cur * size).map(myRecord) })
  }
  if (method === 'get' && path === '/api/observation/recent') {
    const limit = Math.max(1, Math.min(30, num(query.limit, 6)))
    const list = D.allObs().filter((o) => o.status === 'APPROVED').sort((a, b) => String(b.observedAt).localeCompare(String(a.observedAt))).slice(0, limit)
    return ok(list.map(recentObj))
  }
  if (method === 'post' && path === '/api/observation') {
    if (!u) return fail(401, '请先登录')
    const b = body || {}
    const proposedName = String(b.proposedName || '').trim(); const category = String(b.category || '').trim()
    const description = String(b.description || '').trim(); const imageIds = Array.isArray(b.imageIds) ? b.imageIds : []
    if (imageIds.length < 1) return fail(400, '请先上传至少 1 张观测照片')
    if (!proposedName) return fail(400, '请填写物种名称')
    if (!category) return fail(400, '请选择所属类群')
    if (!b.regionId) return fail(400, '请选择观测区域')
    if (description.length < 5) return fail(400, '观测描述至少 5 个字')
    const today = D.now().slice(0, 10)
    const todayCount = D.state.obsExtra.filter((o) => Number(o.userId) === Number(u.id) && String(o.createTime).slice(0, 10) === today).length
    if (todayCount >= 30) return fail(429, '今日提交已达 30 条上限，请明天再来')
    const id = ++D.state.seq.obs
    const cands = (Array.isArray(b.aiCandidates) ? b.aiCandidates : []).slice(0, 3).map((c) => ({ speciesId: c.speciesId || null, name: c.name, confidence: pct(c.confidence, 4), source: c.source || 'IMAGE' }))
    const top = cands[0] || null
    const conf = top ? num(top.confidence) : null
    const imgs = imageIds.map((iid, i) => {
      const key = String(iid).replace(/^localimg:/, '')
      const url = D.state.imgStore[key] || ''
      return { url, originalName: 'IMG_' + id + '_' + (i + 1) + '.jpg', sizeKb: Math.round(url.length * 0.75 / 1024), width: 0, height: 0 }
    }).filter((x) => x.url)
    if (!imgs.length) return fail(400, '图片已失效，请重新上传')
    const sp = (D.seed.species || []).find((s) => s.nameCn === proposedName)
    const risk = riskOf(conf, description)
    const now = D.now()
    const expert = D.allUsers().find((x) => x.role === 'EXPERT') || u
    const obs = {
      id, obsNo: 'OBS' + today.replace(/-/g, '') + String(id), userId: u.id, speciesId: sp ? sp.id : null, proposedName, category,
      regionId: num(b.regionId), count: Math.max(1, num(b.count, 1)), observedAt: b.observedAt || now, habitat: String(b.habitat || ''), weather: String(b.weather || ''),
      description, lng: D.regionById(b.regionId)?.centerLng || null, lat: D.regionById(b.regionId)?.centerLat || null, aiCandidates: cands,
      aiTop1SpeciesId: top?.speciesId || null, aiConfidence: conf, status: 'APPROVED', rejectReason: '', auditUserId: expert.id, auditTime: now,
      riskLevel: risk, version: 2, createTime: now, updateTime: now, images: imgs,
    }
    D.state.obsExtra.push(obs)
    D.state.logsExtra = D.state.logsExtra || {}
    const addPts = num(D.dictValue('SYS_PARAM', 'points_per_approved', 10), 10)
    D.addPoints(D.userById(u.id) || u, addPts)
    D.save()
    return ok({ id, obsNo: obs.obsNo, status: 'APPROVED', autoApproved: true, points: addPts, riskLevel: risk })
  }
  if (method === 'get' && (m = path.match(/^\/api\/observation\/(\d+)$/))) {
    const o = D.allObs().find((x) => Number(x.id) === Number(m[1])); if (!o) return fail(404, '观测记录不存在')
    return ok(obsDetail(o, u))
  }
  if (method === 'delete' && (m = path.match(/^\/api\/observation\/(\d+)$/))) {
    if (!u) return fail(401, '请先登录')
    const id = num(m[1]); const o = D.allObs().find((x) => Number(x.id) === id)
    if (!o) return fail(404, '观测记录不存在')
    if (Number(o.userId) !== Number(u.id)) return fail(403, '只能撤回自己的观测')
    if (o.status === 'APPROVED') return fail(400, '已通过审核的观测不可撤回')
    if (D.state.obsExtra.some((x) => Number(x.id) === id)) D.state.obsExtra = D.state.obsExtra.filter((x) => Number(x.id) !== id)
    else D.state.deletedObs.push(id)
    D.save(); return ok(null)
  }

  // ---------- 活动 ----------
  if (method === 'get' && path === '/api/activity/list') {
    const st = String(query.status || '').trim()
    let list = (D.seed.activities || []).map((a) => {
      const sc = D.signupsOf(a.id)
      return { id: a.id, title: a.title, cover: a.cover, description: a.description, regionId: a.regionId, regionName: D.regionById(a.regionId)?.name || '校园', startTime: a.startTime, endTime: a.endTime, signupDeadline: a.signupDeadline, quota: a.quota, points: a.points, organizer: a.organizer, status: a.status, signupCount: sc, signedCount: sc, mySignup: D.mySignup(a.id, u?.id) }
    })
    if (st) list = list.filter((a) => a.status === st)
    return ok(list)
  }
  if (method === 'get' && (m = path.match(/^\/api\/activity\/(\d+)$/))) {
    const a = (D.seed.activities || []).find((x) => Number(x.id) === Number(m[1])); if (!a) return fail(404, '活动不存在')
    const sc = D.signupsOf(a.id)
    return ok({ id: a.id, title: a.title, cover: a.cover, description: a.description, regionId: a.regionId, regionName: D.regionById(a.regionId)?.name || '校园', startTime: a.startTime, endTime: a.endTime, signupDeadline: a.signupDeadline, quota: a.quota, points: a.points, organizer: a.organizer, status: a.status, signupCount: sc, signedCount: sc, createTime: a.createTime, mySignup: D.mySignup(a.id, u?.id) })
  }
  if (method === 'post' && (m = path.match(/^\/api\/activity\/(\d+)\/signup$/))) {
    if (!u) return fail(401, '请先登录')
    const a = (D.seed.activities || []).find((x) => Number(x.id) === Number(m[1])); if (!a) return fail(404, '活动不存在')
    if (a.status !== 'SIGNUP') return fail(400, a.status === 'DRAFT' ? '活动尚未发布' : a.status === 'ONGOING' ? '活动进行中，报名已结束' : '活动已结束')
    if (D.mySignup(a.id, u.id) === 1) return fail(400, '已报名，无需重复报名')
    if (D.signupsOf(a.id) >= num(a.quota, 0)) return fail(400, '名额已满')
    const cur = D.now(); if (a.signupDeadline && cur > String(a.signupDeadline)) return fail(400, '报名已截止')
    D.state.signupDelta[a.id + ':' + u.id] = { status: 1, remark: String(body?.remark || '').slice(0, 100), signupTime: cur }
    D.save(); return ok(null)
  }
  if (method === 'delete' && (m = path.match(/^\/api\/activity\/(\d+)\/signup$/))) {
    if (!u) return fail(401, '请先登录')
    const a = (D.seed.activities || []).find((x) => Number(x.id) === Number(m[1])); if (!a) return fail(404, '活动不存在')
    if (D.mySignup(a.id, u.id) !== 1) return fail(400, '尚未报名该活动')
    if (a.status === 'ONGOING' || a.status === 'FINISHED') return fail(400, '活动已开始，无法取消报名')
    D.state.signupDelta[a.id + ':' + u.id] = { status: 0 }
    D.save(); return ok(null)
  }
  if (method === 'put' && (m = path.match(/^\/api\/activity\/(\d+)\/checkin$/))) {
    if (!u) return fail(401, '请先登录')
    const a = (D.seed.activities || []).find((x) => Number(x.id) === Number(m[1])); if (!a) return fail(404, '活动不存在')
    if (D.mySignup(a.id, u.id) !== 1) return fail(400, '请先报名再签到')
    if (a.status !== 'ONGOING') return fail(400, '当前不在活动进行中，无法签到')
    D.state.signupDelta[a.id + ':' + u.id] = Object.assign({}, D.state.signupDelta[a.id + ':' + u.id], { status: 2 })
    D.addPoints(D.userById(u.id) || u, num(a.points, 0)); D.save()
    return ok(null)
  }

  // ---------- 反馈 ----------
  if (method === 'post' && path === '/api/feedback') {
    if (!u) return fail(401, '请先登录')
    const content = String(body?.content || '').trim()
    if (content.length < 5) return fail(400, '反馈内容至少 5 个字')
    D.state.feedbacks.push({ id: (D.state.feedbacks.length || 0) + 1, userId: u.id, type: body?.type || 'SUGGEST', content, createTime: D.now() })
    D.save(); return ok(null)
  }

  return fail(404, '单机版未实现该接口：' + method.toUpperCase() + ' ' + path)
}

// ============ axios adapter ============
export async function localAdapter(config) {
  await D.init()
  const method = String(config.method || 'get').toLowerCase()
  let url = String(config.url || '')
  const query = Object.assign({}, config.params || {})
  const qi = url.indexOf('?')
  if (qi >= 0) {
    new URLSearchParams(url.slice(qi + 1)).forEach((v, k) => { if (query[k] === undefined) query[k] = v })
    url = url.slice(0, qi)
  }
  let body = config.data
  if (typeof body === 'string') { try { body = JSON.parse(body) } catch (e) { /* keep */ } }
  else if (body && typeof FormData !== 'undefined' && body instanceof FormData) { /* keep FormData */ }
  else if (body === undefined || body === null) { body = null }
  try {
    const res = await route(method, url, query, body)
    res.config = config
    return res
  } catch (e) {
    return { data: { code: 500, msg: '本机处理出错：' + (e?.message || e) }, status: 200, statusText: 'OK', headers: {}, config }
  }
}
