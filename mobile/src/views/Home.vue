<template>
  <div class="page home">
    <header class="hero-head">
      <div class="hh-row">
        <div>
          <p class="hh-hi">{{ greet }}，{{ store.user?.nickname || '观测员' }}</p>
          <p class="hh-sub">今天也在校园里发现一点自然的美好吧</p>
        </div>
        <div class="hh-avatar" @click="router.push('/mine')">{{ (store.user?.nickname || '观')[0] }}</div>
      </div>
      <div class="hh-chips">
        <span class="chip white">{{ roleCn }}</span>
        <span class="chip white">积分 {{ store.user?.points ?? 0 }}</span>
        <span class="chip white">{{ today }}</span>
      </div>
    </header>

    <section class="quick card">
      <div v-for="q in quicks" :key="q.text" class="q-item" @click="router.push(q.to)">
        <span class="q-ico" :style="{ background: q.bg, color: q.color }">{{ q.ico }}</span>
        <b>{{ q.text }}</b>
        <i class="muted small">{{ q.sub }}</i>
      </div>
    </section>

    <!-- AI 每日贴士 -->
    <section class="card tip-card" v-if="tip">
      <div class="tip-head"><span>🌿</span><b>AI 自然贴士</b><span class="chip gold">每日更新</span></div>
      <p class="tip-text">{{ tip }}</p>
    </section>

    <!-- 我的观测数据 -->
    <section class="card" v-if="my">
      <div class="sec-title" style="margin-top:0">
        <b>我的观测</b>
        <span @click="router.push('/my-obs')">全部记录 ›</span>
      </div>
      <div class="mini-stats">
        <div class="ms" @click="router.push('/my-obs')"><b>{{ my.total }}</b><span>全部</span></div>
        <div class="ms ok" @click="router.push('/my-obs')"><b>{{ my.approved }}</b><span>已通过</span></div>
        <div class="ms warn" @click="router.push('/my-obs')"><b>{{ my.pending }}</b><span>待审核</span></div>
        <div class="ms gold" @click="router.push('/mine')"><b>{{ my.points ?? store.user?.points ?? 0 }}</b><span>积分</span></div>
      </div>
    </section>

    <!-- 最新通过观测 -->
    <div class="sec-title"><b>最新观测</b><span @click="router.push('/species')">物种图鉴 ›</span></div>
    <div class="obs-scroll" v-if="recent.length">
      <div class="obs-card" v-for="o in recent" :key="o.id">
        <div class="obs-img"><img class="img" :src="imgUrl(o.cover || o.speciesCover)" alt="" @error="hide" /></div>
        <b class="ell">{{ o.speciesName || o.proposedName }}</b>
        <span class="muted small ell">{{ o.regionName || '校园' }}</span>
        <span class="muted small ell">{{ who(o) }} · {{ fmtDay(o.observedAt) }}</span>
      </div>
    </div>
    <div class="empty-box" v-else><div class="e-ico">🔍</div>还没有观测，快去做第一个发现者</div>

    <!-- 报名中的活动 -->
    <template v-if="acts.length">
      <div class="sec-title"><b>近期活动</b><span @click="router.push('/activities')">全部活动 ›</span></div>
      <div class="card act-card" v-for="a in acts" :key="a.id" @click="router.push('/activity/' + a.id)">
        <div class="act-cover"><img class="img" :src="imgUrl(a.cover)" alt="" @error="hide" /></div>
        <div class="grow">
          <b class="ell">{{ a.title }}</b>
          <p class="muted small ell" style="margin:6px 0">{{ fmt(a.startTime).slice(5) }} · {{ a.regionName || '校园' }}</p>
          <span class="chip gold">+{{ a.points || 0 }} 积分</span>
          <span class="chip" style="margin-left:6px">{{ a.signupCount ?? 0 }} 人已报名</span>
        </div>
      </div>
    </template>

    <!-- 公告 -->
    <template v-if="notices.length">
      <div class="sec-title"><b>校园公告</b><span @click="router.push('/notices')">更多 ›</span></div>
      <section class="card notice-card">
        <div class="nt-row" v-for="n in notices" :key="n.id" @click="router.push('/notices')">
          <span class="chip" :class="n.type === 'EVENT' ? 'gold' : n.type === 'RULE' ? 'blue' : ''">{{ typeCn(n.type) }}</span>
          <span class="grow ell">{{ n.title }}</span>
          <span class="muted small">{{ fmtDay(n.publishTime || n.createTime).slice(5) }}</span>
        </div>
      </section>
    </template>

    <p class="foot-note">虫鸣鸟迹 · 校园生物多样性观察记录平台</p>
    <TabBar :active="0" />
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '../api'
import { store, imgUrl, fmt, fmtDay } from '../store'
import TabBar from '../components/TabBar.vue'

const router = useRouter()
const tip = ref('')
const my = ref(null)
const recent = ref([])
const acts = ref([])
const notices = ref([])

