<template>
  <view class="page home">
    <view class="hero-head">
      <view class="hh-row">
        <view>
          <text class="hh-hi">{{ greet }}，{{ store.user?.nickname || '观测员' }}</text>
          <text class="hh-sub">今天也在校园里发现一点自然的美好吧</text>
        </view>
        <view class="hh-avatar" @click="goTab('/pages/mine/mine')">{{ (store.user?.nickname || '观')[0] }}</view>
      </view>
      <view class="hh-chips">
        <text class="chip white">{{ roleCn }}</text>
        <text class="chip white">积分 {{ store.user?.points ?? 0 }}</text>
        <text class="chip white">{{ today }}</text>
      </view>
    </view>

    <view class="quick card">
      <view v-for="q in quicks" :key="q.text" class="q-item" @click="quick(q)">
        <text class="q-ico" :style="{ background: q.bg, color: q.color }">{{ q.ico }}</text>
        <text class="q-name">{{ q.text }}</text>
        <text class="q-sub">{{ q.sub }}</text>
      </view>
    </view>

    <!-- AI 每日贴士 -->
    <view class="card tip-card" v-if="tip">
      <view class="tip-head"><text>🌿</text><text class="tip-title">AI 自然贴士</text><text class="chip gold">每日更新</text></view>
      <text class="tip-text">{{ tip }}</text>
    </view>

    <!-- 我的观测数据 -->
    <view class="card" v-if="my">
      <view class="sec-title" style="margin-top:0">
        <text class="st-b">我的观测</text>
        <text class="st-more" @click="go('/pages/my-obs/my-obs')">全部记录 ›</text>
      </view>
      <view class="mini-stats">
        <view class="ms" @click="go('/pages/my-obs/my-obs')"><text class="ms-n">{{ my.total }}</text><text class="ms-l">全部</text></view>
        <view class="ms ok" @click="go('/pages/my-obs/my-obs')"><text class="ms-n">{{ my.approved }}</text><text class="ms-l">已通过</text></view>
        <view class="ms warn" @click="go('/pages/my-obs/my-obs')"><text class="ms-n">{{ my.pending }}</text><text class="ms-l">待审核</text></view>
        <view class="ms gold" @click="goTab('/pages/mine/mine')"><text class="ms-n">{{ my.points ?? store.user?.points ?? 0 }}</text><text class="ms-l">积分</text></view>
      </view>
    </view>

    <!-- 最新通过观测 -->
    <view class="sec-title">
      <text class="st-b">最新观测</text>
      <text class="st-more" @click="go('/pages/species/species')">物种图鉴 ›</text>
    </view>
    <scroll-view v-if="recent.length" class="obs-scroll" scroll-x :show-scrollbar="false">
      <view class="obs-card" v-for="o in recent" :key="o.id">
        <view class="obs-img"><image class="img" :src="imgUrl(o.cover || o.speciesCover)" mode="aspectFill" /></view>
        <text class="obs-name">{{ o.speciesName || o.proposedName }}</text>
        <text class="obs-meta">{{ o.regionName || '校园' }}</text>
        <text class="obs-meta">{{ who(o) }} · {{ fmtDay(o.observedAt) }}</text>
      </view>
    </scroll-view>
    <view v-else class="empty-box"><view class="e-ico">🔍</view>还没有观测，快去做第一个发现者</view>

    <!-- 报名中的活动 -->
    <template v-if="acts.length">
      <view class="sec-title"><text class="st-b">近期活动</text><text class="st-more" @click="goTab('/pages/activities/activities')">全部活动 ›</text></view>
      <view class="card act-card" v-for="a in acts" :key="a.id" @click="go('/pages/activity-detail/activity-detail?id=' + a.id)">
        <view class="act-cover"><image class="img" :src="imgUrl(a.cover)" mode="aspectFill" /></view>
        <view class="grow">
          <text class="act-title">{{ a.title }}</text>
          <text class="act-meta">{{ fmt(a.startTime).slice(5) }} · {{ a.regionName || '校园' }}</text>
          <view class="act-tags">
            <text class="chip gold">+{{ a.points || 0 }} 积分</text>
            <text class="chip" style="margin-left:6px">{{ a.signupCount ?? 0 }} 人已报名</text>
          </view>
        </view>
      </view>
    </template>

    <!-- 公告 -->
    <template v-if="notices.length">
      <view class="sec-title"><text class="st-b">校园公告</text><text class="st-more" @click="go('/pages/notices/notices')">更多 ›</text></view>
      <view class="card notice-card">
        <view class="nt-row" v-for="n in notices" :key="n.id" @click="go('/pages/notices/notices')">
          <text class="chip" :class="n.type === 'EVENT' ? 'gold' : n.type === 'RULE' ? 'blue' : ''">{{ typeCn(n.type) }}</text>
          <text class="grow ell nt-title">{{ n.title }}</text>
          <text class="muted small">{{ fmtDay(n.publishTime || n.createTime).slice(5) }}</text>
        </view>
      </view>
    </template>

    <text class="foot-note">虫鸣鸟迹 · 校园生物多样性观察记录平台</text>
    <TabBar :active="0" />
  </view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import http from '../../common/http'
import { store, imgUrl, fmt, fmtDay } from '../../common/store'
import { go, goTab } from '../../common/nav'
import TabBar from '../../components/TabBar.vue'

const tip = ref('')
const my = ref(null)
const recent = ref([])
const acts = ref([])
const notices = ref([])

