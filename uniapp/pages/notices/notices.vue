<template>
  <view class="page-plain notices-page">
    <view class="nav-bar">
      <view class="nav-inner">
        <view class="nav-back" @click="goBack"><text>‹</text></view>
        <text class="nav-title">校园公告</text>
      </view>
    </view>
    <view class="nav-holder"></view>

    <view class="list">
      <view class="card n-item" v-for="n in list" :key="n.id" @click="openNotice(n)">
        <view class="n-top">
          <text v-if="n.top === 1 || n.top === true" class="chip red">置顶</text>
          <text class="chip" :class="n.type === 'EVENT' ? 'gold' : n.type === 'RULE' ? 'blue' : ''">{{ typeCn(n.type) }}</text>
          <text class="n-title">{{ n.title }}</text>
        </view>
        <text class="n-sum">{{ n.summary }}</text>
        <view class="n-foot">
          <text class="muted small">{{ fmtDay(n.publishTime || n.createTime) }}</text>
          <view class="grow"></view>
          <text class="muted small">👁 {{ n.views ?? 0 }}</text>
          <text class="read">阅读全文 ›</text>
        </view>
      </view>
      <view v-if="!loading && !list.length" class="empty-box"><view class="e-ico">📢</view>暂时没有公告</view>
      <view v-if="loading" class="empty-box">加载中…</view>
    </view>

    <view class="mask" v-if="showDetail" @click="showDetail = false">
      <view class="sheet" style="height:78vh" @click.stop>
        <template v-if="detail">
          <view class="sheet-title">{{ detail.title }}</view>
          <view class="d-meta">
            <text class="chip" :class="detail.type === 'EVENT' ? 'gold' : detail.type === 'RULE' ? 'blue' : ''">{{ typeCn(detail.type) }}</text>
            <text class="muted small">{{ fmt(detail.publishTime || detail.createTime) }} · 浏览 {{ detail.views ?? 0 }}</text>
          </view>
          <text class="d-content">{{ detail.content }}</text>
        </template>
        <view v-else class="empty-box" style="padding-top:60px">加载中…</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http from '../../common/http'
import { fmt, fmtDay } from '../../common/store'
import { back, toast } from '../../common/nav'

const list = ref([])
const loading = ref(false)
const showDetail = ref(false)
const detail = ref(null)

function goBack() { back('/pages/home/home') }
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
  } catch (e) { showDetail.value = false; toast((e && e.msg) || '公告已下线') }
}

onLoad(() => {
  if (!uni.getStorageSync('ct_m_token')) { uni.reLaunch({ url: '/pages/login/login' }); return }
  load()
})
</script>

<style scoped>
.notices-page { background: var(--bg); min-height: 100vh; padding-bottom: 30px; }
.list { padding: 12px 14px 0; }
.n-item { margin-bottom: 11px; padding: 14px; }
.n-top { display: flex; align-items: center; gap: 6px; }
.n-title { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; font-size: 14.5px; line-height: 1.5; font-weight: 700; flex: 1; }
.n-sum { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; margin: 8px 0 10px; font-size: 12.5px; color: var(--ink2); line-height: 1.65; }
.n-foot { display: flex; align-items: center; gap: 8px; }
.read { font-size: 12px; color: var(--g); font-weight: 600; }
.d-meta { display: flex; align-items: center; gap: 8px; padding-bottom: 12px; border-bottom: 1px solid var(--line); }
.d-content { display: block; margin-top: 14px; font-size: 13.5px; line-height: 1.9; color: var(--ink2); white-space: pre-wrap; word-break: break-word; }
</style>
