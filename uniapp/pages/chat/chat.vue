<template>
  <view class="chat-page">
    <view class="chat-head">
      <view class="ch-title">
        <text class="ch-name">AI 自然助手</text>
        <text class="chip ch-chip">{{ sceneMeta.name }}</text>
      </view>
      <view class="ch-actions">
        <view class="ch-btn" @click="openHistory">历史</view>
        <view class="ch-btn primary" @click="newChat">新对话</view>
      </view>
    </view>
    <scroll-view class="scene-bar" scroll-x :show-scrollbar="false">
      <view v-for="s in scenes" :key="s.code" class="scene" :class="{ on: scene === s.code }" @click="switchScene(s.code)">
        <text>{{ s.icon }} {{ s.name }}</text>
      </view>
    </scroll-view>

    <scroll-view class="msg-area" scroll-y :scroll-into-view="scrollId" :scroll-with-animation="true">
      <view v-if="!messages.length" class="welcome">
        <text class="wl-ico">{{ sceneMeta.icon }}</text>
        <text class="wl-title">{{ sceneMeta.title }}</text>
        <text class="wl-desc">{{ sceneMeta.desc }}</text>
        <view class="prompts">
          <view v-for="p in sceneMeta.prompts" :key="p" class="prompt" @click="sendText(p)">{{ p }}</view>
        </view>
        <text class="wl-foot">基于本地大模型 + 物种图鉴检索增强生成，回答仅供参考</text>
      </view>

      <view v-for="(m, i) in messages" :key="m.id || i" class="msg" :class="m.role">
        <view class="avatar" v-if="m.role === 'assistant'"><text>🦋</text></view>
        <view class="bubble-wrap">
          <view class="bubble" v-if="m.role === 'assistant'">
            <view v-html="renderText(m.content)"></view>
            <view class="b-imgs" v-if="bubbleImgs(m.content).length">
              <image v-for="u in bubbleImgs(m.content)" :key="u" class="b-img" :src="u" mode="widthFix" @click="previewImgs(m.content, u)" />
            </view>
          </view>
          <view class="bubble user-b" v-else><text>{{ m.content }}</text></view>
          <view class="msg-meta" v-if="m.role === 'assistant' && m.id && !m.pending">
            <text class="muted small">{{ m.fallback ? '离线模板回答' : (m.costMs ? '耗时 ' + m.costMs + ' ms' : '') }}</text>
            <view class="fb" :class="{ on: m.feedback === 1 }" @click="feedback(m, 1)">👍</view>
            <view class="fb" :class="{ on: m.feedback === -1 }" @click="feedback(m, -1)">👎</view>
          </view>
        </view>
        <view class="avatar me" v-if="m.role === 'user'"><text>{{ (store.user?.nickname || '我')[0] }}</text></view>
      </view>

      <view v-if="sending" class="msg assistant">
        <view class="avatar"><text>🦋</text></view>
        <view class="bubble typing"><view class="dot d1"></view><view class="dot d2"></view><view class="dot d3"></view></view>
      </view>
      <view id="msg-end" class="msg-end"></view>
    </scroll-view>

    <view class="input-bar">
      <textarea class="ch-input" v-model="input" auto-height :maxlength="500" placeholder="问问物种知识、观测技巧…" placeholder-style="color:#9fb0a8" />
      <view class="send-btn" :class="{ disabled: sending || !input.trim() }" @click="sendText(input)">发送</view>
    </view>

    <!-- 历史会话 -->
    <view class="mask" v-if="showHistory" @click="showHistory = false">
      <view class="sheet" @click.stop>
        <view class="sheet-title">历史会话</view>
        <view v-if="!sessions.length" class="empty-box"><view class="e-ico">🗂</view>暂无历史会话</view>
        <view class="his-item" v-for="s in sessions" :key="s.id" @click="openSession(s)">
          <view class="grow">
            <text class="his-title">{{ s.title }}</text>
            <text class="muted small his-meta">{{ fmt(s.updateTime || s.createTime) }} · {{ s.messageCount || 0 }} 条消息</text>
          </view>
          <text class="chip">{{ sceneOf(s.scene).name }}</text>
        </view>
      </view>
    </view>

    <TabBar :active="2" />
  </view>
