<template>
  <div class="page-plain myobs">
    <van-nav-bar title="我的观测" left-text="返回" left-arrow fixed placeholder @click-left="goBack" />

    <section class="card stat-card" v-if="st">
      <div class="st"><b>{{ st.total }}</b><span>全部</span></div>
      <div class="st ok"><b>{{ st.approved }}</b><span>已通过</span></div>
      <div class="st warn"><b>{{ st.pending }}</b><span>待审核</span></div>
      <div class="st red"><b>{{ st.rejected }}</b><span>已驳回</span></div>
    </section>

    <div class="filter">
      <span v-for="t in tabs" :key="t.value" class="ftab" :class="{ on: status === t.value }" @click="switchTab(t.value)">{{ t.text }}</span>
      <span class="grow"></span>
      <button class="add-btn" @click="router.push('/identify')">＋ 新观测</button>
    </div>

    <div class="list">
      <div class="card o-item" v-for="o in list" :key="o.id" @click="openDetail(o)">
        <div class="o-cover"><img class="img" :src="imgUrl(o.cover || o.speciesCover)" alt="" @error="hide" /></div>
        <div class="grow o-main">
          <div class="o-top">
            <b class="ell">{{ o.proposedName }}</b>
            <span class="chip" :class="statusCls(o.status)">{{ STATUS_CN[o.status] || o.status }}</span>
          </div>
          <p class="o-desc ell2">{{ o.description || '—' }}</p>
          <p class="o-meta muted small">📍 {{ o.regionName || '校园' }} · {{ fmt(o.observedAt) }}</p>
          <p v-if="o.status === 'REJECTED' && o.rejectReason" class="o-reject ell2">驳回理由：{{ o.rejectReason }}</p>
        </div>
      </div>

      <div v-if="loading" class="loading-line"><van-loading size="20" /> 加载中…</div>
      <div v-if="!loading && !list.length" class="empty-box"><div class="e-ico">📋</div>还没有观测记录，点击右上角「新观测」去记录一条吧</div>
      <button v-if="!loading && list.length < total" class="more-btn" @click="loadMore">加载更多</button>
      <p v-if="!loading && list.length && list.length >= total" class="end-line">— 共 {{ total }} 条记录 —</p>
    </div>

    <!-- 详情弹层 -->
    <van-popup v-model:show="showDetail" position="bottom" round :style="{ height: '82%' }">
      <div class="sheet" v-if="detail">
        <div class="sheet-title">观测记录详情</div>
        <div class="d-images" v-if="detail.images?.length">
          <div class="d-img" v-for="im in detail.images" :key="im.id"><img class="img" :src="imgUrl(im.url)" alt="" /></div>
        </div>
        <div class="d-head">
          <b>{{ detail.speciesName || detail.proposedName }}</b>
          <span class="chip" :class="statusCls(detail.status)">{{ STATUS_CN[detail.status] }}</span>
        </div>
        <div class="kv-grid">
          <div class="kv"><span>观测编号</span><b>{{ detail.obsNo }}</b></div>
          <div class="kv"><span>上报物种</span><b>{{ detail.proposedName }}</b></div>
          <div class="kv"><span>类群</span><b>{{ detail.category }}</b></div>
          <div class="kv"><span>数量</span><b>{{ detail.count }}</b></div>
          <div class="kv"><span>观测区域</span><b>{{ detail.regionName }}</b></div>
          <div class="kv"><span>观察时间</span><b>{{ fmt(detail.observedAt) }}</b></div>
          <div class="kv"><span>生境</span><b>{{ detail.habitat || '—' }}</b></div>
          <div class="kv"><span>天气</span><b>{{ detail.weather || '—' }}</b></div>
          <div class="kv" v-if="detail.speciesName"><span>审核确认</span><b>{{ detail.speciesName }}（{{ detail.speciesLatin }}）</b></div>
          <div class="kv" v-if="detail.auditUserName"><span>审核专家</span><b>{{ detail.auditUserName }}</b></div>
          <div class="kv" v-if="detail.auditTime"><span>审核时间</span><b>{{ fmt(detail.auditTime) }}</b></div>
          <div class="kv" v-if="detail.aiConfidence != null"><span>AI 置信度</span><b>{{ pct(detail.aiConfidence) }}</b></div>
        </div>
        <div class="d-block">
          <h4>观测描述</h4>
          <p>{{ detail.description }}</p>
        </div>
        <div class="d-block reject" v-if="detail.rejectReason">
          <h4>驳回理由</h4>
          <p>{{ detail.rejectReason }}</p>
        </div>
        <div class="d-block" v-if="detail.aiCandidates?.length">
          <h4>提交时的 AI 候选</h4>
          <div class="cand-tags">
            <span v-for="(c, i) in detail.aiCandidates" :key="i" class="cand-tag">{{ c.name }} · {{ pct(c.confidence) }}</span>
          </div>
        </div>
        <button v-if="detail.status !== 'APPROVED'" class="withdraw-btn" @click="withdraw(detail)">撤回这条观测</button>
      </div>
      <div v-else class="empty-box" style="padding-top:60px"><van-loading size="22" /></div>
    </van-popup>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import http from '../api'
