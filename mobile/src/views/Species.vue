<template>
  <div class="page-plain species-page">
    <van-nav-bar title="物种图鉴" left-text="返回" left-arrow fixed placeholder @click-left="goBack" />

    <div class="sp-top">
      <van-search v-model="keyword" shape="round" placeholder="搜索物种名称 / 学名 / 科属" background="transparent" @search="reload" @clear="reload" />
      <div class="cat-bar">
        <span class="cat" :class="{ on: category === '' }" @click="pickCat('')">全部</span>
        <span v-for="c in CATEGORIES" :key="c" class="cat" :class="{ on: category === c }" :style="category === c ? { background: (CATEGORY_COLORS[c] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[c] || '#2f9e6e', borderColor: CATEGORY_COLORS[c] || '#2f9e6e' } : {}" @click="pickCat(c)">{{ c }}</span>
      </div>
      <p class="muted small count-line">共收录 {{ total }} 个物种</p>
    </div>

    <div class="sp-list">
      <div class="card sp-item" v-for="s in list" :key="s.id" @click="router.push('/species/' + s.id)">
        <div class="sp-cover">
          <img class="img" :src="imgUrl(s.coverImage)" alt="" @error="hide" />
        </div>
        <div class="grow sp-info">
          <div class="sp-name">
            <b class="ell">{{ s.nameCn }}</b>
            <span class="chip" :style="{ background: (CATEGORY_COLORS[s.category] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[s.category] || '#2f9e6e' }">{{ s.category }}</span>
          </div>
          <p class="latin ell">{{ s.nameLatin }}</p>
          <div class="sp-meta">
            <span class="chip gray">{{ s.family || '未分类' }}</span>
            <span class="chip" :class="s.rarity === '常见' ? '' : s.rarity === '少见' ? 'gold' : 'red'">{{ s.rarity || '常见' }}</span>
            <span class="muted small obs-n">{{ s.obsCount ?? 0 }} 条观测</span>
          </div>
        </div>
        <span class="arrow">›</span>
      </div>

      <div v-if="loading" class="loading-line"><van-loading size="20" /> 加载中…</div>
      <div v-if="!loading && !list.length" class="empty-box"><div class="e-ico">🔎</div>没有找到相关物种，换个关键词试试</div>
      <button v-if="!loading && list.length < total" class="more-btn" @click="loadMore">加载更多（{{ list.length }}/{{ total }}）</button>
      <p v-if="!loading && list.length && list.length >= total" class="end-line">— 已经到底啦 —</p>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '../api'
import { CATEGORIES, CATEGORY_COLORS, imgUrl } from '../store'

const router = useRouter()
const keyword = ref('')
const category = ref('')
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 12
const loading = ref(false)

function goBack() {
  if (window.history.length > 1) router.back()
  else router.replace('/home')
}
function hide(e) { e.target.style.visibility = 'hidden' }

async function load(reset = false) {
  if (loading.value) return
  if (reset) { page.value = 1 }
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

onMounted(() => load(true))
</script>

<style scoped>
.species-page { padding-bottom: 30px; background: var(--bg); }
.sp-top { background: #fff; padding-bottom: 6px; border-bottom: 1px solid var(--line); position: sticky; top: 46px; z-index: 5; }
.sp-top :deep(.van-search) { padding: 8px 10px 2px; }
.cat-bar { display: flex; gap: 8px; padding: 4px 14px 6px; overflow-x: auto; scrollbar-width: none; }
.cat-bar::-webkit-scrollbar { display: none; }
.cat { flex: none; padding: 5px 14px; border-radius: 16px; font-size: 12.5px; border: 1px solid var(--line); background: #fff; color: var(--ink2); }
.cat.on { background: var(--g-soft); color: var(--g); border-color: #bfe0d0; font-weight: 700; }
.count-line { margin: 4px 16px 0; }
.sp-list { padding: 12px 14px 0; }
.sp-item { display: flex; align-items: center; gap: 12px; margin-bottom: 11px; padding: 10px; }
.sp-cover { width: 84px; height: 84px; border-radius: 13px; overflow: hidden; background: #e9f1ec; flex: none; }
.sp-info { min-width: 0; }
.sp-name { display: flex; align-items: center; gap: 6px; }
.sp-name b { font-size: 15.5px; }
.latin { margin: 3px 0 7px; font-size: 11.5px; color: var(--ink3); font-style: italic; }
.sp-meta { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.obs-n { margin-left: auto; }
.arrow { color: #b7c5be; font-size: 18px; }
.loading-line { text-align: center; color: var(--ink3); font-size: 12.5px; padding: 12px 0; display: flex; align-items: center; justify-content: center; gap: 8px; }
.more-btn { display: block; width: 100%; height: 42px; margin: 6px 0 10px; border-radius: 21px; border: 1px solid #bfe0d0; background: #fff; color: var(--g); font-size: 13.5px; font-weight: 700; }
.end-line { text-align: center; font-size: 11.5px; color: #a9b8b1; padding: 10px 0 4px; margin: 0; }
</style>