const quicks = [
  { text: 'AI 识物', sub: '拍照识别', ico: '📷', bg: '#e6f6ee', color: '#1f7a5a', to: '/identify' },
  { text: 'AI 问答', sub: '自然顾问', ico: '💬', bg: '#e8f1fb', color: '#2c5f9e', to: '/chat' },
  { text: '物种图鉴', sub: '校园物种', ico: '🦋', bg: '#fdf3e1', color: '#9a6410', to: '/species' },
  { text: '活动', sub: '一起观测', ico: '🚩', bg: '#fdecea', color: '#b93a32', to: '/activities' }
]
const roleCn = computed(() => ({ ADMIN: '管理员', EXPERT: '审核专家', USER: '观测员' }[store.user?.role] || '观测员'))
const today = computed(() => {
  const d = new Date()
  return `${d.getMonth() + 1}月${d.getDate()}日`
})
const greet = computed(() => {
  const h = new Date().getHours()
  return h < 6 ? '夜深了' : h < 11 ? '上午好' : h < 13 ? '中午好' : h < 18 ? '下午好' : '晚上好'
})
function who(o) { return o.userNickname ? o.userNickname : '观测员' }
function hide(e) { e.target.style.visibility = 'hidden' }
function typeCn(t) { return { ANNOUNCE: '公告', RULE: '规则', EVENT: '活动' }[t] || '公告' }

onMounted(async () => {
  http.get('/api/observation/my/stats', { silent: true }).then((r) => { my.value = r.data }).catch(() => {})
  http.get('/api/ai/tip', { silent: true }).then((r) => { tip.value = r.data?.tip || '' }).catch(() => {})
  http.get('/api/observation/recent', { params: { limit: 6 }, silent: true }).then((r) => { recent.value = r.data || [] }).catch(() => {})
  http.get('/api/activity/list', { params: { status: 'SIGNUP' }, silent: true }).then((r) => { acts.value = (r.data || []).slice(0, 2) }).catch(() => {})
  http.get('/api/public/notices', { params: { limit: 4 }, silent: true }).then((r) => { notices.value = r.data || [] }).catch(() => {})
})
</script>

<style scoped>
.hh-row { display: flex; align-items: center; justify-content: space-between; position: relative; z-index: 1; }
.hh-hi { margin: 0; font-size: 21px; font-weight: 800; letter-spacing: .5px; }
.hh-sub { margin: 6px 0 0; font-size: 12.5px; color: #bfe0d0; }
.hh-avatar { width: 42px; height: 42px; border-radius: 50%; background: rgba(255, 255, 255, .18); border: 1px solid rgba(255, 255, 255, .3); display: flex; align-items: center; justify-content: center; font-size: 17px; font-weight: 700; }
.hh-chips { display: flex; gap: 8px; margin-top: 14px; position: relative; z-index: 1; flex-wrap: wrap; }
.quick { display: grid; grid-template-columns: repeat(4, 1fr); margin: -34px 14px 0; position: relative; z-index: 2; padding: 16px 6px 14px; }
.q-item { display: flex; flex-direction: column; align-items: center; gap: 3px; }
.q-ico { width: 44px; height: 44px; border-radius: 14px; display: flex; align-items: center; justify-content: center; font-size: 21px; margin-bottom: 4px; }
.q-item b { font-size: 13px; }
.q-item i { font-style: normal; font-size: 10.5px; }
.tip-card { margin: 14px 14px 0; background: linear-gradient(135deg, #f7fbf4, #eef8f3); border: 1px solid #dcefe5; }
.tip-head { display: flex; align-items: center; gap: 6px; font-size: 13px; }
.tip-head .chip { margin-left: auto; }
.tip-text { margin: 8px 0 0; font-size: 13.5px; line-height: 1.75; color: var(--ink2); }
.home > .card, .home > .sec-title, .home > .obs-scroll, .home > .notice-card { margin-left: 14px; margin-right: 14px; }
.home > .card { margin-top: 14px; }
.mini-stats { display: grid; grid-template-columns: repeat(4, 1fr); text-align: center; }
.ms { display: flex; flex-direction: column; gap: 4px; }
.ms b { font-size: 21px; font-weight: 800; }
.ms span { font-size: 11.5px; color: var(--ink3); }
.ms.ok b { color: var(--g2); } .ms.warn b { color: #c07a12; } .ms.gold b { color: #b9871f; }
.obs-scroll { display: flex; gap: 10px; overflow-x: auto; padding-bottom: 6px; scrollbar-width: none; }
.obs-scroll::-webkit-scrollbar { display: none; }
.obs-card { flex: 0 0 132px; background: #fff; border-radius: 14px; padding: 8px; display: flex; flex-direction: column; gap: 3px; box-shadow: 0 6px 18px rgba(20, 60, 45, .05); }
.obs-img { height: 96px; border-radius: 10px; overflow: hidden; background: #e9f1ec; margin-bottom: 4px; }
.obs-card b { font-size: 13px; }
.act-card { display: flex; gap: 12px; align-items: center; margin-top: 0; margin-bottom: 10px; }
.act-cover { width: 92px; height: 76px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
.notice-card { padding: 6px 14px; }
.nt-row { display: flex; align-items: center; gap: 8px; padding: 10px 0; border-bottom: 1px solid var(--line); font-size: 13.5px; }
.nt-row:last-child { border-bottom: none; }
.foot-note { text-align: center; color: #a9b8b1; font-size: 11.5px; margin: 22px 0 8px; }
</style>
