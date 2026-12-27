<template>
  <div class="page dash">
    <!-- 顶部问候横幅 -->
    <section class="hero">
      <div class="hero-left">
        <div class="hello">{{ greet }}，{{ store.name }} 👋</div>
        <div class="hero-sub">
          今天是 {{ today }}，校园里又有 <b>{{ ov.todayNew || 0 }}</b> 条新观测提交，
          <b>{{ ov.pending || 0 }}</b> 条等待审核，AI 已累计辅助识别 <b>{{ num(ov.aiCalls) }}</b> 次。
        </div>
        <div class="hero-actions">
          <el-button class="hero-btn primary" @click="router.push('/mine')"><el-icon><Plus /></el-icon>提交观测</el-button>
          <el-button class="hero-btn" @click="router.push('/identify')"><el-icon><Camera /></el-icon>AI 识图</el-button>
          <el-button class="hero-btn" @click="router.push('/chat')"><el-icon><ChatDotRound /></el-icon>问问 AI</el-button>
          <el-button v-if="store.isExpert" class="hero-btn gold" @click="router.push('/audit')"><el-icon><Finished /></el-icon>去审核（{{ ov.pending || 0 }}）</el-button>
        </div>
      </div>
      <div class="hero-right">
        <div class="hero-ring" :style="{ background: ringBg }">
          <div class="ring-inner">
            <b>{{ ov.approveRate ?? 0 }}<small>%</small></b>
            <span>审核通过率</span>
          </div>
        </div>
        <div class="hero-mini">
          <div><span>平均审核时长</span><b>{{ ov.avgAuditHours ?? 0 }} h</b></div>
          <div><span>AI 平均置信度</span><b>{{ pct(ov.avgAiConfidence) }}</b></div>
          <div><span>近 30 天活跃观测员</span><b>{{ ov.activeUsers30d ?? 0 }} 人</b></div>
        </div>
      </div>
      <div class="hero-deco d1"></div><div class="hero-deco d2"></div>
    </section>

    <!-- KPI 卡片 -->
    <section class="kpi-grid">
      <div class="kpi" v-for="k in kpis" :key="k.label">
        <div class="kpi-ico" :style="{ background: k.bg, color: k.color }"><el-icon :size="20"><component :is="k.icon" /></el-icon></div>
        <div class="kpi-body">
          <div class="kpi-label">{{ k.label }}</div>
          <div class="kpi-value">{{ k.value }}<small v-if="k.unit">{{ k.unit }}</small></div>
          <div class="kpi-foot">{{ k.foot }}</div>
        </div>
      </div>
    </section>

    <!-- 趋势 + 类群 -->
    <section class="grid-2">
      <div class="card">
        <div class="card-title">
          <h3>近 12 个月观测趋势</h3>
          <span class="sub">提交量 / 通过量 / 驳回量</span>
        </div>
        <VChart :option="trendOption" height="300px" />
      </div>
      <div class="card">
        <div class="card-title">
          <h3>类群结构</h3>
          <span class="sub">全部观测按类群占比</span>
        </div>
        <VChart :option="categoryOption" height="300px" />
      </div>
    </section>

    <!-- 热门物种 + 最新通过观测 -->
    <section class="grid-2">
      <div class="card">
        <div class="card-title">
          <h3>被确认最多的物种 Top 8</h3>
          <span class="sub">按审核通过记录数</span>
        </div>
        <VChart :option="topOption" height="300px" />
      </div>
      <div class="card">
        <div class="card-title">
          <h3>最新通过审核的观测</h3>
          <el-button text type="primary" size="small" @click="router.push('/observations')">查看全部 →</el-button>
        </div>
        <div class="recent-grid">
          <div class="recent-item" v-for="r in recent" :key="r.id" @click="router.push('/species')">
            <div class="recent-img cover-box">
              <img class="thumb" :src="imgUrl(r.cover || r.speciesCover)" alt="" @error="onImgErr" />
              <span class="cat-chip" :style="{ background: CATEGORY_COLORS[r.category] || '#2f9e6e' }">{{ r.category }}</span>
            </div>
            <div class="recent-meta">
              <b class="ellipsis">{{ r.speciesName || r.proposedName }}</b>
              <span class="ellipsis muted small">{{ r.regionName }} · {{ r.userNickname }}</span>
            </div>
          </div>
          <el-empty v-if="!recent.length" description="暂无数据" :image-size="70" />
        </div>
      </div>
    </section>

    <!-- 周报 + AI 能力面板 -->
    <section class="grid-3">
      <div class="card weekly">
        <div class="card-title">
          <h3>AI 生态洞察周报</h3>
          <el-button size="small" round :loading="reportLoading" @click="loadReport">{{ report ? '重新生成' : '生成周报' }}</el-button>
        </div>
        <div v-if="report" class="weekly-body">
          <div class="weekly-stat" v-for="s in (report.stats?.stats || [])" :key="s.label">
            <span>{{ s.label }}</span><b>{{ s.value }}</b>
          </div>
          <p class="weekly-text">{{ report.report }}</p>
          <div class="weekly-foot muted small">
            由 {{ report.model || '本地大模型' }} 生成 · 耗时 {{ report.costMs }} ms
            <el-tag v-if="report.fallback" size="small" type="warning" effect="plain" style="margin-left:6px">兜底模板</el-tag>
            <el-tag v-else size="small" type="success" effect="plain" style="margin-left:6px">大模型生成</el-tag>
          </div>
        </div>
        <div v-else class="weekly-empty">
          <div class="weekly-ico">📰</div>
          <p>基于实时统计数据，由本地大模型自动撰写本周观测概况、优势类群与保护建议。</p>
          <el-button type="primary" :loading="reportLoading" @click="loadReport">一键生成周报</el-button>
        </div>
      </div>

      <div class="card">
        <div class="card-title"><h3>AI 服务运行概况</h3><span class="sub">近 14 天识别调用</span></div>
        <VChart :option="aiTrendOption" height="120px" />
        <div class="ai-facts">
          <div><span>图像识别调用</span><b>{{ num(ov.aiCalls) }}</b></div>
          <div><span>识别平均耗时</span><b>{{ ov.aiAvgCost || 0 }} ms</b></div>
          <div><span>AI 覆盖率</span><b>{{ ov.aiCoverage ?? 0 }}%</b></div>
          <div><span>问答会话 / 回答</span><b>{{ ov.chatSessions || 0 }} / {{ ov.chatAnswers || 0 }}</b></div>
          <div><span>平台评价均分</span><b>{{ ov.feedbackAvgRating || 0 }} / 5</b></div>
          <div><span>今日小贴士</span><b class="tip-text">{{ tip || '加载中…' }}</b></div>
        </div>
      </div>

      <div class="card">
        <div class="card-title"><h3>专家审核榜</h3><span class="sub">累计审核处理量</span></div>
        <div class="rank-list">
          <div class="rank-item" v-for="(a, i) in auditors" :key="a.name">
            <span class="rank-no" :class="'n' + (i + 1)">{{ i + 1 }}</span>
            <div class="rank-main">
              <div class="rank-top"><b>{{ a.name }}</b><span class="muted small">通过 {{ a.approved }} · 驳回 {{ a.rejected }}</span></div>
              <el-progress :percentage="Math.round(a.value * 100 / maxAudit)" :show-text="false" :stroke-width="6" color="#2f9e6e" />
            </div>
            <span class="rank-val">{{ a.value }}</span>
          </div>
          <el-empty v-if="!auditors.length" description="暂无审核数据" :image-size="60" />
        </div>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import VChart from '@/components/VChart.vue'
