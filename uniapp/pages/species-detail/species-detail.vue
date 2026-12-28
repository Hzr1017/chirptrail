<template>
  <view class="page-plain spd-page" v-if="sp">
    <view class="hero">
      <image class="img" :src="imgUrl(sp.coverImage)" mode="aspectFill" />
      <view class="hero-mask"></view>
      <view class="back" @click="goBack"><text>‹</text></view>
      <view class="hero-text">
        <text class="hero-name">{{ sp.nameCn }}</text>
        <text class="hero-latin">{{ sp.nameLatin }}</text>
      </view>
    </view>

    <view class="body">
      <view class="card head-card">
        <view class="tags">
          <text class="chip" :style="{ background: (CATEGORY_COLORS[sp.category] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[sp.category] || '#2f9e6e' }">{{ sp.category }}</text>
          <text class="chip gray">{{ sp.family || '未分类' }}</text>
          <text class="chip" :class="sp.rarity === '常见' ? '' : sp.rarity === '少见' ? 'gold' : 'red'">{{ sp.rarity || '常见' }}</text>
          <text v-if="sp.protectionLevel && sp.protectionLevel !== '无'" class="chip red">{{ sp.protectionLevel }}</text>
        </view>
        <view class="nums">
          <view class="num"><text class="num-n">{{ sp.obsCount ?? 0 }}</text><text class="num-l">校园观测</text></view>
          <view class="num"><text class="num-n">{{ sp.viewCount ?? 0 }}</text><text class="num-l">浏览次数</text></view>
          <view class="num"><text class="num-n">{{ sp.favoriteCount ?? 0 }}</text><text class="num-l">收藏</text></view>
        </view>
        <view class="fav-btn" :class="{ on: sp.favorited }" @click="toggleFav"><text>{{ sp.favorited ? '★ 已收藏' : '☆ 收藏物种' }}</text></view>
      </view>

      <view class="card" v-if="sp.aliases">
        <text class="h3">别名</text>
        <text class="p">{{ sp.aliases }}</text>
      </view>

      <view class="card">
        <text class="h3">形态特征</text>
        <text class="p">{{ sp.appearance || '暂无形态特征描述' }}</text>
      </view>

      <view class="card">
        <text class="h3">生境与习性</text>
        <text class="p">{{ sp.habitat || '暂无生境记录' }}</text>
      </view>

      <view class="card">
        <text class="h3">物种简介</text>
        <text class="p">{{ sp.description || '暂无简介' }}</text>
      </view>

      <!-- AI 科普 -->
      <view class="card ai-card">
        <view class="ai-head">
          <text class="h3" style="margin:0">🤖 AI 物种科普</text>
          <view class="ai-gen" :class="{ disabled: introLoading }" @click="genIntro"><text>{{ introLoading ? '生成中…' : '生成科普介绍' }}</text></view>
        </view>
        <text v-if="!intro && !introLoading" class="muted small intro-tip">由本地大模型结合物种档案生成，内容仅供观察参考。</text>
        <view v-if="intro" class="intro-text" v-html="render(intro)"></view>
        <text v-if="introMeta" class="muted small intro-meta">{{ introMeta }}</text>
      </view>

      <!-- 最近观测 -->
      <view class="card" v-if="sp.recentObservations && sp.recentObservations.length">
        <text class="h3">最近观测记录</text>
        <view class="obs-item" v-for="o in sp.recentObservations" :key="o.id">
          <view class="obs-img"><image class="img" :src="imgUrl(o.cover || sp.coverImage)" mode="aspectFill" /></view>
          <view class="grow">
            <text class="obs-name">{{ o.regionName || '校园' }}</text>
            <text class="muted small obs-meta">{{ fmt(o.observedAt) }}</text>
            <text class="muted small obs-meta">观测者 {{ o.userNickname || '观测员' }} · {{ o.count || 1 }} 只/株</text>
          </view>
        </view>
      </view>

      <view style="height:18px"></view>
    </view>
  </view>
  <view v-else class="page-plain" style="padding-top:80px"><view class="empty-box">加载中…</view></view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http from '../../common/http'
import { CATEGORY_COLORS, imgUrl, fmt, renderRich } from '../../common/store'
import { back, toast } from '../../common/nav'

const sp = ref(null)
const intro = ref('')
const introMeta = ref('')
const introLoading = ref(false)
let spId = 0

function goBack() { back('/pages/species/species') }
function render(t) { return renderRich(t) }

