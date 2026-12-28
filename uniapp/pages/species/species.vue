<template>
  <view class="page-plain species-page">
    <view class="nav-bar">
      <view class="nav-inner">
        <view class="nav-back" @click="goBack"><text>‹</text></view>
        <text class="nav-title">物种图鉴</text>
      </view>
    </view>
    <view class="nav-holder"></view>

    <view class="sp-top">
      <view class="search-row">
        <text class="s-ico">🔍</text>
        <input class="s-input" v-model="keyword" confirm-type="search" placeholder="搜索物种名称 / 学名 / 科属" placeholder-style="color:#9fb0a8" @confirm="reload" />
        <text v-if="keyword" class="s-clear" @click="clearKw">×</text>
        <view class="s-btn" @click="reload"><text>搜索</text></view>
      </view>
      <view class="cat-bar">
        <text class="cat" :class="{ on: category === '' }" @click="pickCat('')">全部</text>
        <text v-for="c in CATEGORIES" :key="c" class="cat" :class="{ on: category === c }" :style="category === c ? { background: (CATEGORY_COLORS[c] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[c] || '#2f9e6e', borderColor: CATEGORY_COLORS[c] || '#2f9e6e' } : {}" @click="pickCat(c)">{{ c }}</text>
      </view>
      <text class="muted small count-line">共收录 {{ total }} 个物种</text>
    </view>

    <view class="sp-list">
      <view class="card sp-item" v-for="s in list" :key="s.id" @click="openSp(s)">
        <view class="sp-cover"><image class="img" :src="imgUrl(s.coverImage)" mode="aspectFill" /></view>
        <view class="grow sp-info">
          <view class="sp-name">
            <text class="sp-n">{{ s.nameCn }}</text>
            <text class="chip" :style="{ background: (CATEGORY_COLORS[s.category] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[s.category] || '#2f9e6e' }">{{ s.category }}</text>
          </view>
          <text class="latin">{{ s.nameLatin }}</text>
          <view class="sp-meta">
            <text class="chip gray">{{ s.family || '未分类' }}</text>
            <text class="chip" :class="s.rarity === '常见' ? '' : s.rarity === '少见' ? 'gold' : 'red'">{{ s.rarity || '常见' }}</text>
            <text class="muted small obs-n">{{ s.obsCount ?? 0 }} 条观测</text>
          </view>
        </view>
        <text class="arrow">›</text>
      </view>

      <view v-if="loading" class="loading-line">加载中…</view>
      <view v-if="!loading && !list.length" class="empty-box"><view class="e-ico">🔎</view>没有找到相关物种，换个关键词试试</view>
      <view v-if="!loading && list.length < total" class="more-btn" @click="loadMore"><text>加载更多（{{ list.length }}/{{ total }}）</text></view>
      <text v-if="!loading && list.length && list.length >= total" class="end-line">— 已经到底啦 —</text>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http from '../../common/http'
import { CATEGORIES, CATEGORY_COLORS, imgUrl } from '../../common/store'
import { back, go } from '../../common/nav'

const keyword = ref('')
const category = ref('')
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 12
const loading = ref(false)

function goBack() { back('/pages/home/home') }
function openSp(s) { go('/pages/species-detail/species-detail?id=' + s.id) }
function clearKw() { keyword.value = ''; reload() }

async function load(reset = false) {
  if (loading.value) return
  if (reset) page.value = 1
  loading.value = true
  try {
    const r = await http.get('/api/species/page', { params: { keyword: keyword.value.trim(), category: category.value, page: page.value, size }, silent: true })
    const d = r.data || { records: [], total: 0 }
    total.value = d.total || 0
    list.value = reset ? (d.records || []) : list.value.concat(d.records || [])
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { list.value = []; page.value = 1; load(true) }
function loadMore() { page.value += 1; load(false) }
function pickCat(c) { if (category.value === c) return; category.value = c; reload() }

onLoad(() => {
  if (!uni.getStorageSync('ct_m_token')) { uni.reLaunch({ url: '/pages/login/login' }); return }
  load(true)
})
</script>

<style scoped>
.species-page { padding-bottom: 30px; background: var(--bg); }
.sp-top { background: #fff; padding-bottom: 6px; border-bottom: 1px solid var(--line); position: sticky; top: calc(46px + var(--status-bar-height)); z-index: 5; }
.search-row { display: flex; align-items: center; gap: 6px; margin: 8px 12px 4px; background: #f3f7f5; border-radius: 18px; padding: 0 6px 0 12px; height: 36px; }
.s-ico { font-size: 13px; color: var(--ink3); }
.s-input { flex: 1; height: 32px; font-size: 13px; color: var(--ink); background: transparent; }
.s-clear { width: 22px; height: 22px; border-radius: 50%; background: #dfe9e4; color: var(--ink2); text-align: center; line-height: 20px; font-size: 14px; }
.s-btn { height: 28px; padding: 0 12px; border-radius: 14px; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-size: 12px; font-weight: 700; display: flex; align-items: center; }
.cat-bar { display: flex; gap: 8px; padding: 4px 14px 6px; overflow-x: auto; }
.cat { flex: none; padding: 5px 14px; border-radius: 16px; font-size: 12.5px; border: 1px solid var(--line); background: #fff; color: var(--ink2); }
.cat.on { background: var(--g-soft); color: var(--g); border-color: #bfe0d0; font-weight: 700; }
.count-line { display: block; margin: 4px 16px 0; }
.sp-list { padding: 12px 14px 0; }
.sp-item { display: flex; align-items: center; gap: 12px; margin-bottom: 11px; padding: 10px; }
.sp-cover { width: 84px; height: 84px; border-radius: 13px; overflow: hidden; background: #e9f1ec; flex: none; }
.sp-info { min-width: 0; }
.sp-name { display: flex; align-items: center; gap: 6px; }
.sp-n { font-size: 15.5px; font-weight: 700; }
.latin { display: block; margin: 3px 0 7px; font-size: 11.5px; color: var(--ink3); font-style: italic; }
.sp-meta { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.obs-n { margin-left: auto; }
.arrow { color: #b7c5be; font-size: 18px; }
</style>