import { statsApi, aiApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { imgUrl, CATEGORY_COLORS, pct, numberWithCommas, fmtDateTime } from '@/utils/format'

const router = useRouter()
const store = useUserStore()
const d = ref(null)
const ov = computed(() => d.value?.overview || {})
const recent = ref([])
const report = ref(null)
const reportLoading = ref(false)
const tip = ref('')
const auditors = computed(() => d.value?.auditorRank || [])
const maxAudit = computed(() => Math.max(1, ...auditors.value.map((a) => a.value)))

const num = (n) => numberWithCommas(n ?? 0)
const greet = computed(() => {
  const h = new Date().getHours()
  return h < 6 ? '夜深了' : h < 11 ? '上午好' : h < 13 ? '中午好' : h < 18 ? '下午好' : '晚上好'
})
const today = computed(() => {
  const dt = new Date()
  const w = ['日', '一', '二', '三', '四', '五', '六'][dt.getDay()]
  return `${dt.getFullYear()} 年 ${dt.getMonth() + 1} 月 ${dt.getDate()} 日 星期${w}`
})
const ringBg = computed(() => {
  const p = Math.max(0, Math.min(100, Number(ov.value.approveRate || 0)))
  return `conic-gradient(#f4c95d 0% ${p}%, rgba(255,255,255,.18) ${p}% 100%)`
})

const kpis = computed(() => [
  { label: '观测记录总数', value: num(ov.value.totalObs), unit: '条', foot: `本月新增 ${ov.value.monthNew ?? 0} 条 · 今日 ${ov.value.todayNew ?? 0} 条`, icon: 'Notebook', color: '#1f7a5a', bg: '#e8f4ee' },
  { label: '已通过审核', value: num(ov.value.approved), unit: '条', foot: `本月通过 ${ov.value.monthApproved ?? 0} 条 · 通过率 ${ov.value.approveRate ?? 0}%`, icon: 'CircleCheck', color: '#2f9e6e', bg: '#e6f6ee' },
  { label: '待审核队列', value: num(ov.value.pending), unit: '条', foot: `已驳回 ${ov.value.rejected ?? 0} 条 · 平均审核 ${ov.value.avgAuditHours ?? 0} 小时`, icon: 'Clock', color: '#c07a12', bg: '#fdf3e1' },
  { label: '已收录物种', value: num(ov.value.speciesCount), unit: '种', foot: `活跃观测区域 ${ov.value.activeRegions ?? 0} 个 · 注册用户 ${ov.value.userCount ?? 0} 人`, icon: 'Collection', color: '#3b82c4', bg: '#e8f1fb' }
])

// ---------------- 图表配置 ----------------
const trendOption = computed(() => {
  const t = d.value?.trend || { shortMonths: [], total: [], approved: [], rejected: [] }
  return {
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, icon: 'roundRect', itemWidth: 10, itemHeight: 10, textStyle: { color: '#5b6b64' } },
    grid: { left: 10, right: 14, top: 36, bottom: 6, containLabel: true },
    xAxis: { type: 'category', boundaryGap: false, data: t.shortMonths, axisLine: { lineStyle: { color: '#dbe6e0' } }, axisTick: { show: false }, axisLabel: { color: '#7d8f87' } },
    yAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef3f0' } }, axisLabel: { color: '#7d8f87' } },
    series: [
      { name: '提交量', type: 'line', smooth: true, symbol: 'circle', symbolSize: 5, data: t.total, lineStyle: { width: 2.5, color: '#1f7a5a' }, itemStyle: { color: '#1f7a5a' }, areaStyle: { color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: 'rgba(47,158,110,.28)' }, { offset: 1, color: 'rgba(47,158,110,0)' }] } } },
      { name: '通过量', type: 'line', smooth: true, symbol: 'circle', symbolSize: 4, data: t.approved, lineStyle: { width: 2, color: '#3b82c4' }, itemStyle: { color: '#3b82c4' } },
      { name: '驳回量', type: 'bar', barWidth: 8, data: t.rejected, itemStyle: { color: 'rgba(217,83,79,.55)', borderRadius: [3, 3, 0, 0] } }
    ]
  }
})
const categoryOption = computed(() => {
  const rows = d.value?.category || []
  const total = rows.reduce((s, r) => s + Number(r.total || 0), 0)
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c} 条（{d}%）' },
    legend: { orient: 'vertical', right: 6, top: 'middle', icon: 'circle', textStyle: { color: '#5b6b64' }, formatter: (n) => `${n}` },
    series: [{
      type: 'pie', radius: ['52%', '74%'], center: ['36%', '50%'], avoidLabelOverlap: true,
      itemStyle: { borderColor: '#fff', borderWidth: 3, borderRadius: 6 },
      label: { show: true, position: 'center', formatter: () => `{v|${total}}\n{l|观测总数}`, rich: { v: { fontSize: 24, fontWeight: 700, color: '#1c2b26', lineHeight: 30 }, l: { fontSize: 12, color: '#8a9a93' } } },
      emphasis: { label: { show: true, formatter: '{b}\n{c} 条' } },
      data: rows.map((r) => ({ name: r.name, value: Number(r.total), itemStyle: { color: CATEGORY_COLORS[r.name] || '#2f9e6e' } }))
    }]
  }
})
const topOption = computed(() => {
  const rows = [...(d.value?.topSpecies || [])].slice(0, 8).reverse()
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 6, right: 30, top: 8, bottom: 4, containLabel: true },
    xAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef3f0' } }, axisLabel: { color: '#7d8f87' } },
    yAxis: { type: 'category', data: rows.map((r) => r.name), axisTick: { show: false }, axisLine: { show: false }, axisLabel: { color: '#3d4f47', fontSize: 12 } },
    series: [{
      type: 'bar', barWidth: 12, data: rows.map((r) => Number(r.value)),
      label: { show: true, position: 'right', color: '#4a5c55', fontSize: 12 },
      itemStyle: { borderRadius: [0, 6, 6, 0], color: { type: 'linear', x: 0, y: 0, x2: 1, y2: 0, colorStops: [{ offset: 0, color: '#9ad6bd' }, { offset: 1, color: '#1f7a5a' }] } }
    }]
  }
})
const aiTrendOption = computed(() => {
  const rows = ov.value.aiTrendLast14 || []
  const calls = (d.value?.aiTrend || []).map((x) => ({ day: x.day, calls: x.calls }))
  const data = calls.length ? calls : rows
  const labels = data.map((x) => String(x.day).slice(5))
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 4, right: 8, top: 10, bottom: 2, containLabel: true },
    xAxis: { type: 'category', data: labels, axisTick: { show: false }, axisLine: { lineStyle: { color: '#dbe6e0' } }, axisLabel: { color: '#8a9a93', fontSize: 10, interval: 2 } },
    yAxis: { type: 'value', show: false },
    series: [{ type: 'bar', data: data.map((x) => x.calls), barWidth: '46%', itemStyle: { color: 'rgba(47,158,110,.75)', borderRadius: [4, 4, 0, 0] } }]
  }
})

