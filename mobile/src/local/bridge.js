// 端侧原生桥接：安卓 WebView 注入 window.CtNative（ONNX 图像识别 + llama.cpp 大模型）
// 桌面浏览器预览时无原生桥，调用方自动走规则兜底
export function native() {
  return typeof window !== 'undefined' ? window.CtNative || null : null
}

export function hasNative() { return !!native() }

export function classify(dataUrl) {
  const b = native()
  if (!b || !b.classify) return null
  try {
    const raw = b.classify(dataUrl)
    return typeof raw === 'string' ? JSON.parse(raw) : raw
  } catch (e) {
    return { ok: false, error: String(e) }
  }
}

export function chat(messages, maxTokens = 380) {
  const b = native()
  if (!b || !b.chat) return { ok: false, error: 'no-bridge' }
  try {
    const raw = b.chat(JSON.stringify(messages), maxTokens)
    return typeof raw === 'string' ? JSON.parse(raw) : raw
  } catch (e) {
    return { ok: false, error: String(e) }
  }
}

export function modelStatus() {
  const b = native()
  if (!b || !b.modelStatus) return { installed: false, ready: false, bridge: false }
  try {
    const raw = b.modelStatus()
    return typeof raw === 'string' ? JSON.parse(raw) : raw
  } catch (e) {
    return { installed: false, ready: false, error: String(e) }
  }
}