async function load() {
  try {
    const r = await http.get(`/api/species/${spId}`, { silent: true })
    sp.value = r.data
  } catch (e) { toast((e && e.msg) || '物种不存在') }
}
async function toggleFav() {
  if (!sp.value) return
  try {
    const r = await http.post(`/api/species/${sp.value.id}/favorite`, {}, { silent: true })
    const fav = r.data === true
    sp.value.favorited = fav
    sp.value.favoriteCount = Math.max(0, Number(sp.value.favoriteCount || 0) + (fav ? 1 : -1))
    toast(sp.value.favorited ? '已加入我的收藏' : '已取消收藏')
  } catch (e) { toast((e && e.msg) || '操作失败') }
}
async function genIntro() {
  if (!sp.value || introLoading.value) return
  introLoading.value = true
  try {
    const r = await http.get(`/api/ai/species/${sp.value.id}/intro`, { silent: true, timeout: 150000 })
    const d = r.data || {}
    intro.value = d.content || ''
    introMeta.value = d.fallback ? (d.tip || '大模型暂不可用，已返回物种库简介') : `由 ${d.model || '本地大模型'} 生成 · 耗时 ${d.costMs ?? 0} ms`
  } catch (e) { toast((e && e.msg) || 'AI 科普生成失败，请稍后再试') } finally { introLoading.value = false }
}

onLoad((q) => {
  spId = Number((q && q.id) || 0)
  if (!uni.getStorageSync('ct_m_token')) { uni.reLaunch({ url: '/pages/login/login' }); return }
  load()
})
</script>

<style scoped>
.spd-page { background: var(--bg); min-height: 100vh; }
.hero { position: relative; height: 250px; background: linear-gradient(160deg, #103c2e, #1f7a5a); overflow: hidden; }
.hero-mask { position: absolute; left: 0; right: 0; top: 0; bottom: 0; background: linear-gradient(180deg, rgba(8, 30, 22, .25) 0%, rgba(8, 30, 22, 0) 35%, rgba(8, 30, 22, .78) 100%); }
.back { position: absolute; left: 14px; top: calc(14px + var(--status-bar-height)); width: 36px; height: 36px; border-radius: 50%; background: rgba(0, 0, 0, .35); color: #fff; font-size: 24px; display: flex; align-items: center; justify-content: center; }
.hero-text { position: absolute; left: 16px; right: 16px; bottom: 16px; color: #fff; display: flex; flex-direction: column; }
.hero-name { font-size: 24px; letter-spacing: 1px; font-weight: 700; }
.hero-latin { margin-top: 4px; font-size: 12.5px; color: #d6e9df; font-style: italic; }
.body { padding: 0 14px; margin-top: -12px; position: relative; z-index: 2; }
.card { margin-bottom: 12px; }
.head-card { padding: 14px; }
.tags { display: flex; flex-wrap: wrap; gap: 6px; }
.nums { display: grid; grid-template-columns: repeat(3, 1fr); text-align: center; margin: 13px 0 11px; }
.num { display: flex; flex-direction: column; }
.num-n { font-size: 19px; font-weight: 800; color: var(--ink); }
.num-l { font-size: 11.5px; color: var(--ink3); }
.fav-btn { width: 100%; height: 40px; border-radius: 20px; border: 1px solid #f0d9a4; background: #fffaf0; color: #9a6410; font-size: 14px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.fav-btn.on { background: linear-gradient(135deg, #e8a93a, #f4c95d); color: #3c2b00; border-color: transparent; }
.h3 { display: block; margin-bottom: 8px; font-size: 14.5px; color: var(--ink); letter-spacing: .3px; font-weight: 700; }
.p { display: block; font-size: 13.5px; line-height: 1.8; color: var(--ink2); }
.ai-card { background: linear-gradient(180deg, #f8fcf6, #fff); border: 1px solid #dceee2; }
.ai-head { display: flex; align-items: center; justify-content: space-between; }
.ai-gen { height: 30px; padding: 0 13px; border-radius: 15px; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-size: 12.5px; font-weight: 700; display: flex; align-items: center; }
.ai-gen.disabled { opacity: .55; }
.intro-tip { display: block; margin-top: 8px; }
.intro-text { margin-top: 10px; font-size: 13.5px; line-height: 1.85; color: var(--ink2); }
.intro-meta { display: block; margin-top: 8px; }
.obs-item { display: flex; align-items: center; gap: 11px; padding: 9px 0; border-top: 1px solid var(--line); }
.obs-item:first-of-type { border-top: none; }
.obs-img { width: 58px; height: 58px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
.obs-name { display: block; font-size: 12px; font-weight: 700; }
.obs-meta { display: block; margin-top: 3px; }
</style>
