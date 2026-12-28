import { SEED } from './seed.js'

export const seed = {}
Object.keys(SEED).forEach((k) => { seed[k] = SEED[k] })

const STATE_KEY = 'ct_lite_state_v1'

export function defaultState() {
  return {
    usersExtra: [], pw: {}, userDelta: {}, deletedObs: [],
    obsExtra: [], imgStore: {}, imgSeq: 0,
    favDelta: {},        // userId -> [speciesId,...] 本机新增的收藏
    signupDelta: {},     // "actId:userId" -> {status, remark, signupTime}  status: 0 已取消 1 已报名 2 已签到
    sessions: [], messages: [],
    speciesViews: {}, noticeViews: {}, feedbacks: [],
    seq: { obs: 9000, session: 100, message: 1000, signup: 5000, user: 100 },
  }
}

export const state = defaultState()
let readyPromise = null
let saveTimer = null

function openDb() {
  return new Promise((res, rej) => {
    try {
      const r = indexedDB.open('ct_lite', 1)
      r.onupgradeneeded = () => { r.result.createObjectStore('kv') }
      r.onsuccess = () => res(r.result)
      r.onerror = () => rej(r.error)
    } catch (e) { rej(e) }
  })
}
async function idbGet(key) {
  try {
    const db = await openDb()
    return await new Promise((res) => {
      const g = db.transaction('kv', 'readonly').objectStore('kv').get(key)
      g.onsuccess = () => res(g.result || null)
      g.onerror = () => res(null)
    })
  } catch (e) { return null }
}
async function idbPut(key, val) {
  try {
    const db = await openDb()
    await new Promise((res) => {
      const tx = db.transaction('kv', 'readwrite')
      tx.objectStore('kv').put(val, key)
      tx.oncomplete = () => res(true)
      tx.onerror = () => res(false)
    })
  } catch (e) { try { uni.setStorageSync(key, JSON.stringify(val)) } catch (e2) { try { localStorage.setItem(key, JSON.stringify(val)) } catch (e3) { /* ignore */ } } }
}

export function save() {
  clearTimeout(saveTimer)
  saveTimer = setTimeout(() => { idbPut(STATE_KEY, JSON.parse(JSON.stringify(state))) }, 250)
}

export function init() {
  if (!readyPromise) {
    readyPromise = (async () => {
      let saved = await idbGet(STATE_KEY)
      if (!saved) {
        try {
          const s = uni.getStorageSync(STATE_KEY)
          if (s) saved = typeof s === 'string' ? JSON.parse(s) : s
        } catch (e) { /* ignore */ }
      }
      if (!saved) { try { const s = localStorage.getItem(STATE_KEY); if (s) saved = JSON.parse(s) } catch (e) { /* ignore */ } }
      if (saved && typeof saved === 'object') {
        const base = defaultState()
        Object.keys(base).forEach((k) => {
          if (saved[k] !== undefined && saved[k] !== null) {
            state[k] = (typeof base[k] === 'object' && !Array.isArray(base[k])) ? Object.assign(base[k], saved[k]) : saved[k]
          }
        })
      }
      return true
    })()
  }
  return readyPromise
}

