<template>
  <div class="page chat-page">
    <div class="chat-wrap">
      <!-- 会话列表 -->
      <aside class="sessions card">
        <el-button type="primary" class="new-btn" @click="newSession"><el-icon style="margin-right:4px"><Plus /></el-icon>新建对话</el-button>
        <div class="sec-label">最近会话</div>
        <div class="sess-list">
          <div v-for="s in sessions" :key="s.id" class="sess" :class="{ active: s.id === sessionId }" @click="openSession(s.id)">
            <div class="sess-ico">{{ sceneIcon(s.scene) }}</div>
            <div class="sess-main">
              <b class="ellipsis">{{ s.title }}</b>
              <span class="muted small">{{ s.messageCount }} 条消息 · {{ shortTime(s.updateTime) }}</span>
            </div>
            <el-icon class="sess-del" @click.stop="removeSession(s)"><Delete /></el-icon>
          </div>
          <el-empty v-if="!sessions.length" description="还没有会话" :image-size="60" />
        </div>
        <div class="tips">
          <b>可以这样问</b>
          <span>“菜粉蝶和宽边黄粉蝶怎么区分？”</span>
          <span>“雨后草坪上常见的真菌有哪些？”</span>
          <span>“提交观测时描述应该写哪些内容？”</span>
        </div>
      </aside>

      <!-- 对话主区 -->
      <main class="chat-main card">
        <div class="chat-head">
          <div class="bot">
            <div class="bot-ava">🦉</div>
            <div>
              <b>虫鸣鸟迹 · 生态助手</b>
              <span class="muted small">{{ modelText }}</span>
            </div>
          </div>
          <div class="scene-tabs">
            <button v-for="s in scenes" :key="s.code" class="scene-btn" :class="{ active: scene === s.code }" @click="scene = s.code">
              <span>{{ s.icon }}</span>{{ s.name }}
            </button>
          </div>
        </div>

        <div ref="msgBox" class="msg-box">
          <!-- 欢迎区 -->
          <div v-if="!messages.length && !sending" class="welcome">
            <div class="w-ico">{{ sceneIcon(scene) }}</div>
            <h3>{{ sceneTitle }}</h3>
            <p class="muted">{{ sceneDesc }}</p>
            <div class="prompts">
              <div v-for="(p, i) in prompts" :key="i" class="prompt" @click="sendText(p)">{{ p }}</div>
            </div>
            <div class="w-note muted small">回答由本地部署的大模型生成，已结合物种知识库检索增强；涉及物种保护与鉴定的结论请以专家审核为准。</div>
          </div>

          <template v-for="(m, i) in messages" :key="m.id || i">
            <div class="msg" :class="m.role">
              <div class="msg-ava">{{ m.role === 'user' ? '我' : '🦉' }}</div>
              <div class="msg-body">
                <div class="bubble" v-html="render(m.content)" @click="onBubbleClick"></div>
                <div class="msg-foot">
                  <span v-if="m.role === 'assistant' && m.costMs" class="muted small">用时 {{ m.costMs }} ms</span>
                  <span v-if="m.role === 'assistant' && m.feedback" :class="m.feedback > 0 ? 'good' : 'bad'" class="small">{{ m.feedback > 0 ? '已标记为有帮助' : '已标记为需改进' }}</span>
                  <template v-if="m.role === 'assistant' && m.id">
                    <span class="fb" :class="{ on: m.feedback === 1 }" title="有帮助" @click="feedback(m, 1)">👍</span>
                    <span class="fb" :class="{ on: m.feedback === -1 }" title="需改进" @click="feedback(m, -1)">👎</span>
                  </template>
                  <span v-if="m.role === 'assistant' && m.fallback" class="tag-soft" style="background:#fdf3e1;color:#9a6410">兜底回复</span>
                </div>
              </div>
            </div>
          </template>

          <div v-if="sending" class="msg assistant">
            <div class="msg-ava">🦉</div>
            <div class="msg-body"><div class="bubble typing"><i></i><i></i><i></i><span class="muted small">正在检索物种资料并思考…</span></div></div>
          </div>
        </div>

        <div class="composer">
          <el-input v-model="input" type="textarea" :autosize="{ minRows: 1, maxRows: 4 }" resize="none" maxlength="500" :placeholder="`向生态助手提问（${sceneName}）… Enter 发送，Shift+Enter 换行`" @keydown="onKey" />
          <el-button type="primary" class="send-btn" :loading="sending" :disabled="!input.trim()" @click="sendText(input)">
            <el-icon v-if="!sending"><Promotion /></el-icon><span style="margin-left:4px">发送</span>
          </el-button>
        </div>
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { chatApi, statsApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { shortTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const store = useUserStore()

const sessions = ref([])
const sessionId = ref(null)
const messages = ref([])
const input = ref('')
const sending = ref(false)
const scene = ref('GUIDE')
const msgBox = ref()
const modelText = ref('本地大模型 · 检索增强')

const allScenes = [
  { code: 'GUIDE', name: '观测指引', icon: '🧭', title: '观测指引助手', desc: '解答平台使用、上报规范、积分规则与校园常见物种的观察方法。', prompts: ['如何提交一条观测记录？积分怎么获得？', '第一次去观鸟，需要准备什么？', '校园里哪些区域适合观察昆虫？'] },
  { code: 'SPECIES', name: '物种百科', icon: '🌿', title: '物种百科助手', desc: '结合图鉴知识库，介绍物种的形态特征、习性、分布与易混淆物种。', prompts: ['菜粉蝶有什么识别特征？和哪些物种容易混淆？', '校园常见的鸟类有哪些？怎么区分？', '雨后能在哪里找到真菌？观察时要注意什么？'] },
  { code: 'AUDIT', name: '审核辅助', icon: '⚖️', title: '审核辅助助手', desc: '面向审核专家：辅助判断记录真实性、置信度与描述规范性。', prompts: ['一条观测被判为高风险通常有哪些原因？', '物种名称与图片不符时应该如何处理？', '如何给观测者写一条清晰友好的驳回理由？'] }
]
const scenes = computed(() => (store.isExpert ? allScenes : allScenes.filter((s) => s.code !== 'AUDIT')))
const sceneName = computed(() => allScenes.find((s) => s.code === scene.value)?.name || '观测指引')
const sceneTitle = computed(() => allScenes.find((s) => s.code === scene.value)?.title || '')
const sceneDesc = computed(() => allScenes.find((s) => s.code === scene.value)?.desc || '')
const prompts = computed(() => allScenes.find((s) => s.code === scene.value)?.prompts || [])

function sceneIcon(s) { return allScenes.find((x) => x.code === s)?.icon || '💬' }

function render(text) {
  const esc = String(text || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  return esc
    .replace(/!\[([^\]]*)\]\(([^)\s]+)\)/g, (m, alt, url) => {
      const clean = url.replace(/&amp;/g, '&')
      const u = /^(https?:|data:|\/)/.test(clean) ? clean : '/' + clean
      return '<img src="' + u + '" alt="' + alt + '" title="点击在新窗口查看大图" style="display:block;max-width:360px;width:100%;border-radius:12px;margin:8px 0;cursor:zoom-in;background:#f0f5f2;object-fit:cover"/>'
    })
    .replace(/\*\*(.+?)\*\*/g, '<b>$1</b>')
    .replace(/(^|\n)[-•]\s?(.+)/g, '$1· $2')
    .replace(/\n/g, '<br/>')
}
function onBubbleClick(e) {
  const t = e && e.target
  if (t && String(t.tagName || '').toLowerCase() === 'img' && t.src) window.open(t.src, '_blank')
}

async function scrollBottom() {
  await nextTick()
  if (msgBox.value) msgBox.value.scrollTop = msgBox.value.scrollHeight
}

async function loadSessions() {
  try { const r = await chatApi.sessions(); sessions.value = r.data || [] } catch (e) { /* ignore */ }
}
async function openSession(id) {
  sessionId.value = id
  try {
    const r = await chatApi.messages(id)
    messages.value = r.data || []
    const s = sessions.value.find((x) => x.id === id)
    if (s?.scene) scene.value = s.scene === 'AUDIT' && !store.isExpert ? 'GUIDE' : s.scene
    scrollBottom()
  } catch (e) { /* ignore */ }
}
function newSession() {
  sessionId.value = null
  messages.value = []
  input.value = ''
}

async function sendText(text) {
  const msg = String(text || '').trim()
  if (!msg || sending.value) return
  input.value = ''
  messages.value.push({ id: 'tmp-' + Date.now(), role: 'user', content: msg })
  sending.value = true
  scrollBottom()
  try {
    const r = await chatApi.send({ sessionId: sessionId.value, message: msg, scene: scene.value })
    const d = r.data
    sessionId.value = d.sessionId
    const refs = d.refs?.length ? `\n\n> 参考资料：${d.refs.join('、')}` : ''
    messages.value.push({ id: 'a-' + Date.now(), role: 'assistant', content: d.reply + refs, costMs: d.costMs, fallback: d.fallback, feedback: 0 })
    if (!sessions.value.find((s) => s.id === d.sessionId)) loadSessions()
  } catch (e) {
    messages.value.push({ id: 'a-' + Date.now(), role: 'assistant', content: '抱歉，本次回答生成失败，请稍后再试或换一种问法。', feedback: 0, fallback: true })
  } finally {
    sending.value = false
    scrollBottom()
  }
}

function onKey(e) {
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) { e.preventDefault(); sendText(input.value) }
}

