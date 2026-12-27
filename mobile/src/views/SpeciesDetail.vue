<template>
  <div class="page-plain spd-page" v-if="sp">
    <div class="hero">
      <img class="img" :src="imgUrl(sp.coverImage)" alt="" @error="heroErr" />
      <div class="hero-mask"></div>
      <button class="back" @click="goBack">‹</button>
      <div class="hero-text">
        <h1>{{ sp.nameCn }}</h1>
        <p>{{ sp.nameLatin }}</p>
      </div>
    </div>

    <div class="body">
      <section class="card head-card">
        <div class="tags">
          <span class="chip" :style="{ background: (CATEGORY_COLORS[sp.category] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[sp.category] || '#2f9e6e' }">{{ sp.category }}</span>
          <span class="chip gray">{{ sp.family || '未分类' }}</span>
          <span class="chip" :class="sp.rarity === '常见' ? '' : sp.rarity === '少见' ? 'gold' : 'red'">{{ sp.rarity || '常见' }}</span>
          <span v-if="sp.protectionLevel && sp.protectionLevel !== '无'" class="chip red">{{ sp.protectionLevel }}</span>
        </div>
        <div class="nums">
          <div><b>{{ sp.obsCount ?? 0 }}</b><span>校园观测</span></div>
          <div><b>{{ sp.viewCount ?? 0 }}</b><span>浏览次数</span></div>
          <div><b>{{ sp.favoriteCount ?? 0 }}</b><span>收藏</span></div>
        </div>
        <button class="fav-btn" :class="{ on: sp.favorited }" @click="toggleFav">{{ sp.favorited ? '★ 已收藏' : '☆ 收藏物种' }}</button>
      </section>

      <section class="card" v-if="sp.aliases">
        <h3>别名</h3>
        <p>{{ sp.aliases }}</p>
      </section>

      <section class="card">
        <h3>形态特征</h3>
        <p>{{ sp.appearance || '暂无形态特征描述' }}</p>
      </section>

      <section class="card">
        <h3>生境与习性</h3>
        <p>{{ sp.habitat || '暂无生境记录' }}</p>
      </section>

      <section class="card">
        <h3>物种简介</h3>
        <p>{{ sp.description || '暂无简介' }}</p>
      </section>

      <!-- AI 科普 -->
      <section class="card ai-card">
        <div class="ai-head">
          <h3 style="margin:0">🤖 AI 物种科普</h3>
          <button class="ai-gen" :disabled="introLoading" @click="genIntro">{{ introLoading ? '生成中…' : '生成科普介绍' }}</button>
        </div>
        <p v-if="!intro && !introLoading" class="muted small" style="margin:8px 0 0">由本地大模型结合物种档案生成，内容仅供观察参考。</p>
        <div v-if="intro" class="intro-text" v-html="render(intro)"></div>
        <p v-if="introMeta" class="muted small" style="margin:8px 0 0">{{ introMeta }}</p>
      </section>

      <!-- 最近观测 -->
      <section class="card" v-if="sp.recentObservations?.length">
        <h3>最近观测记录</h3>
        <div class="obs-item" v-for="o in sp.recentObservations" :key="o.id">
          <div class="obs-img"><img class="img" :src="imgUrl(o.cover || sp.coverImage)" alt="" @error="hide" /></div>
          <div class="grow">
            <b class="small">{{ o.regionName || '校园' }}</b>
            <p class="muted small" style="margin:4px 0 0">{{ fmt(o.observedAt) }}</p>
            <p class="muted small" style="margin:3px 0 0">观测者 {{ o.userNickname || '观测员' }} · {{ o.count || 1 }} 只/株</p>
          </div>
        </div>
      </section>

      <div style="height:18px"></div>
    </div>
  </div>
  <div v-else class="page-plain" style="padding-top:80px"><div class="empty-box"><van-loading size="22" /></div></div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import http from '../api'
import { CATEGORY_COLORS, imgUrl, fmt } from '../store'

const route = useRoute()
const router = useRouter()
const sp = ref(null)
const intro = ref('')
const introMeta = ref('')
const introLoading = ref(false)
let loadedId = 0

