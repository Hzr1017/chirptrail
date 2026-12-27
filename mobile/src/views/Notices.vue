<template>
  <div class="page-plain notices-page">
    <van-nav-bar title="校园公告" left-text="返回" left-arrow fixed placeholder @click-left="goBack" />

    <div class="list">
      <div class="card n-item" v-for="n in list" :key="n.id" @click="openNotice(n)">
        <div class="n-top">
          <span v-if="n.top === 1 || n.top === true" class="chip red">置顶</span>
          <span class="chip" :class="n.type === 'EVENT' ? 'gold' : n.type === 'RULE' ? 'blue' : ''">{{ typeCn(n.type) }}</span>
          <b class="ell2 grow">{{ n.title }}</b>
        </div>
        <p class="n-sum ell2">{{ n.summary }}</p>
        <div class="n-foot">
          <span class="muted small">{{ fmtDay(n.publishTime || n.createTime) }}</span>
          <span class="grow"></span>
          <span class="muted small">👁 {{ n.views ?? 0 }}</span>
          <span class="read">阅读全文 ›</span>
        </div>
      </div>
      <div v-if="!loading && !list.length" class="empty-box"><div class="e-ico">📢</div>暂时没有公告</div>
      <div v-if="loading" class="empty-box"><van-loading size="22" /></div>
    </div>

    <van-popup v-model:show="showDetail" position="bottom" round :style="{ height: '78%' }">
      <div class="sheet" v-if="detail">
        <div class="sheet-title">{{ detail.title }}</div>
        <div class="d-meta">
          <span class="chip" :class="detail.type === 'EVENT' ? 'gold' : detail.type === 'RULE' ? 'blue' : ''">{{ typeCn(detail.type) }}</span>
          <span class="muted small">{{ fmt(detail.publishTime || detail.createTime) }} · 浏览 {{ detail.views ?? 0 }}</span>
        </div>
        <div class="d-content">{{ detail.content }}</div>
      </div>
      <div v-else class="empty-box" style="padding-top:60px"><van-loading size="22" /></div>
    </van-popup>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import http from '../api'
import { fmt, fmtDay } from '../store'

const router = useRouter()
const list = ref([])
const loading = ref(false)
const showDetail = ref(false)
const detail = ref(null)

function goBack() {
  if (window.history.length > 1) router.back()
  else router.replace('/home')
}
function typeCn(t) { return { ANNOUNCE: '公告', RULE: '规则', EVENT: '活动' }[t] || '公告' }
async function load() {
  loading.value = true
  try {
    const r = await http.get('/api/public/notices', { params: { limit: 30 }, silent: true })
    list.value = r.data || []
  } catch (e) { list.value = [] } finally { loading.value = false }
}
async function openNotice(n) {
  detail.value = null
  showDetail.value = true
  try {
    const r = await http.get(`/api/public/notices/${n.id}`, { silent: true })
    detail.value = r.data
  } catch (e) { showDetail.value = false; showToast(e?.msg || '公告已下线') }
}

onMounted(load)
</script>

<style scoped>
.notices-page { background: var(--bg); min-height: 100vh; padding-bottom: 30px; }
.list { padding: 12px 14px 0; }
.n-item { margin-bottom: 11px; padding: 14px; }
.n-top { display: flex; align-items: center; gap: 6px; }
.n-top b { font-size: 14.5px; line-height: 1.5; }
.n-sum { margin: 8px 0 10px; font-size: 12.5px; color: var(--ink2); line-height: 1.65; }
.n-foot { display: flex; align-items: center; gap: 8px; }
.read { font-size: 12px; color: var(--g); font-weight: 600; }
.d-meta { display: flex; align-items: center; gap: 8px; padding-bottom: 12px; border-bottom: 1px solid var(--line); }
.d-content { margin-top: 14px; font-size: 13.5px; line-height: 1.9; color: var(--ink2); white-space: pre-wrap; word-break: break-word; }
</style>
