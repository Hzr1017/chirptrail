// 运行配置：离线（单机）模式 / 联网模式
// - 联网模式：调用 Spring Servlet 后端 REST 接口（默认 http://127.0.0.1:8080，可在登录页修改）
// - 离线模式：不依赖后端，使用内置种子数据 + 本机存储 + 规则兜底 AI；若运行在安卓单机版外壳中还会自动接入端侧模型
const LOCAL_KEY = 'ct_uni_local'
const BASE_KEY = 'ct_uni_api_base'

export function hasNativeBridge() {
  try { return typeof window !== 'undefined' && !!window.CtNative } catch (e) { return false }
}

export function isLocal() {
  if (hasNativeBridge()) return true
  if (isLocalFlagFromEnv()) return true
  try {
    const v = localStorage.getItem(LOCAL_KEY)
    if (v !== null) return v === '1'
  } catch (e) { return false }
  // App 端首次安装未显式选择时默认离线单机（开箱即用）；H5 默认联网模式
  // #ifdef APP-PLUS
  return true
  // #endif
  return false
}

export function setLocal(v) {
  try { localStorage.setItem(LOCAL_KEY, v ? '1' : '0') } catch (e) { /* ignore */ }
}

export function apiBase() {
  try {
    const s = localStorage.getItem(BASE_KEY)
    if (s !== null) return s.replace(/\/+$/, '')
  } catch (e) { /* ignore */ }
  return 'http://127.0.0.1:8080'
}

export function setApiBase(v) {
  try { localStorage.setItem(BASE_KEY, String(v || '').trim().replace(/\/+$/, '')) } catch (e) { /* ignore */ }
}

export function isLocalFlagFromEnv() {
  // 兼容单机版打包时通过环境变量强制的离线模式
  try { return String(import.meta.env.VITE_LOCAL || '') === '1' } catch (e) { return false }
}