function goBack() {
  if (window.history.length > 1) router.back()
  else router.replace('/species')
}
function hide(e) { e.target.style.visibility = 'hidden' }
function heroErr(e) { e.target.style.opacity = 0 }
function render(t) {
  return String(t || '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/\*\*(.+?)\*\*/g, '<b>$1</b>').replace(/\n/g, '<br/>')
}

async function load() {
  const id = Number(route.params.id)
  try {
    const r = await http.get(`/api/species/${id}`, { silent: true })
    sp.value = r.data
  } catch (e) { showToast(e?.msg || '物种不存在'); }
}
async function toggleFav() {
  if (!sp.value) return
  try {
    const r = await http.post(`/api/species/${sp.value.id}/favorite`, {}, { silent: true })
    const fav = r.data === true
    sp.value.favorited = fav
    sp.value.favoriteCount = Math.max(0, Number(sp.value.favoriteCount || 0) + (fav ? 1 : -1))
    showToast(sp.value.favorited ? '已加入我的收藏' : '已取消收藏')
  } catch (e) { showToast(e?.msg || '操作失败') }
}
async function genIntro() {
  if (!sp.value || introLoading.value) return
  introLoading.value = true
  try {
    const r = await http.get(`/api/ai/species/${sp.value.id}/intro`, { silent: true, timeout: 130000 })
    const d = r.data || {}
    intro.value = d.content || ''
    introMeta.value = d.fallback ? (d.tip || '大模型暂不可用，已返回物种库简介') : `由 ${d.model || '本地大模型'} 生成 · 耗时 ${d.costMs ?? 0} ms`
  } catch (e) { showToast(e?.msg || 'AI 科普生成失败，请稍后再试') } finally { introLoading.value = false }
}

onMounted(() => {
  loadedId = Number(route.params.id)
  load()
})
</script>

<style scoped>
.spd-page { background: var(--bg); min-height: 100vh; }
.hero { position: relative; height: 250px; background: linear-gradient(160deg, #103c2e, #1f7a5a); overflow: hidden; }
.hero .img { width: 100%; height: 100%; object-fit: cover; }
.hero-mask { position: absolute; inset: 0; background: linear-gradient(180deg, rgba(8, 30, 22, .25) 0%, rgba(8, 30, 22, 0) 35%, rgba(8, 30, 22, .78) 100%); }
.back { position: absolute; left: 14px; top: 14px; width: 36px; height: 36px; border-radius: 50%; border: none; background: rgba(0, 0, 0, .35); color: #fff; font-size: 24px; line-height: 32px; backdrop-filter: blur(6px); }
.hero-text { position: absolute; left: 16px; right: 16px; bottom: 16px; color: #fff; }
.hero-text h1 { margin: 0; font-size: 24px; letter-spacing: 1px; }
.hero-text p { margin: 4px 0 0; font-size: 12.5px; color: #d6e9df; font-style: italic; }
.body { padding: 0 14px; margin-top: -12px; position: relative; z-index: 2; }
.card { margin-bottom: 12px; }
.head-card { padding: 14px; }
.tags { display: flex; flex-wrap: wrap; gap: 6px; }
.nums { display: grid; grid-template-columns: repeat(3, 1fr); text-align: center; margin: 13px 0 11px; }
.nums b { display: block; font-size: 19px; font-weight: 800; color: var(--ink); }
.nums span { font-size: 11.5px; color: var(--ink3); }
.fav-btn { width: 100%; height: 40px; border-radius: 20px; border: 1px solid #f0d9a4; background: #fffaf0; color: #9a6410; font-size: 14px; font-weight: 700; }
.fav-btn.on { background: linear-gradient(135deg, #e8a93a, #f4c95d); color: #3c2b00; border-color: transparent; }
h3 { margin: 0 0 8px; font-size: 14.5px; color: var(--ink); letter-spacing: .3px; }
.card p { margin: 0; font-size: 13.5px; line-height: 1.8; color: var(--ink2); }
.ai-card { background: linear-gradient(180deg, #f8fcf6, #fff); border: 1px solid #dceee2; }
.ai-head { display: flex; align-items: center; justify-content: space-between; }
.ai-gen { height: 30px; padding: 0 13px; border-radius: 15px; border: none; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-size: 12.5px; font-weight: 700; }
.ai-gen:disabled { opacity: .55; }
.intro-text { margin-top: 10px; font-size: 13.5px; line-height: 1.85; color: var(--ink2); }
.intro-text :deep(b) { color: var(--g); }
.obs-item { display: flex; align-items: center; gap: 11px; padding: 9px 0; border-top: 1px solid var(--line); }
.obs-item:first-of-type { border-top: none; }
.obs-img { width: 58px; height: 58px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
</style>