const quicks = [
  { text: 'AI 识物', sub: '拍照识别', ico: '📷', bg: '#e6f6ee', color: '#1f7a5a', tab: true, to: '/pages/identify/identify' },
  { text: 'AI 问答', sub: '自然顾问', ico: '💬', bg: '#e8f1fb', color: '#2c5f9e', tab: true, to: '/pages/chat/chat' },
  { text: '物种图鉴', sub: '校园物种', ico: '🦋', bg: '#fdf3e1', color: '#9a6410', to: '/pages/species/species' },
  { text: '活动', sub: '一起观测', ico: '🚩', bg: '#fdecea', color: '#b93a32', tab: true, to: '/pages/activities/activities' }
]
function quick(q) { if (q.tab) goTab(q.to); else go(q.to) }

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
function typeCn(t) { return { ANNOUNCE: '公告', RULE: '规则', EVENT: '活动' }[t] || '公告' }

function load() {
  if (!store.token) { uni.reLaunch({ url: '/pages/login/login' }); return }
  http.get('/api/observation/my/stats', { silent: true }).then((r) => { my.value = r.data }).catch(() => {})
  http.get('/api/ai/tip', { silent: true }).then((r) => { tip.value = (r.data && r.data.tip) || '' }).catch(() => {})
  http.get('/api/observation/recent', { params: { limit: 6 }, silent: true }).then((r) => { recent.value = r.data || [] }).catch(() => {})
  http.get('/api/activity/list', { params: { status: 'SIGNUP' }, silent: true }).then((r) => { acts.value = (r.data || []).slice(0, 2) }).catch(() => {})
  http.get('/api/public/notices', { params: { limit: 4 }, silent: true }).then((r) => { notices.value = r.data || [] }).catch(() => {})
}
onShow(load)
</script>

<style scoped>
.hh-row { display: flex; align-items: center; justify-content: space-between; position: relative; z-index: 1; }
.hh-hi { display: block; margin: 0; font-size: 21px; font-weight: 800; letter-spacing: .5px; }
.hh-sub { display: block; margin-top: 6px; font-size: 12.5px; color: #bfe0d0; }
.hh-avatar { width: 42px; height: 42px; border-radius: 50%; background: rgba(255, 255, 255, .18); border: 1px solid rgba(255, 255, 255, .3); display: flex; align-items: center; justify-content: center; font-size: 17px; font-weight: 700; }
.hh-chips { display: flex; gap: 8px; margin-top: 14px; position: relative; z-index: 1; flex-wrap: wrap; }
.quick { display: grid; grid-template-columns: repeat(4, 1fr); margin: -34px 14px 0; position: relative; z-index: 2; padding: 16px 6px 14px; }
.q-item { display: flex; flex-direction: column; align-items: center; gap: 3px; }
.q-ico { width: 44px; height: 44px; border-radius: 14px; display: flex; align-items: center; justify-content: center; font-size: 21px; margin-bottom: 4px; }
.q-name { font-size: 13px; font-weight: 700; }
.q-sub { font-style: normal; font-size: 10.5px; color: var(--ink3); }
.tip-card { margin: 14px 14px 0; background: linear-gradient(135deg, #f7fbf4, #eef8f3); border: 1px solid #dcefe5; }
.tip-head { display: flex; align-items: center; gap: 6px; font-size: 13px; }
.tip-head .chip { margin-left: auto; }
.tip-title { font-weight: 700; }
.tip-text { display: block; margin-top: 8px; font-size: 13.5px; line-height: 1.75; color: var(--ink2); }
.home > .card, .home > .sec-title, .home > .obs-scroll, .home > .notice-card, .home > .empty-box { margin-left: 14px; margin-right: 14px; }
.home > .card { margin-top: 14px; }
.st-b { font-size: 16px; font-weight: 700; letter-spacing: .3px; }
.st-more { font-size: 12px; color: var(--ink3); }
.mini-stats { display: grid; grid-template-columns: repeat(4, 1fr); text-align: center; }
.ms { display: flex; flex-direction: column; gap: 4px; }
.ms-n { font-size: 21px; font-weight: 800; }
.ms-l { font-size: 11.5px; color: var(--ink3); }
.ms.ok .ms-n { color: var(--g2); } .ms.warn .ms-n { color: #c07a12; } .ms.gold .ms-n { color: #b9871f; }
.obs-scroll { display: flex; white-space: nowrap; padding-bottom: 6px; }
.obs-card { display: inline-flex; flex-direction: column; white-space: normal; width: 132px; background: #fff; border-radius: 14px; padding: 8px; margin-right: 10px; box-shadow: 0 6px 18px rgba(20, 60, 45, .05); vertical-align: top; }
.obs-img { height: 96px; border-radius: 10px; overflow: hidden; background: #e9f1ec; margin-bottom: 4px; }
.obs-name { font-size: 13px; font-weight: 700; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.obs-meta { font-size: 11.5px; color: var(--ink3); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; margin-top: 2px; }
.act-card { display: flex; gap: 12px; align-items: center; margin-top: 0; margin-bottom: 10px; }
.act-cover { width: 92px; height: 76px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
.act-title { display: block; font-size: 14px; font-weight: 700; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.act-meta { display: block; font-size: 11.5px; color: var(--ink3); margin: 6px 0; }
.act-tags { display: flex; align-items: center; }
.notice-card { padding: 6px 14px; }
.nt-row { display: flex; align-items: center; gap: 8px; padding: 10px 0; border-bottom: 1px solid var(--line); font-size: 13.5px; }
.nt-row:last-child { border-bottom: none; }
.nt-title { flex: 1; min-width: 0; }
.foot-note { display: block; text-align: center; color: #a9b8b1; font-size: 11.5px; margin: 22px 0 8px; }
</style>
