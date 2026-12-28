<template>
  <view class="page-plain myobs">
    <view class="nav-bar">
      <view class="nav-inner">
        <view class="nav-back" @click="goBack"><text>‹</text></view>
        <text class="nav-title">我的观测</text>
      </view>
    </view>
    <view class="nav-holder"></view>

    <view class="card stat-card" v-if="st">
      <view class="st"><text class="st-n">{{ st.total }}</text><text class="st-l">全部</text></view>
      <view class="st ok"><text class="st-n">{{ st.approved }}</text><text class="st-l">已通过</text></view>
      <view class="st warn"><text class="st-n">{{ st.pending }}</text><text class="st-l">待审核</text></view>
      <view class="st red"><text class="st-n">{{ st.rejected }}</text><text class="st-l">已驳回</text></view>
    </view>

    <view class="filter">
      <text v-for="t in tabs" :key="t.value" class="ftab" :class="{ on: status === t.value }" @click="switchTab(t.value)">{{ t.text }}</text>
      <view class="grow"></view>
      <view class="add-btn" @click="newObs">＋ 新观测</view>
    </view>

    <view class="list">
      <view class="card o-item" v-for="o in list" :key="o.id" @click="openDetail(o)">
        <view class="o-cover"><image class="img" :src="imgUrl(o.cover || o.speciesCover)" mode="aspectFill" /></view>
        <view class="grow o-main">
          <view class="o-top">
            <text class="o-name">{{ o.proposedName }}</text>
            <text class="chip" :class="statusCls(o.status)">{{ STATUS_CN[o.status] || o.status }}</text>
          </view>
          <text class="o-desc">{{ o.description || '—' }}</text>
          <text class="o-meta">📍 {{ o.regionName || '校园' }} · {{ fmt(o.observedAt) }}</text>
          <text v-if="o.status === 'REJECTED' && o.rejectReason" class="o-reject">驳回理由：{{ o.rejectReason }}</text>
        </view>
      </view>

      <view v-if="loading" class="loading-line">加载中…</view>
      <view v-if="!loading && !list.length" class="empty-box"><view class="e-ico">📋</view>还没有观测记录，点击右上角「新观测」去记录一条吧</view>
      <view v-if="!loading && list.length < total" class="more-btn" @click="loadMore"><text>加载更多</text></view>
      <text v-if="!loading && list.length && list.length >= total" class="end-line">— 共 {{ total }} 条记录 —</text>
    </view>

    <!-- 详情弹层 -->
    <view class="mask" v-if="showDetail" @click="showDetail = false">
      <view class="sheet" style="height:82vh" @click.stop>
        <view class="sheet-title">观测记录详情</view>
        <template v-if="detail">
          <view class="d-images" v-if="detail.images && detail.images.length">
            <view class="d-img" v-for="im in detail.images" :key="im.id"><image class="img" :src="imgUrl(im.url)" mode="aspectFill" /></view>
          </view>
          <view class="d-head">
            <text class="d-name">{{ detail.speciesName || detail.proposedName }}</text>
            <text class="chip" :class="statusCls(detail.status)">{{ STATUS_CN[detail.status] }}</text>
          </view>
          <view class="kv-grid">
            <view class="kv"><text class="k">观测编号</text><text class="v">{{ detail.obsNo }}</text></view>
            <view class="kv"><text class="k">上报物种</text><text class="v">{{ detail.proposedName }}</text></view>
            <view class="kv"><text class="k">类群</text><text class="v">{{ detail.category }}</text></view>
            <view class="kv"><text class="k">数量</text><text class="v">{{ detail.count }}</text></view>
            <view class="kv"><text class="k">观测区域</text><text class="v">{{ detail.regionName }}</text></view>
            <view class="kv"><text class="k">观察时间</text><text class="v">{{ fmt(detail.observedAt) }}</text></view>
            <view class="kv"><text class="k">生境</text><text class="v">{{ detail.habitat || '—' }}</text></view>
            <view class="kv"><text class="k">天气</text><text class="v">{{ detail.weather || '—' }}</text></view>
            <view class="kv" v-if="detail.speciesName"><text class="k">审核确认</text><text class="v">{{ detail.speciesName }}（{{ detail.speciesLatin }}）</text></view>
            <view class="kv" v-if="detail.auditUserName"><text class="k">审核专家</text><text class="v">{{ detail.auditUserName }}</text></view>
            <view class="kv" v-if="detail.auditTime"><text class="k">审核时间</text><text class="v">{{ fmt(detail.auditTime) }}</text></view>
            <view class="kv" v-if="detail.aiConfidence != null"><text class="k">AI 置信度</text><text class="v">{{ pct(detail.aiConfidence) }}</text></view>
          </view>
          <view class="d-block">
            <text class="d-h4">观测描述</text>
            <text class="d-p">{{ detail.description }}</text>
          </view>
          <view class="d-block reject" v-if="detail.rejectReason">
            <text class="d-h4">驳回理由</text>
            <text class="d-p">{{ detail.rejectReason }}</text>
          </view>
          <view class="d-block" v-if="detail.aiCandidates && detail.aiCandidates.length">
            <text class="d-h4">提交时的 AI 候选</text>
            <view class="cand-tags">
              <text v-for="(c, i) in detail.aiCandidates" :key="i" class="cand-tag">{{ c.name }} · {{ pct(c.confidence) }}</text>
            </view>
          </view>
          <view v-if="detail.status !== 'APPROVED'" class="withdraw-btn" @click="withdraw(detail)"><text>撤回这条观测</text></view>
        </template>
        <view v-else class="empty-box" style="padding-top:60px">加载中…</view>
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import http from '../../common/http'
import { imgUrl, fmt, pct, STATUS_CN } from '../../common/store'
import { back, confirm, okToast, toast } from '../../common/nav'