export function now() {
  const d = new Date(); const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

export function stripHtml(s) { return String(s || '').replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim() }

export function currentUser() {
  try {
    const raw = uni.getStorageSync('ct_m_user')
    const u = raw ? (typeof raw === 'string' ? JSON.parse(raw) : raw) : null
    if (u && u.id) return u
  } catch (e) { /* ignore */ }
  try { const u = JSON.parse(localStorage.getItem('ct_m_user') || 'null'); if (u && u.id) return u } catch (e) { /* ignore */ }
  return null
}

export function allUsers() { return (seed.users || []).concat(state.usersExtra || []) }
export function userById(id) { return allUsers().find((u) => Number(u.id) === Number(id)) || null }
export function speciesById(id) { return (seed.species || []).find((s) => Number(s.id) === Number(id)) || null }
export function regionById(id) { return (seed.regions || []).find((r) => Number(r.id) === Number(id)) || null }
export function dictValue(type, label, dft = '') {
  const d = (seed.dicts || []).find((x) => x.dictType === type && x.dictLabel === label)
  return d ? d.dictValue : dft
}
export function dicts(type) { return (seed.dicts || []).filter((x) => x.dictType === type) }
export function publicUser(u) {
  if (!u) return null
  const delta = state.userDelta[u.id]
  const out = { ...u }
  delete out.password
  if (delta && delta.points !== undefined) out.points = delta.points
  return out
}
export function pointsOf(u) { const d = state.userDelta[u.id]; return u ? (d && d.points !== undefined ? d.points : Number(u.points || 0)) : 0 }
export function addPoints(u, n) { state.userDelta[u.id] = Object.assign({}, state.userDelta[u.id], { points: pointsOf(u) + n }); save() }

// ---------- 观测 ----------
export function allObs() {
  const extra = state.obsExtra || []
  const del = new Set((state.deletedObs || []).map(Number))
  return (seed.observations || []).concat(extra).filter((o) => !del.has(Number(o.id)))
}
export function imagesOf(obsId) {
  return (seed.obs_images || {})[String(obsId)] || (state.obsExtra || []).find((o) => Number(o.id) === Number(obsId))?.images || []
}
export function logsOf(obsId) {
  return (seed.obs_logs || {})[String(obsId)] || []
}
export function approvedCountBySpecies(speciesId) {
  let n = 0
  for (const o of allObs()) if (o.status === 'APPROVED' && Number(o.speciesId) === Number(speciesId)) n++
  return n
}
export function approvedCountByRegion(regionId) {
  let n = 0
  for (const o of allObs()) if (o.status === 'APPROVED' && Number(o.regionId) === Number(regionId)) n++
  return n
}

// ---------- 收藏 ----------
export function favSet(userId) {
  const s = new Set()
  for (const f of (seed.favorites || [])) if (Number(f.userId) === Number(userId)) s.add(Number(f.speciesId))
  for (const id of (state.favDelta[userId] || [])) s.add(Number(id))
  return s
}
export function favCountOf(speciesId) {
  let n = 0
  for (const f of (seed.favorites || [])) if (Number(f.speciesId) === Number(speciesId)) n++
  for (const uid of Object.keys(state.favDelta || {})) if ((state.favDelta[uid] || []).map(Number).includes(Number(speciesId))) n++
  return n
}

// ---------- 活动报名 ----------
export function signupsOf(activityId) {
  const act = (seed.activities || []).find((a) => Number(a.id) === Number(activityId))
  const base = Number(act?.signupCount || 0) - (seed.activity_signups || []).filter((s) => Number(s.activityId) === Number(activityId) && Number(s.status) === 1).length
  let n = Math.max(0, base)
  for (const s of (seed.activity_signups || [])) if (Number(s.activityId) === Number(activityId) && Number(s.status) === 1) n++
  for (const k of Object.keys(state.signupDelta || {})) {
    const [aid] = k.split(':')
    if (Number(aid) !== Number(activityId)) continue
    const d = state.signupDelta[k]
    const had = (seed.activity_signups || []).some((s) => Number(s.activityId) === Number(activityId) && Number(s.userId) === Number(k.split(':')[1]) && Number(s.status) === 1)
    if (d.status === 1 && !had) n++
    if (d.status === 0 && had) n--
  }
  return Math.max(0, n)
}
export function mySignup(activityId, userId) {
  if (!userId) return 0
  const d = state.signupDelta[activityId + ':' + userId]
  if (d) return d.status
  const s = (seed.activity_signups || []).find((x) => Number(x.activityId) === Number(activityId) && Number(x.userId) === Number(userId))
  return s ? Number(s.status || 1) : 0
}
