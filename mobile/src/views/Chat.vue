<template>
  <div class="chat-page">
    <header class="chat-head">
      <div class="ch-title">
        <b>AI 自然助手</b>
        <span class="chip">{{ sceneMeta.name }}</span>
      </div>
      <div class="ch-actions">
        <button class="ch-btn" @click="openHistory">历史</button>
        <button class="ch-btn primary" @click="newChat">新对话</button>
      </div>
    </header>
    <div class="scene-bar">
      <span v-for="s in scenes" :key="s.code" class="scene" :class="{ on: scene === s.code }" @click="switchScene(s.code)">{{ s.icon }} {{ s.name }}</span>
    </div>

    <div ref="msgBox" class="msg-area">
      <div v-if="!messages.length" class="welcome">
        <div class="wl-ico">{{ sceneMeta.icon }}</div>
        <h3>{{ sceneMeta.title }}</h3>
        <p>{{ sceneMeta.desc }}</p>
        <div class="prompts">
          <button v-for="p in sceneMeta.prompts" :key="p" class="prompt" @click="sendText(p)">{{ p }}</button>
        </div>
        <p class="wl-foot">基于本地大模型 + 物种图鉴检索增强生成，回答仅供参考</p>
      </div>

      <div v-for="(m, i) in messages" :key="m.id || i" class="msg" :class="m.role">
        <div class="avatar" v-if="m.role === 'assistant'">🦋</div>
        <div class="bubble-wrap">
          <div class="bubble" v-if="m.role === 'assistant'" v-html="render(m.content)"></div>
          <div class="bubble user-b" v-else>{{ m.content }}</div>
          <div class="msg-meta" v-if="m.role === 'assistant' && m.id && !m.pending">
            <span class="muted small">{{ m.fallback ? '离线模板回答' : (m.costMs ? '耗时 ' + m.costMs + ' ms' : '') }}</span>
            <button class="fb" :class="{ on: m.feedback === 1 }" @click="feedback(m, 1)">👍</button>
            <button class="fb" :class="{ on: m.feedback === -1 }" @click="feedback(m, -1)">👎</button>
          </div>
        </div>
        <div class="avatar me" v-if="m.role === 'user'">{{ (store.user?.nickname || '我')[0] }}</div>
      </div>

      <div v-if="sending" class="msg assistant">
        <div class="avatar">🦋</div>
        <div class="bubble typing"><i></i><i></i><i></i></div>
      </div>
    </div>

    <div class="input-bar">
      <textarea ref="inputRef" v-model="input" rows="1" maxlength="500" placeholder="问问物种知识、观测技巧…" @keydown.enter.exact.prevent="sendText(input)" @input="autoGrow"></textarea>
      <button class="send-btn" :disabled="sending || !input.trim()" @click="sendText(input)">发送</button>
    </div>

    <!-- 历史会话 -->
    <van-popup v-model:show="showHistory" position="bottom" round>
      <div class="sheet">
        <div class="sheet-title">历史会话</div>
        <div v-if="!sessions.length" class="empty-box"><div class="e-ico">🗂</div>暂无历史会话</div>
        <div class="his-item" v-for="s in sessions" :key="s.id" @click="openSession(s)">
          <div class="grow">
            <b class="ell">{{ s.title }}</b>
            <p class="muted small" style="margin:4px 0 0">{{ fmt(s.updateTime || s.createTime) }} · {{ s.messageCount || 0 }} 条消息</p>
          </div>
          <span class="chip">{{ sceneOf(s.scene).name }}</span>
        </div>
      </div>
    </van-popup>

    <TabBar :active="2" />
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { showToast } from 'vant'
import http from '../api'
import { store, fmt } from '../store'
import TabBar from '../components/TabBar.vue'

const route = useRoute()
const ALL_SCENES = [
  { code: 'GUIDE', name: '观测指引', icon: '🧭', title: '观测指引助手', desc: '解答平台使用、上报规范、积分规则与校园常见物种的观察方法。', prompts: ['如何提交一条观测记录？积分怎么获得？', '第一次去观鸟，需要准备什么？', '校园里哪些区域适合观察昆虫？'] },
  { code: 'SPECIES', name: '物种百科', icon: '🌿', title: '物种百科助手', desc: '结合图鉴知识库，介绍物种的形态特征、习性、分布与易混淆物种。', prompts: ['菜粉蝶有什么识别特征？和哪些物种容易混淆？', '校园常见的鸟类有哪些？怎么区分？', '雨后能在哪里找到真菌？观察时要注意什么？'] },
  { code: 'AUDIT', name: '审核辅助', icon: '⚖️', title: '审核辅助助手', desc: '面向审核专家：辅助判断记录真实性、置信度与描述规范性。', prompts: ['一条观测被判为高风险通常有哪些原因？', '物种名称与图片不符时应该如何处理？', '如何给观测者写一条清晰友好的驳回理由？'] }
]
const isExpert = computed(() => ['EXPERT', 'ADMIN'].includes(store.user?.role))
const scenes = computed(() => ALL_SCENES.filter((s) => s.code !== 'AUDIT' || isExpert.value))
const scene = ref('GUIDE')
const sceneMeta = computed(() => ALL_SCENES.find((s) => s.code === scene.value) || ALL_SCENES[0])
function sceneOf(code) { return ALL_SCENES.find((s) => s.code === code) || ALL_SCENES[0] }