const tabs = [
  { text: '全部', value: '' },
  { text: '待审核', value: 'PENDING' },
  { text: '已通过', value: 'APPROVED' },
  { text: '已驳回', value: 'REJECTED' }
]
const status = ref('')
const list = ref([])
const total = ref(0)
const page = ref(1)
const size = 10
const loading = ref(false)
const st = ref(null)
const showDetail = ref(false)
const detail = ref(null)

function goBack() { back('/pages/mine/mine') }
function statusCls(s) { return { PENDING: 'gold', APPROVED: '', REJECTED: 'red' }[s] || 'gray' }
function newObs() { uni.reLaunch({ url: '/pages/identify/identify' }) }

async function loadStats() {
  try { const r = await http.get('/api/observation/my/stats', { silent: true }); st.value = r.data } catch (e) { /* ignore */ }
}
async function load(reset = false) {
  if (loading.value) return
  if (reset) page.value = 1
  loading.value = true
  try {
    const r = await http.get('/api/observation/my', { params: { status: status.value, page: page.value, size }, silent: true })
    const d = r.data || { records: [], total: 0 }
    total.value = d.total || 0
    list.value = reset ? (d.records || []) : list.value.concat(d.records || [])
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function switchTab(v) { if (status.value === v) return; status.value = v; list.value = []; load(true) }
function loadMore() { page.value += 1; load(false) }

async function openDetail(o) {
  detail.value = null
  showDetail.value = true
  try {
    const r = await http.get(`/api/observation/${o.id}`, { silent: true })
    detail.value = r.data
  } catch (e) { showDetail.value = false; toast((e && e.msg) || '加载失败') }
}
async function withdraw(o) {
  const yes = await confirm('撤回观测', `确定撤回「${o.proposedName}」这条观测吗？撤回后记录将被删除。`)
  if (!yes) return
  try {
    await http.delete(`/api/observation/${o.id}`, { silent: true })
    okToast('已撤回')
    showDetail.value = false
    list.value = []
    load(true)
    loadStats()
  } catch (e) { toast((e && e.msg) || '撤回失败') }
}

onLoad(() => { if (!uni.getStorageSync('ct_m_token')) uni.reLaunch({ url: '/pages/login/login' }) })
onShow(() => { loadStats(); load(true) })
</script>

<style scoped>
.myobs { background: var(--bg); min-height: 100vh; padding-bottom: 30px; }
.stat-card { display: grid; grid-template-columns: repeat(4, 1fr); text-align: center; margin: 12px 14px 0; padding: 14px 4px; }
.st { display: flex; flex-direction: column; }
.st-n { font-size: 20px; font-weight: 800; }
.st-l { font-size: 11.5px; color: var(--ink3); margin-top: 2px; }
.st.ok .st-n { color: var(--g2); } .st.warn .st-n { color: #c07a12; } .st.red .st-n { color: #c0392b; }
.filter { display: flex; align-items: center; gap: 8px; padding: 12px 14px 2px; overflow-x: auto; }
.ftab { flex: none; padding: 6px 14px; border-radius: 16px; background: #fff; border: 1px solid var(--line); font-size: 12.5px; color: var(--ink2); }
.ftab.on { background: var(--g-soft); color: var(--g); border-color: #bfe0d0; font-weight: 700; }
.add-btn { flex: none; height: 30px; padding: 0 12px; border-radius: 15px; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-size: 12.5px; font-weight: 700; display: flex; align-items: center; }
.list { padding: 10px 14px 0; }
.o-item { display: flex; gap: 11px; padding: 10px; margin-bottom: 10px; }
.o-cover { width: 78px; height: 78px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
.o-main { min-width: 0; }
.o-top { display: flex; align-items: center; gap: 8px; }
.o-name { font-size: 14.5px; font-weight: 700; flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.o-desc { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; margin: 5px 0 4px; font-size: 12.5px; color: var(--ink2); line-height: 1.55; }
.o-meta { display: block; font-size: 11.5px; color: var(--ink3); }
.o-reject { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; margin-top: 4px; font-size: 11.5px; color: #c0392b; }
.d-images { display: flex; gap: 8px; margin-bottom: 10px; overflow-x: auto; }
.d-img { width: 120px; height: 120px; border-radius: 12px; overflow: hidden; flex: none; background: #e9f1ec; }
.d-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.d-name { font-size: 16.5px; font-weight: 700; }
.kv-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.kv { background: #f6faf8; border-radius: 10px; padding: 8px 10px; }
.kv .k { display: block; font-size: 11px; color: var(--ink3); }
.kv .v { display: block; font-size: 12.5px; font-weight: 600; margin-top: 3px; word-break: break-all; }
.d-block { margin-top: 14px; }
.d-h4 { display: block; margin-bottom: 6px; font-size: 13.5px; font-weight: 700; }
.d-p { display: block; font-size: 13px; line-height: 1.75; color: var(--ink2); }
.d-block.reject .d-p { color: #c0392b; }
.cand-tags { display: flex; flex-wrap: wrap; gap: 6px; }
.cand-tag { font-size: 12px; padding: 4px 10px; border-radius: 12px; background: var(--g-soft); color: var(--g); }
.withdraw-btn { height: 44px; margin: 20px 0 6px; border-radius: 22px; border: 1px solid #f0c9c4; background: #fff; color: #c0392b; font-size: 14px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
</style>