async function feedback(m, v) {
  const target = m.feedback === v ? 0 : v
  try {
    await chatApi.feedback(m.id, target)
    m.feedback = target
  } catch (e) { /* ignore */ }
}
async function removeSession(s) {
  await ElMessageBox.confirm(`删除会话「${s.title}」？`, '提示', { type: 'warning' })
  try {
    await chatApi.remove(s.id)
    ElMessage.success('会话已删除')
    if (sessionId.value === s.id) newSession()
    loadSessions()
  } catch (e) { /* ignore */ }
}

onMounted(async () => {
  await loadSessions()
  try {
    const r = await statsApi.overview()
    void r
  } catch (e) { /* ignore */ }
  const q = route.query.q
  const sc = route.query.scene
  if (typeof sc === 'string' && allScenes.some((s) => s.code === sc)) scene.value = sc
  if (typeof q === 'string' && q) {
    sendText(q)
    router.replace({ path: '/chat' })
  } else if (sessions.value.length) {
    openSession(sessions.value[0].id)
  }
})
</script>

<style scoped>
.chat-page { height: 100%; }
.chat-wrap { display: grid; grid-template-columns: 270px 1fr; gap: 16px; height: calc(100vh - 60px - 48px); min-height: 560px; }
.sessions { display: flex; flex-direction: column; padding: 14px; overflow: hidden; }
.new-btn { width: 100%; height: 38px; font-weight: 600; }
.sec-label { font-size: 12px; color: var(--ct-ink-3); margin: 14px 4px 8px; }
.sess-list { flex: 1; overflow: auto; display: flex; flex-direction: column; gap: 6px; }
.sess { display: flex; align-items: center; gap: 8px; padding: 9px 8px; border-radius: 10px; cursor: pointer; position: relative; }
.sess:hover { background: var(--ct-green-soft); }
.sess.active { background: #e6f3ec; }
.sess-ico { width: 28px; height: 28px; border-radius: 9px; background: #fff; display: flex; align-items: center; justify-content: center; font-size: 14px; flex-shrink: 0; }
.sess-main { flex: 1; min-width: 0; display: flex; flex-direction: column; line-height: 1.35; }
.sess-main b { font-size: 13px; }
.sess-del { color: #b4c2bc; opacity: 0; transition: opacity .15s; }
.sess:hover .sess-del { opacity: 1; }
.sess-del:hover { color: #d9534f; }
.tips { border-top: 1px dashed var(--ct-line); margin-top: 8px; padding-top: 10px; display: flex; flex-direction: column; gap: 5px; font-size: 12px; color: var(--ct-ink-2); }
.tips b { font-size: 12px; color: var(--ct-ink-3); font-weight: 600; }
.tips span { background: #f6faf8; border-radius: 8px; padding: 5px 8px; line-height: 1.45; cursor: default; }

.chat-main { display: flex; flex-direction: column; padding: 0; overflow: hidden; }
.chat-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 12px 18px; border-bottom: 1px solid var(--ct-line); flex-wrap: wrap; }
.bot { display: flex; align-items: center; gap: 10px; }
.bot-ava { width: 38px; height: 38px; border-radius: 12px; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); display: flex; align-items: center; justify-content: center; font-size: 20px; }
.bot b { display: block; font-size: 14px; }
.bot span { display: block; font-size: 11.5px; }
.scene-tabs { display: flex; gap: 6px; background: #f3f7f5; padding: 4px; border-radius: 12px; }
.scene-btn { border: none; background: transparent; padding: 6px 12px; border-radius: 9px; cursor: pointer; font-size: 12.5px; color: var(--ct-ink-2); display: flex; align-items: center; gap: 4px; font-family: inherit; }
.scene-btn.active { background: #fff; color: var(--ct-green-dark); font-weight: 700; box-shadow: 0 2px 8px rgba(20, 80, 60, .08); }

.msg-box { flex: 1; overflow-y: auto; padding: 20px 22px; background: linear-gradient(180deg, #fafcfb, #f5f9f7); }
.welcome { max-width: 640px; margin: 34px auto 0; text-align: center; }
.w-ico { font-size: 44px; margin-bottom: 6px; }
.welcome h3 { margin: 0 0 6px; font-size: 20px; }
.welcome p { margin: 0 0 18px; font-size: 13px; line-height: 1.7; }
.prompts { display: grid; gap: 8px; }
.prompt { background: #fff; border: 1px solid var(--ct-line); border-radius: 12px; padding: 11px 14px; font-size: 13px; cursor: pointer; text-align: left; transition: all .15s; }
.prompt:hover { border-color: #8fd0b3; background: var(--ct-green-soft); transform: translateY(-1px); }
.w-note { margin-top: 18px; line-height: 1.6; }

.msg { display: flex; gap: 10px; margin-bottom: 16px; align-items: flex-start; }
.msg.user { flex-direction: row-reverse; }
.msg-ava { width: 34px; height: 34px; border-radius: 11px; display: flex; align-items: center; justify-content: center; font-size: 15px; flex-shrink: 0; background: #fff; border: 1px solid var(--ct-line); }
.msg.user .msg-ava { background: linear-gradient(135deg, #3b82c4, #2f6fb0); color: #fff; border: none; font-size: 13px; font-weight: 700; }
.msg-body { max-width: 76%; display: flex; flex-direction: column; gap: 4px; }
.msg.user .msg-body { align-items: flex-end; }
.bubble { background: #fff; border: 1px solid var(--ct-line); border-radius: 4px 14px 14px 14px; padding: 11px 14px; font-size: 13.5px; line-height: 1.85; color: #263832; box-shadow: 0 2px 8px rgba(20, 80, 60, .04); word-break: break-word; }
.msg.user .bubble { background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; border: none; border-radius: 14px 4px 14px 14px; }
.msg-foot { display: flex; align-items: center; gap: 8px; }
.fb { cursor: pointer; opacity: .45; transition: opacity .15s, transform .15s; font-size: 13px; }
.fb:hover { opacity: .9; transform: scale(1.1); }
.fb.on { opacity: 1; }
.msg-foot .good { color: #2f9e6e; }
.msg-foot .bad { color: #c07a12; }
.bubble.typing { display: flex; align-items: center; gap: 5px; }
.bubble.typing i { width: 6px; height: 6px; border-radius: 50%; background: #7fbfa4; animation: blink 1.2s infinite both; }
.bubble.typing i:nth-child(2) { animation-delay: .2s; }
.bubble.typing i:nth-child(3) { animation-delay: .4s; }
.bubble.typing span { margin-left: 6px; }
@keyframes blink { 0%, 80%, 100% { opacity: .25; transform: translateY(0); } 40% { opacity: 1; transform: translateY(-3px); } }

.composer { display: flex; gap: 10px; padding: 12px 16px; border-top: 1px solid var(--ct-line); background: #fff; align-items: flex-end; }
.composer .el-textarea { flex: 1; }
.composer :deep(.el-textarea__inner) { border-radius: 12px; padding: 9px 12px; font-size: 13.5px; line-height: 1.6; }
.send-btn { height: 38px; padding: 0 16px; font-weight: 600; }

@media (max-width: 1100px) { .chat-wrap { grid-template-columns: 1fr; } .sessions { display: none; } }
</style>