const msgBox = ref()
const inputRef = ref()
const input = ref('')
const messages = ref([])
const sending = ref(false)
const sessionId = ref(null)
const sessions = ref([])
const showHistory = ref(false)

function render(text) {
  const esc = String(text || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  return esc
    .replace(/\*\*(.+?)\*\*/g, '<b>$1</b>')
    .replace(/^&gt;\s?(.+)$/gm, '<span class="ref">📎 $1</span>')
    .replace(/\n/g, '<br/>')
}
async function scrollBottom() {
  await nextTick()
  if (msgBox.value) msgBox.value.scrollTop = msgBox.value.scrollHeight
}
function autoGrow() {
  const el = inputRef.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = Math.min(96, el.scrollHeight) + 'px'
}
function switchScene(code) {
  if (sending.value) return
  scene.value = code
  newChat()
}
function newChat() {
  if (sending.value) return
  sessionId.value = null
  messages.value = []
  input.value = ''
}
async function loadSessions() {
  try { const r = await http.get('/api/chat/sessions', { silent: true }); sessions.value = r.data || [] } catch (e) { /* ignore */ }
}
async function openHistory() {
  await loadSessions()
  showHistory.value = true
}
async function openSession(s) {
  showHistory.value = false
  sessionId.value = s.id
  if (s.scene && scenes.value.some((x) => x.code === s.scene)) scene.value = s.scene
  try {
    const r = await http.get('/api/chat/messages', { params: { sessionId: s.id }, silent: true })
    messages.value = r.data || []
    scrollBottom()
  } catch (e) { /* ignore */ }
}
async function sendText(text) {
  const msg = String(text || '').trim()
  if (!msg || sending.value) return
  input.value = ''
  autoGrow()
  messages.value.push({ id: 'u-' + Date.now(), role: 'user', content: msg })
  sending.value = true
  scrollBottom()
  try {
    const r = await http.post('/api/chat/send', { sessionId: sessionId.value, message: msg, scene: scene.value }, { silent: true })
    const d = r.data || {}
    sessionId.value = d.sessionId || sessionId.value
    const refs = d.refs?.length ? '\n> 参考资料：' + d.refs.join('、') : ''
    messages.value.push({ id: 'tmp-' + Date.now(), role: 'assistant', content: (d.reply || '') + refs, costMs: d.costMs, fallback: d.fallback, feedback: 0 })
    // 回读服务端消息，拿到真实消息编号以支持点赞/点踩
    loadSessions()
    try {
      const mr = await http.get('/api/chat/messages', { params: { sessionId: sessionId.value }, silent: true })
      if (mr.data?.length) messages.value = mr.data
    } catch (e) { /* 保留本地消息 */ }
  } catch (e) {
    messages.value.push({ id: 'err-' + Date.now(), role: 'assistant', content: '抱歉，本次回答生成失败，请稍后再试，或换一种问法。', fallback: true, feedback: 0 })
  } finally {
    sending.value = false
    scrollBottom()
  }
}
async function feedback(m, v) {
  if (typeof m.id !== 'number') return
  const target = m.feedback === v ? 0 : v
  try {
    await http.post(`/api/chat/messages/${m.id}/feedback`, { feedback: target }, { silent: true })
    m.feedback = target
    showToast(target === 1 ? '感谢反馈' : target === -1 ? '已记录，我们会继续改进' : '已取消评价')
  } catch (e) { /* ignore */ }
}

onMounted(() => {
  loadSessions()
  const q = route.query.q
  const sc = route.query.scene
  if (typeof sc === 'string' && scenes.value.some((x) => x.code === sc)) scene.value = sc
  if (typeof q === 'string' && q) sendText(q)
})
</script>

<style scoped>
.chat-page { height: 100vh; padding-bottom: 56px; display: flex; flex-direction: column; background: var(--bg); box-sizing: border-box; }
.chat-head { display: flex; align-items: center; justify-content: space-between; padding: 12px 14px 8px; background: linear-gradient(150deg, #0f3b2d, #1b6b50); color: #fff; }
.ch-title { display: flex; align-items: center; gap: 8px; font-size: 17px; }
.ch-title .chip { background: rgba(255, 255, 255, .2); color: #fff; }
.ch-actions { display: flex; gap: 8px; }
.ch-btn { height: 30px; padding: 0 12px; border-radius: 15px; border: 1px solid rgba(255, 255, 255, .35); background: transparent; color: #fff; font-size: 12.5px; }
.ch-btn.primary { background: #f4c95d; border-color: #f4c95d; color: #3c2b00; font-weight: 700; }
.scene-bar { display: flex; gap: 8px; padding: 10px 14px; overflow-x: auto; background: #fff; border-bottom: 1px solid var(--line); scrollbar-width: none; }
.scene-bar::-webkit-scrollbar { display: none; }
.scene { flex: none; padding: 5px 12px; border-radius: 16px; font-size: 12.5px; background: #f1f6f3; color: var(--ink2); border: 1px solid transparent; }
.scene.on { background: var(--g-soft); color: var(--g); border-color: #bfe0d0; font-weight: 700; }
.msg-area { flex: 1; overflow-y: auto; padding: 14px 12px 8px; }
.welcome { text-align: center; padding: 26px 10px 10px; }
.wl-ico { font-size: 40px; }
.welcome h3 { margin: 8px 0 6px; font-size: 17px; }
.welcome p { margin: 0 auto; max-width: 300px; font-size: 12.5px; color: var(--ink3); line-height: 1.7; }
.prompts { display: flex; flex-direction: column; gap: 9px; margin: 18px 6px 0; }
.prompt { text-align: left; padding: 11px 14px; border-radius: 12px; border: 1px solid var(--line); background: #fff; color: var(--ink2); font-size: 13px; font-family: inherit; line-height: 1.5; }
.prompt:active { background: var(--g-soft); }
.wl-foot { margin-top: 18px !important; font-size: 11px !important; color: #a9b8b1 !important; }
.msg { display: flex; gap: 8px; margin-bottom: 14px; align-items: flex-start; }
.msg.user { flex-direction: row; justify-content: flex-end; }
.avatar { width: 30px; height: 30px; border-radius: 50%; background: var(--g-soft); display: flex; align-items: center; justify-content: center; font-size: 15px; flex: none; }
.avatar.me { background: #fdf3e1; font-size: 12.5px; font-weight: 700; color: #9a6410; }
.bubble-wrap { max-width: 78%; display: flex; flex-direction: column; }
.msg.user .bubble-wrap { align-items: flex-end; }
.bubble { background: #fff; border-radius: 4px 14px 14px 14px; padding: 10px 12px; font-size: 13.5px; line-height: 1.72; color: var(--ink); box-shadow: 0 4px 14px rgba(20, 60, 45, .05); word-break: break-word; }
.bubble :deep(b) { color: var(--g); }
.bubble :deep(.ref) { display: inline-block; font-size: 11.5px; color: var(--ink3); margin-top: 4px; }
.user-b { background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; border-radius: 14px 4px 14px 14px; box-shadow: none; white-space: pre-wrap; }
.msg-meta { display: flex; align-items: center; gap: 6px; margin-top: 4px; padding-left: 2px; }
.fb { border: none; background: transparent; font-size: 14px; padding: 2px 4px; border-radius: 8px; opacity: .55; }
.fb.on { opacity: 1; background: var(--g-soft); }
.typing { display: flex; gap: 4px; align-items: center; padding: 14px 16px; }
.typing i { width: 6px; height: 6px; border-radius: 50%; background: var(--g2); animation: blink 1.2s infinite ease-in-out; }
.typing i:nth-child(2) { animation-delay: .2s; }
.typing i:nth-child(3) { animation-delay: .4s; }
@keyframes blink { 0%, 80%, 100% { opacity: .25; transform: translateY(0); } 40% { opacity: 1; transform: translateY(-3px); } }
.input-bar { display: flex; align-items: flex-end; gap: 8px; padding: 8px 12px; background: #fff; border-top: 1px solid var(--line); }
.input-bar textarea { flex: 1; min-height: 38px; max-height: 96px; border: none; outline: none; resize: none; background: #f3f7f5; border-radius: 19px; padding: 9px 14px; font-family: inherit; font-size: 14px; line-height: 1.4; color: var(--ink); }
.send-btn { height: 38px; padding: 0 18px; border-radius: 19px; border: none; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-size: 14px; font-weight: 700; flex: none; }
.send-btn:disabled { opacity: .45; }
.his-item { display: flex; align-items: center; gap: 10px; padding: 12px 0; border-bottom: 1px solid var(--line); }
.his-item:last-child { border-bottom: none; }
</style>