</template>

<script setup>
import { computed, nextTick, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http from '../../common/http'
import { store, fmt, renderRich, imgUrl } from '../../common/store'
import { toast } from '../../common/nav'
import TabBar from '../../components/TabBar.vue'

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

const input = ref('')
const messages = ref([])
const sending = ref(false)
const sessionId = ref(null)
const sessions = ref([])
const showHistory = ref(false)
const scrollId = ref('')

function renderText(text) {
  const clean = String(text || '').replace(/!\[[^\]]*\]\([^)\s]+\)/g, '').replace(/\n{3,}/g, '\n\n').trim()
  return renderRich(clean)
}
function bubbleImgs(text) {
  const urls = []
  const re = /!\[[^\]]*\]\(([^)\s]+)\)/g
  let mm
  const s = String(text || '')
  while ((mm = re.exec(s))) urls.push(imgUrl(mm[1]))
  return urls
}
function previewImgs(text, cur) {
  uni.previewImage({ urls: bubbleImgs(text), current: cur })
}
function scrollBottom() {
  scrollId.value = ''
  nextTick(() => { setTimeout(() => { scrollId.value = 'msg-end' }, 30) })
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
  messages.value.push({ id: 'u-' + Date.now(), role: 'user', content: msg })
  sending.value = true
  scrollBottom()
  try {
    const r = await http.post('/api/chat/send', { sessionId: sessionId.value, message: msg, scene: scene.value }, { silent: true, timeout: 180000 })
    const d = r.data || {}
    sessionId.value = d.sessionId || sessionId.value
    const refs = d.refs && d.refs.length ? '\n> 参考资料：' + d.refs.join('、') : ''
    messages.value.push({ id: 'tmp-' + Date.now(), role: 'assistant', content: (d.reply || '') + refs, costMs: d.costMs, fallback: d.fallback, feedback: 0 })
    // 回读服务端消息，拿到真实消息编号以支持点赞/点踩
    loadSessions()
    try {
      const mr = await http.get('/api/chat/messages', { params: { sessionId: sessionId.value }, silent: true })
      if (mr.data && mr.data.length) messages.value = mr.data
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
    toast(target === 1 ? '感谢反馈' : target === -1 ? '已记录，我们会继续改进' : '已取消评价')
  } catch (e) { /* ignore */ }
}

onLoad((q) => {
  if (!uni.getStorageSync('ct_m_token')) { uni.reLaunch({ url: '/pages/login/login' }); return }
  loadSessions()
  const sc = q && q.scene
  if (typeof sc === 'string' && scenes.value.some((x) => x.code === sc)) scene.value = sc
  const text = q && q.q
  if (typeof text === 'string' && text) sendText(decodeURIComponent(text))
})
</script>

<style scoped>
.chat-page { height: 100vh; padding-bottom: 56px; display: flex; flex-direction: column; background: var(--bg); box-sizing: border-box; overflow: hidden; }
.chat-head { display: flex; align-items: center; justify-content: space-between; padding: 12px 14px 8px; padding-top: calc(12px + var(--status-bar-height)); background: linear-gradient(150deg, #0f3b2d, #1b6b50); color: #fff; flex: none; }
.ch-title { display: flex; align-items: center; gap: 8px; font-size: 17px; }
.ch-name { font-weight: 700; }
.ch-chip { background: rgba(255, 255, 255, .2); color: #fff; }
.ch-actions { display: flex; gap: 8px; }
.ch-btn { height: 30px; padding: 0 12px; border-radius: 15px; border: 1px solid rgba(255, 255, 255, .35); color: #fff; font-size: 12.5px; display: flex; align-items: center; }
.ch-btn.primary { background: #f4c95d; border-color: #f4c95d; color: #3c2b00; font-weight: 700; }
.scene-bar { display: flex; white-space: nowrap; padding: 10px 14px; background: #fff; border-bottom: 1px solid var(--line); flex: none; }
.scene { display: inline-flex; align-items: center; flex: none; padding: 5px 12px; border-radius: 16px; font-size: 12.5px; background: #f1f6f3; color: var(--ink2); border: 1px solid transparent; margin-right: 8px; }
.scene.on { background: var(--g-soft); color: var(--g); border-color: #bfe0d0; font-weight: 700; }
.msg-area { flex: 1; height: 0; padding: 14px 12px 8px; box-sizing: border-box; }
.welcome { text-align: center; padding: 26px 10px 10px; }
.wl-ico { display: block; font-size: 40px; }
.wl-title { display: block; margin: 8px 0 6px; font-size: 17px; font-weight: 700; }
.wl-desc { display: block; margin: 0 auto; max-width: 300px; font-size: 12.5px; color: var(--ink3); line-height: 1.7; }
.prompts { display: flex; flex-direction: column; gap: 9px; margin: 18px 6px 0; }
.prompt { text-align: left; padding: 11px 14px; border-radius: 12px; border: 1px solid var(--line); background: #fff; color: var(--ink2); font-size: 13px; line-height: 1.5; }
.prompt:active { background: var(--g-soft); }
.wl-foot { display: block; margin-top: 18px; font-size: 11px; color: #a9b8b1; }
.msg { display: flex; gap: 8px; margin-bottom: 14px; align-items: flex-start; }
.msg.user { flex-direction: row; justify-content: flex-end; }
.avatar { width: 30px; height: 30px; border-radius: 50%; background: var(--g-soft); display: flex; align-items: center; justify-content: center; font-size: 15px; flex: none; }
.avatar.me { background: #fdf3e1; font-size: 12.5px; font-weight: 700; color: #9a6410; }
.bubble-wrap { max-width: 78%; display: flex; flex-direction: column; }
.msg.user .bubble-wrap { align-items: flex-end; }
.bubble { background: #fff; border-radius: 4px 14px 14px 14px; padding: 10px 12px; font-size: 13.5px; line-height: 1.72; color: var(--ink); box-shadow: 0 4px 14px rgba(20, 60, 45, .05); word-break: break-word; }
.b-imgs { margin-top: 4px; }
.b-img { width: 100%; border-radius: 10px; display: block; background: #eef3f0; margin-top: 4px; }
.user-b { background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; border-radius: 14px 4px 14px 14px; box-shadow: none; white-space: pre-wrap; }
.msg-meta { display: flex; align-items: center; gap: 6px; margin-top: 4px; padding-left: 2px; }
.fb { font-size: 14px; padding: 2px 4px; border-radius: 8px; opacity: .55; }
.fb.on { opacity: 1; background: var(--g-soft); }
.typing { display: flex; gap: 4px; align-items: center; padding: 14px 16px; }
.dot { width: 6px; height: 6px; border-radius: 50%; background: var(--g2); animation: blink 1.2s infinite ease-in-out; }
.d2 { animation-delay: .2s; } .d3 { animation-delay: .4s; }
@keyframes blink { 0%, 80%, 100% { opacity: .25; transform: translateY(0); } 40% { opacity: 1; transform: translateY(-3px); } }
.msg-end { height: 2px; }
.input-bar { display: flex; align-items: flex-end; gap: 8px; padding: 8px 12px; background: #fff; border-top: 1px solid var(--line); flex: none; }
.ch-input { flex: 1; min-height: 38px; max-height: 96px; background: #f3f7f5; border-radius: 19px; padding: 9px 14px; font-size: 14px; line-height: 20px; color: var(--ink); }
.send-btn { height: 38px; padding: 0 18px; border-radius: 19px; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-size: 14px; font-weight: 700; flex: none; display: flex; align-items: center; }
.send-btn.disabled { opacity: .45; }
.his-item { display: flex; align-items: center; gap: 10px; padding: 12px 0; border-bottom: 1px solid var(--line); }
.his-item:last-child { border-bottom: none; }
.his-title { display: block; font-weight: 700; font-size: 14px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.his-meta { display: block; margin-top: 4px; }
</style>