import { imgUrl, fmt, pct, STATUS_CN } from '../store'

const router = useRouter()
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

function goBack() {
  if (window.history.length > 1) router.back()
  else router.replace('/mine')
}
function hide(e) { e.target.style.visibility = 'hidden' }
function statusCls(s) { return { PENDING: 'gold', APPROVED: '', REJECTED: 'red' }[s] || 'gray' }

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
  } catch (e) { showDetail.value = false; showToast(e?.msg || '加载失败') }
}
async function withdraw(o) {
  try {
    await showConfirmDialog({ title: '撤回观测', message: `确定撤回「${o.proposedName}」这条观测吗？撤回后记录将被删除。` })
  } catch (e) { return }
  try {
    await http.delete(`/api/observation/${o.id}`, { silent: true })
    showSuccessToast('已撤回')
    showDetail.value = false
    list.value = []
    load(true)
    loadStats()
  } catch (e) { showToast(e?.msg || '撤回失败') }
}

onMounted(() => { loadStats(); load(true) })
</script>

<style scoped>
.myobs { background: var(--bg); min-height: 100vh; padding-bottom: 30px; }
.stat-card { display: grid; grid-template-columns: repeat(4, 1fr); text-align: center; margin: 12px 14px 0; padding: 14px 4px; }
.st b { display: block; font-size: 20px; font-weight: 800; }
.st span { font-size: 11.5px; color: var(--ink3); margin-top: 2px; display: block; }
.st.ok b { color: var(--g2); } .st.warn b { color: #c07a12; } .st.red b { color: #c0392b; }
.filter { display: flex; align-items: center; gap: 8px; padding: 12px 14px 2px; overflow-x: auto; }
.ftab { flex: none; padding: 6px 14px; border-radius: 16px; background: #fff; border: 1px solid var(--line); font-size: 12.5px; color: var(--ink2); }
.ftab.on { background: var(--g-soft); color: var(--g); border-color: #bfe0d0; font-weight: 700; }
.add-btn { flex: none; height: 30px; padding: 0 12px; border-radius: 15px; border: none; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-size: 12.5px; font-weight: 700; }
.list { padding: 10px 14px 0; }
.o-item { display: flex; gap: 11px; padding: 10px; margin-bottom: 10px; }
.o-cover { width: 78px; height: 78px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
.o-main { min-width: 0; }
.o-top { display: flex; align-items: center; gap: 8px; }
.o-top b { font-size: 14.5px; flex: 1; }
.o-desc { margin: 5px 0 4px; font-size: 12.5px; color: var(--ink2); line-height: 1.55; }
.o-meta { margin: 0; }
.o-reject { margin: 4px 0 0; font-size: 11.5px; color: #c0392b; }
.loading-line { text-align: center; color: var(--ink3); font-size: 12.5px; padding: 12px 0; display: flex; align-items: center; justify-content: center; gap: 8px; }
.more-btn { display: block; width: 100%; height: 42px; margin: 6px 0 10px; border-radius: 21px; border: 1px solid #bfe0d0; background: #fff; color: var(--g); font-size: 13.5px; font-weight: 700; }
.end-line { text-align: center; font-size: 11.5px; color: #a9b8b1; padding: 8px 0; margin: 0; }
.d-images { display: flex; gap: 8px; margin-bottom: 10px; overflow-x: auto; }
.d-img { width: 120px; height: 120px; border-radius: 12px; overflow: hidden; flex: none; background: #e9f1ec; }
.d-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px; }
.d-head b { font-size: 16.5px; }
.kv-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.kv { background: #f6faf8; border-radius: 10px; padding: 8px 10px; }
.kv span { display: block; font-size: 11px; color: var(--ink3); }
.kv b { display: block; font-size: 12.5px; font-weight: 600; margin-top: 3px; word-break: break-all; }
.d-block { margin-top: 14px; }
.d-block h4 { margin: 0 0 6px; font-size: 13.5px; }
.d-block p { margin: 0; font-size: 13px; line-height: 1.75; color: var(--ink2); }
.d-block.reject p { color: #c0392b; }
.cand-tags { display: flex; flex-wrap: wrap; gap: 6px; }
.cand-tag { font-size: 12px; padding: 4px 10px; border-radius: 12px; background: var(--g-soft); color: var(--g); }
.withdraw-btn { width: 100%; height: 44px; margin: 20px 0 6px; border-radius: 22px; border: 1px solid #f0c9c4; background: #fff; color: #c0392b; font-size: 14px; font-weight: 700; }
</style>