function onImgErr(e) { e.target.style.visibility = 'hidden' }

async function loadReport() {
  reportLoading.value = true
  try {
    const r = await aiApi.weeklyReport()
    report.value = r.data
  } catch (e) { /* 拦截器已提示 */ } finally { reportLoading.value = false }
}

onMounted(async () => {
  try {
    const r = await statsApi.dashboard()
    d.value = r.data
    recent.value = r.data.recent || []
  } catch (e) { /* ignore */ }
  try {
    const r = await statsApi.recent(8)
    if (r.data?.length) recent.value = r.data
  } catch (e) { /* ignore */ }
  aiApi.tip().then((r) => { tip.value = r.data?.tip || '' }).catch(() => { tip.value = '保持好奇，轻声慢行。' })
  // 若概览中未带 AI 趋势，则用 AI 统计补齐
  if (!d.value?.aiTrend) {
    try {
      const s = await aiApi.stats()
      if (d.value) d.value = { ...d.value, aiTrend: s.data.trend || [] }
    } catch (e) { /* ignore */ }
  }
})
</script>

<style scoped>
.dash { --gap: 16px; }
.hero { position: relative; overflow: hidden; border-radius: 18px; padding: 26px 30px; color: #fff; display: flex; justify-content: space-between; gap: 20px;
  background: linear-gradient(120deg, #0f3b2d 0%, #1b6b50 52%, #2c8c68 100%); box-shadow: 0 14px 34px rgba(20, 80, 58, .22); }
.hello { font-size: 24px; font-weight: 800; letter-spacing: 1px; }
.hero-sub { margin-top: 8px; font-size: 13.5px; color: #cfe7db; line-height: 1.8; }
.hero-sub b { color: #f4c95d; font-size: 15px; }
.hero-actions { margin-top: 18px; display: flex; gap: 10px; flex-wrap: wrap; }
.hero-btn { background: rgba(255, 255, 255, .12); border: 1px solid rgba(255, 255, 255, .22); color: #fff; height: 36px; border-radius: 10px; padding: 0 14px; }
.hero-btn:hover { background: rgba(255, 255, 255, .22); color: #fff; }
.hero-btn.primary { background: #f4c95d; border-color: #f4c95d; color: #3c2b00; font-weight: 700; }
.hero-btn.primary:hover { background: #ffd97a; color: #3c2b00; }
.hero-btn.gold { background: rgba(244, 201, 93, .18); border-color: rgba(244, 201, 93, .55); color: #ffe3a1; }
.hero-right { display: flex; align-items: center; gap: 22px; flex-shrink: 0; }
.hero-ring { width: 128px; height: 128px; border-radius: 50%; display: flex; align-items: center; justify-content: center; }
.ring-inner { width: 98px; height: 98px; border-radius: 50%; background: #14493a; display: flex; flex-direction: column; align-items: center; justify-content: center; }
.ring-inner b { font-size: 26px; line-height: 1; color: #fff; }
.ring-inner b small { font-size: 13px; color: #f4c95d; }
.ring-inner span { font-size: 11px; color: #a7cfbc; margin-top: 4px; }
.hero-mini { display: grid; gap: 8px; }
.hero-mini div { background: rgba(255, 255, 255, .09); border-radius: 10px; padding: 7px 12px; min-width: 190px; display: flex; justify-content: space-between; align-items: center; gap: 14px; }
.hero-mini span { font-size: 12px; color: #b9d8ca; }
.hero-mini b { font-size: 14px; color: #fff; }
.hero-deco { position: absolute; border-radius: 50%; pointer-events: none; }
.hero-deco.d1 { width: 320px; height: 320px; right: -90px; top: -150px; background: radial-gradient(closest-side, rgba(244, 201, 93, .25), transparent); }
.hero-deco.d2 { width: 240px; height: 240px; left: 30%; bottom: -170px; background: radial-gradient(closest-side, rgba(255, 255, 255, .16), transparent); }

.kpi-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: var(--gap); margin-top: var(--gap); }
.kpi { background: #fff; border-radius: var(--ct-radius); padding: 18px; display: flex; gap: 14px; box-shadow: var(--ct-shadow); border: 1px solid rgba(227, 236, 231, .8); }
.kpi-ico { width: 44px; height: 44px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.kpi-label { font-size: 12.5px; color: var(--ct-ink-3); }
.kpi-value { font-size: 26px; font-weight: 800; line-height: 1.25; letter-spacing: .5px; }
.kpi-value small { font-size: 12px; font-weight: 500; color: var(--ct-ink-3); margin-left: 4px; }
.kpi-foot { font-size: 11.5px; color: var(--ct-ink-3); margin-top: 4px; line-height: 1.5; }

.grid-2 { display: grid; grid-template-columns: 1.55fr 1fr; gap: var(--gap); margin-top: var(--gap); }
.grid-2 > .card + .card { margin-top: 0; }
.grid-2 .card { min-width: 0; }
.grid-3 { display: grid; grid-template-columns: 1.25fr 1fr 1fr; gap: var(--gap); margin-top: var(--gap); }
.grid-3 > .card + .card { margin-top: 0; }
.grid-3 .card { min-width: 0; }

.recent-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.recent-item { cursor: pointer; }
.recent-img { height: 84px; margin-bottom: 6px; }
.recent-img .thumb { transition: transform .3s; }
.recent-item:hover .thumb { transform: scale(1.06); }
.cat-chip { position: absolute; left: 6px; top: 6px; color: #fff; font-size: 11px; padding: 0 6px; border-radius: 8px; line-height: 18px; }
.recent-meta b { display: block; font-size: 13px; }
.recent-meta span { display: block; }

.weekly-empty { text-align: center; padding: 14px 10px 6px; color: var(--ct-ink-3); font-size: 13px; line-height: 1.7; }
.weekly-ico { font-size: 34px; margin-bottom: 6px; }
.weekly-body { display: flex; flex-direction: column; gap: 10px; }
.weekly-text { margin: 0; font-size: 13.5px; line-height: 1.9; color: #2c3e37; white-space: pre-wrap; max-height: 230px; overflow: auto; }
.weekly-stat { display: none; }
.weekly-foot { display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }

.ai-facts { display: grid; grid-template-columns: 1fr 1fr; gap: 8px 14px; margin-top: 8px; }
.ai-facts > div { background: var(--ct-green-soft); border-radius: 10px; padding: 8px 10px; display: flex; flex-direction: column; gap: 2px; min-height: 50px; }
.ai-facts span { font-size: 11.5px; color: var(--ct-ink-3); }
.ai-facts b { font-size: 14px; }
.ai-facts .tip-text { font-size: 12px; font-weight: 500; line-height: 1.5; color: #2c3e37; }
.ai-facts > div:last-child { grid-column: span 2; }

.rank-list { display: flex; flex-direction: column; gap: 12px; }
.rank-item { display: flex; align-items: center; gap: 10px; }
.rank-no { width: 22px; height: 22px; border-radius: 7px; display: inline-flex; align-items: center; justify-content: center; font-size: 12px; font-weight: 700; background: #eef3f0; color: #6b7d75; flex-shrink: 0; }
.rank-no.n1 { background: #f4c95d; color: #4a3400; }
.rank-no.n2 { background: #d7e3ea; color: #3d5566; }
.rank-no.n3 { background: #f0c9a8; color: #6b3d18; }
.rank-main { flex: 1; min-width: 0; }
.rank-top { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 3px; gap: 8px; }
.rank-top b { font-size: 13px; }
.rank-val { font-weight: 700; font-size: 15px; width: 34px; text-align: right; }

@media (max-width: 1500px) {
  .grid-2 { grid-template-columns: 1fr 1fr; }
  .grid-3 { grid-template-columns: 1fr 1fr; }
  .grid-3 .weekly { grid-column: span 2; }
}
@media (max-width: 1250px) {
  .kpi-grid { grid-template-columns: repeat(2, 1fr); }
  .grid-2, .grid-3 { grid-template-columns: 1fr; }
  .grid-3 .weekly { grid-column: span 1; }
  .hero-right { display: none; }
}
</style>
