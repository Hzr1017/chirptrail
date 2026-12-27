<template>
  <div class="screen">
    <!-- 头部 -->
    <header class="sc-head">
      <div class="sc-left">
        <span class="sc-tag">校园生物多样性 · 实时数据大屏</span>
      </div>
      <div class="sc-title">
        <div class="sc-logo">🦋</div>
        <h1>虫鸣鸟迹 · 校园生物多样性观测数据大屏</h1>
      </div>
      <div class="sc-right">
        <span class="sc-clock">{{ clock }}</span>
        <span class="sc-live"><i></i>数据每 15 秒自动刷新</span>
        <button class="sc-btn" @click="router.push('/dashboard')">返回工作台</button>
      </div>
    </header>

    <!-- 主体三列 -->
    <main class="sc-main">
      <!-- 左列 -->
      <section class="sc-col">
        <div class="panel">
          <h2>观测总览</h2>
          <div class="ov-grid">
            <div class="ov"><b class="g">{{ num(ov.totalObs) }}</b><span>观测记录总数</span></div>
            <div class="ov"><b class="y">{{ num(ov.approved) }}</b><span>已通过审核</span></div>
            <div class="ov"><b class="o">{{ num(ov.pending) }}</b><span>待审核</span></div>
            <div class="ov"><b class="r">{{ num(ov.rejected) }}</b><span>已驳回</span></div>
            <div class="ov"><b class="b">{{ ov.speciesCount ?? 0 }}</b><span>收录物种</span></div>
            <div class="ov"><b class="b">{{ ov.userCount ?? 0 }}</b><span>注册用户</span></div>
            <div class="ov"><b class="g">{{ ov.approveRate ?? 0 }}%</b><span>审核通过率</span></div>
            <div class="ov"><b class="y">{{ ov.avgAuditHours ?? 0 }}h</b><span>平均审核时长</span></div>
          </div>
          <div class="ov-foot">
            <span>今日新增 <b>{{ ov.todayNew ?? 0 }}</b> 条</span>
            <span>本月新增 <b>{{ ov.monthNew ?? 0 }}</b> 条</span>
            <span>近 30 天活跃观测员 <b>{{ ov.activeUsers30d ?? 0 }}</b> 人</span>
          </div>
        </div>

        <div class="panel">
          <h2>类群结构 <em>按观测记录数</em></h2>
          <VChart :option="catOption" height="236px" />
        </div>

        <div class="panel">
          <h2>区域分布 <em>各观测样区占比</em></h2>
          <div class="rg-list">
            <div class="rg-item" v-for="(r, i) in region" :key="r.name">
              <span class="rg-name">{{ r.name }}</span>
              <div class="rg-bar"><i :style="{ width: Math.max(3, r.percent) + '%', background: rgColors[i % rgColors.length] }"></i></div>
              <span class="rg-val">{{ r.value }} <em>{{ r.percent }}%</em></span>
            </div>
          </div>
        </div>
      </section>

      <!-- 中列 -->
      <section class="sc-col center">
        <div class="kpi-row">
          <div class="kpi"><div class="kpi-ico g">📸</div><div><b>{{ num(ov.totalObs) }}</b><span>累计观测</span></div></div>
          <div class="kpi"><div class="kpi-ico y">✅</div><div><b>{{ num(ov.approved) }}</b><span>审核通过</span></div></div>
          <div class="kpi"><div class="kpi-ico b">🦋</div><div><b>{{ ov.speciesCount ?? 0 }}</b><span>物种图鉴</span></div></div>
          <div class="kpi"><div class="kpi-ico o">🤖</div><div><b>{{ num(ov.aiCalls) }}</b><span>AI 识别次数</span></div></div>
        </div>

        <div class="panel trend-panel">
          <h2>近 12 个月观测趋势 <em>提交 / 通过 / 驳回</em></h2>
          <VChart :option="trendOption" height="288px" />
        </div>

        <div class="panel">
          <h2>最新通过审核的观测 <em>实时动态</em></h2>
          <div class="feed">
            <div class="feed-item" v-for="r in recent.slice(0, 8)" :key="r.id">
              <div class="feed-img"><img :src="imgUrl(r.cover || r.speciesCover)" alt="" @error="onImgErr" /></div>
              <div class="feed-main">
                <b>{{ r.speciesName || r.proposedName }}</b>
                <span>{{ r.regionName }} · {{ r.userNickname }} · {{ shortTime(r.observedAt) }}</span>
              </div>
              <span class="feed-cat" :style="{ background: CATEGORY_COLORS[r.category] || '#2f9e6e' }">{{ r.category }}</span>
            </div>
            <div v-if="!recent.length" class="feed-empty">暂无最新动态</div>
          </div>
        </div>
      </section>

      <!-- 右列 -->
      <section class="sc-col">
        <div class="panel">
          <h2>被确认最多的物种 <em>Top 8</em></h2>
          <VChart :option="topOption" height="252px" />
        </div>

        <div class="panel">
          <h2>观察时段分布 <em>0~23 时</em></h2>
          <VChart :option="hourOption" height="208px" />
        </div>

        <div class="panel">
          <h2>AI 应用与审核效率</h2>
          <div class="ai-grid">
            <div><span>图像识别调用</span><b>{{ num(ov.aiCalls) }}</b></div>
            <div><span>识别平均耗时</span><b>{{ ov.aiAvgCost ?? 0 }} ms</b></div>
            <div><span>AI 覆盖率</span><b>{{ ov.aiCoverage ?? 0 }}%</b></div>
            <div><span>问答回复数</span><b>{{ ov.chatAnswers ?? 0 }}</b></div>
            <div><span>平台评分</span><b>{{ ov.feedbackAvgRating || 0 }} / 5</b></div>
            <div><span>活跃区域</span><b>{{ ov.activeRegions ?? 0 }} 个</b></div>
          </div>
          <div class="rank">
            <div class="rank-title">专家审核榜</div>
            <div class="rank-item" v-for="(a, i) in auditors" :key="a.name">
              <span class="rk" :class="'r' + (i + 1)">{{ i + 1 }}</span>
              <span class="rk-name">{{ a.name }}</span>
              <div class="rk-bar"><i :style="{ width: Math.max(4, a.value * 100 / maxAudit) + '%' }"></i></div>
              <b>{{ a.value }}</b>
            </div>
          </div>
        </div>
      </section>
    </main>

    <footer class="sc-foot">
      <span>数据来源：虫鸣鸟迹 · 校园生物多样性公民观测与智能识别平台</span>
      <span>AI 能力：本地大模型（{{ modelName }}）+ ONNX MobileNetV2 图像分类</span>
      <span>最近刷新：{{ refreshedAt }}</span>
    </footer>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import VChart from '@/components/VChart.vue'
import { statsApi, aiApi, obsApi } from '@/api'
import { imgUrl, numberWithCommas, CATEGORY_COLORS, shortTime, pct } from '@/utils/format'

const router = useRouter()
const d = ref(null)
const ov = computed(() => d.value?.overview || {})
const recent = ref([])
const trend = ref({ shortMonths: [], total: [], approved: [], rejected: [] })
const region = computed(() => d.value?.region || [])
const auditors = computed(() => d.value?.auditorRank || [])
const maxAudit = computed(() => Math.max(1, ...auditors.value.map((a) => a.value)))
const modelName = ref('本地大模型')
const clock = ref('')
const refreshedAt = ref('')
const rgColors = ['#36d399', '#4f9cf9', '#f6c344', '#b88bf5', '#ff8f6b', '#2fd4c4']
let timer = null, clk = null
const num = (n) => numberWithCommas(n ?? 0)
function onImgErr(e) { e.target.style.visibility = 'hidden' }

const axisStyle = { axisLine: { lineStyle: { color: 'rgba(160, 220, 195, .25)' } }, axisTick: { show: false }, axisLabel: { color: '#9fc4b5' } }
const splitStyle = { splitLine: { lineStyle: { color: 'rgba(160, 220, 195, .10)' } } }

const catOption = computed(() => {
  const rows = d.value?.category || []
  return {
    tooltip: { trigger: 'item', formatter: '{b}：{c} 条（{d}%）' },
    legend: { right: 4, top: 'middle', orient: 'vertical', icon: 'circle', textStyle: { color: '#b7d8ca', fontSize: 12 }, itemWidth: 8, itemHeight: 8 },
    series: [{
      type: 'pie', radius: ['46%', '72%'], center: ['34%', '52%'], padAngle: 2,
      itemStyle: { borderColor: 'rgba(8, 30, 24, .9)', borderWidth: 2, borderRadius: 5 },
      label: { show: false },
      emphasis: { scale: true, scaleSize: 6, label: { show: true, formatter: '{b}\n{c} 条', color: '#fff', fontSize: 13 } },
      data: rows.map((r) => ({ name: r.name, value: Number(r.total), itemStyle: { color: CATEGORY_COLORS[r.name] || '#2f9e6e' } }))
    }]
  }
})

const trendOption = computed(() => {
  const t = trend.value
  return {
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, icon: 'roundRect', itemWidth: 12, itemHeight: 6, textStyle: { color: '#b7d8ca', fontSize: 12 } },
    grid: { left: 12, right: 16, top: 34, bottom: 6, containLabel: true },
    xAxis: { type: 'category', boundaryGap: false, data: t.shortMonths, ...axisStyle },
    yAxis: { type: 'value', ...axisStyle, ...splitStyle },
    series: [
      { name: '提交量', type: 'line', smooth: true, symbol: 'circle', symbolSize: 6, data: t.total, lineStyle: { width: 3, color: '#36d399' }, itemStyle: { color: '#36d399' }, areaStyle: { color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: 'rgba(54,211,153,.38)' }, { offset: 1, color: 'rgba(54,211,153,0)' }] } } },
      { name: '通过量', type: 'line', smooth: true, symbol: 'circle', symbolSize: 5, data: t.approved, lineStyle: { width: 2, color: '#4f9cf9' }, itemStyle: { color: '#4f9cf9' } },
      { name: '驳回量', type: 'bar', barWidth: 9, data: t.rejected, itemStyle: { color: 'rgba(255, 111, 101, .7)', borderRadius: [3, 3, 0, 0] } }
    ]
  }
})

const topOption = computed(() => {
  const rows = [...(d.value?.topSpecies || [])].slice(0, 8).reverse()
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 6, right: 34, top: 6, bottom: 2, containLabel: true },
    xAxis: { type: 'value', ...axisStyle, ...splitStyle },
    yAxis: { type: 'category', data: rows.map((r) => r.name), ...axisStyle, axisLabel: { color: '#d5ece2', fontSize: 12 } },
    series: [{
      type: 'bar', barWidth: 10, data: rows.map((r) => Number(r.value)),
      label: { show: true, position: 'right', color: '#ffe3a1', fontSize: 12, fontWeight: 700 },
      itemStyle: { borderRadius: [0, 5, 5, 0], color: { type: 'linear', x: 0, y: 0, x2: 1, y2: 0, colorStops: [{ offset: 0, color: 'rgba(54,211,153,.25)' }, { offset: 1, color: '#36d399' }] } }
    }]
  }
})

const hourOption = computed(() => {
  const rows = d.value?.hourDist || []
  return {
    tooltip: { trigger: 'axis', formatter: (p) => `${p[0].value}:00 ~ ${p[0].value}:59　观测 ${p[0].data} 条` },
    grid: { left: 8, right: 10, top: 14, bottom: 2, containLabel: true },
    xAxis: { type: 'category', data: rows.map((r) => r.hour), ...axisStyle, axisLabel: { color: '#9fc4b5', fontSize: 10, interval: 2 } },
    yAxis: { type: 'value', show: false },
    series: [{
      type: 'bar', barWidth: '56%', data: rows.map((r) => r.value),
      itemStyle: { borderRadius: [4, 4, 0, 0], color: { type: 'linear', x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: '#f6c344' }, { offset: 1, color: 'rgba(246,195,68,.18)' }] } }
    }]
  }
})

function tickClock() {
  const dt = new Date()
  const p = (n) => String(n).padStart(2, '0')
  const w = ['日', '一', '二', '三', '四', '五', '六'][dt.getDay()]
  clock.value = `${dt.getFullYear()}-${p(dt.getMonth() + 1)}-${p(dt.getDate())} 星期${w} ${p(dt.getHours())}:${p(dt.getMinutes())}:${p(dt.getSeconds())}`
}

async function load() {
  try {
    const r = await statsApi.dashboard()
    d.value = r.data
    trend.value = r.data.trend || trend.value
    refreshedAt.value = r.data.serverTime || ''
  } catch (e) { /* 未登录或网络异常时保留上次数据 */ }
  try { const t = await obsApi.recent(8); if (t.data?.length) recent.value = t.data } catch (e) { /* ignore */ }
}

onMounted(async () => {
  tickClock()
  clk = setInterval(tickClock, 1000)
  await load()
  timer = setInterval(load, 15000)
  try { const s = await aiApi.tip(); void s } catch (e) { /* ignore */ }
  try { const r = await statsApi.systemInfo(); if (r.data?.llm?.model) modelName.value = r.data.llm.model } catch (e) { /* ignore */ }
})
onBeforeUnmount(() => { if (timer) clearInterval(timer); if (clk) clearInterval(clk) })
</script>

<style scoped>
.screen {
  min-height: 100vh; width: 100%; color: #e6f5ee; padding: 14px 18px 10px; display: flex; flex-direction: column; gap: 12px;
  background:
    radial-gradient(1100px 520px at 50% -10%, rgba(46, 160, 120, .35), transparent 70%),
    radial-gradient(800px 420px at 100% 100%, rgba(40, 90, 160, .28), transparent 70%),
    radial-gradient(700px 380px at 0% 100%, rgba(246, 195, 68, .10), transparent 70%),
    linear-gradient(160deg, #06140f 0%, #08201a 45%, #06121c 100%);
  background-attachment: fixed;
}
.sc-head { display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; gap: 12px; padding: 6px 6px 10px; border-bottom: 1px solid rgba(120, 210, 175, .18); position: relative; }
.sc-head::after { content: ''; position: absolute; left: 20%; right: 20%; bottom: -1px; height: 2px; background: linear-gradient(90deg, transparent, #36d399, #4f9cf9, transparent); }
.sc-tag { font-size: 12.5px; letter-spacing: 2px; color: #8fbfab; padding: 4px 12px; border: 1px solid rgba(120, 210, 175, .28); border-radius: 20px; background: rgba(20, 60, 45, .35); }
.sc-title { display: flex; align-items: center; gap: 12px; }
.sc-logo { width: 42px; height: 42px; border-radius: 12px; background: linear-gradient(135deg, rgba(54, 211, 153, .25), rgba(79, 156, 249, .25)); display: flex; align-items: center; justify-content: center; font-size: 22px; border: 1px solid rgba(120, 210, 175, .3); }
.sc-title h1 { margin: 0; font-size: 26px; letter-spacing: 4px; font-weight: 800; background: linear-gradient(90deg, #d9f7e8, #8ee6c0 40%, #9fd0ff 75%, #ffe3a1); -webkit-background-clip: text; background-clip: text; color: transparent; white-space: nowrap; }
.sc-right { display: flex; align-items: center; justify-content: flex-end; gap: 14px; font-size: 12.5px; color: #9fc4b5; }
.sc-clock { font-variant-numeric: tabular-nums; font-weight: 600; color: #c9ecdd; }
.sc-live { display: inline-flex; align-items: center; gap: 6px; }
.sc-live i { width: 7px; height: 7px; border-radius: 50%; background: #36d399; box-shadow: 0 0 0 0 rgba(54, 211, 153, .6); animation: pulse 1.8s infinite; }
@keyframes pulse { 0% { box-shadow: 0 0 0 0 rgba(54, 211, 153, .6); } 100% { box-shadow: 0 0 0 10px rgba(54, 211, 153, 0); } }
.sc-btn { background: rgba(54, 211, 153, .14); border: 1px solid rgba(54, 211, 153, .4); color: #b9f3dc; border-radius: 8px; padding: 5px 12px; cursor: pointer; font-family: inherit; font-size: 12.5px; }
.sc-btn:hover { background: rgba(54, 211, 153, .26); }

.sc-main { flex: 1; display: grid; grid-template-columns: 1fr 1.32fr 1fr; gap: 12px; min-height: 0; }
.sc-col { display: flex; flex-direction: column; gap: 12px; min-width: 0; }
.panel { background: linear-gradient(180deg, rgba(16, 48, 38, .72), rgba(8, 26, 22, .62)); border: 1px solid rgba(110, 200, 165, .16); border-radius: 14px; padding: 12px 14px 12px; position: relative; overflow: hidden; flex: 1; min-height: 0; }
.panel::before { content: ''; position: absolute; left: 0; top: 0; width: 46px; height: 3px; background: linear-gradient(90deg, #36d399, transparent); border-radius: 0 0 4px 0; }
.panel h2 { margin: 0 0 8px; font-size: 14.5px; font-weight: 700; color: #e8fbf2; letter-spacing: 1px; display: flex; align-items: baseline; gap: 8px; }
.panel h2::before { content: ''; width: 5px; height: 14px; background: linear-gradient(180deg, #36d399, #4f9cf9); border-radius: 2px; align-self: center; }
.panel h2 em { font-style: normal; font-size: 11.5px; font-weight: 400; color: #7fa999; letter-spacing: 0; }

.ov-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; }
.ov { background: rgba(255, 255, 255, .04); border: 1px solid rgba(120, 210, 175, .12); border-radius: 10px; padding: 8px 6px; text-align: center; }
.ov b { display: block; font-size: 20px; font-weight: 800; line-height: 1.25; font-variant-numeric: tabular-nums; }
.ov span { font-size: 11px; color: #8fb5a5; }
.g { color: #36d399; } .y { color: #f6c344; } .o { color: #ff9f6b; } .r { color: #ff6f65; } .b { color: #6fb6ff; }
.ov-foot { display: flex; justify-content: space-between; gap: 8px; margin-top: 10px; padding-top: 8px; border-top: 1px dashed rgba(120, 210, 175, .18); font-size: 12px; color: #8fb5a5; }
.ov-foot b { color: #e8fbf2; }

.rg-list { display: flex; flex-direction: column; gap: 9px; }
.rg-item { display: flex; align-items: center; gap: 8px; font-size: 12.5px; }
.rg-name { width: 88px; color: #c4e2d5; flex-shrink: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.rg-bar { flex: 1; height: 8px; border-radius: 6px; background: rgba(255, 255, 255, .07); overflow: hidden; }
.rg-bar i { display: block; height: 100%; border-radius: 6px; }
.rg-val { width: 96px; text-align: right; font-variant-numeric: tabular-nums; color: #e8fbf2; }
.rg-val em { font-style: normal; color: #7fa999; font-size: 11.5px; margin-left: 2px; }

.kpi-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; }
.kpi { display: flex; align-items: center; gap: 10px; background: linear-gradient(135deg, rgba(22, 70, 54, .8), rgba(10, 34, 28, .6)); border: 1px solid rgba(110, 200, 165, .2); border-radius: 12px; padding: 10px 12px; }
.kpi-ico { width: 38px; height: 38px; border-radius: 11px; background: rgba(255, 255, 255, .06); display: flex; align-items: center; justify-content: center; font-size: 18px; flex-shrink: 0; }
.kpi b { display: block; font-size: 22px; font-weight: 800; line-height: 1.15; color: #fff; font-variant-numeric: tabular-nums; }
.kpi span { font-size: 11.5px; color: #8fb5a5; }
.trend-panel { flex: 1.5; }

.feed { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.feed-item { display: flex; align-items: center; gap: 8px; background: rgba(255, 255, 255, .035); border: 1px solid rgba(120, 210, 175, .1); border-radius: 10px; padding: 5px 6px; min-width: 0; }
.feed-img { width: 46px; height: 36px; border-radius: 8px; overflow: hidden; flex-shrink: 0; background: rgba(255, 255, 255, .08); }
.feed-img img { width: 100%; height: 100%; object-fit: cover; display: block; }
.feed-main { flex: 1; min-width: 0; display: flex; flex-direction: column; line-height: 1.35; }
.feed-main b { font-size: 12.5px; color: #e8fbf2; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.feed-main span { font-size: 11px; color: #86ab9b; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.feed-cat { font-size: 10.5px; color: #fff; border-radius: 6px; padding: 1px 5px; flex-shrink: 0; }
.feed-empty { grid-column: span 2; text-align: center; color: #7fa999; padding: 18px 0; }

.ai-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.ai-grid > div { background: rgba(255, 255, 255, .04); border: 1px solid rgba(120, 210, 175, .1); border-radius: 10px; padding: 7px 8px; }
.ai-grid span { display: block; font-size: 11px; color: #86ab9b; }
.ai-grid b { font-size: 15px; color: #e8fbf2; font-variant-numeric: tabular-nums; }
.rank { margin-top: 10px; }
.rank-title { font-size: 12px; color: #7fa999; margin-bottom: 6px; }
.rank-item { display: flex; align-items: center; gap: 8px; margin-bottom: 7px; font-size: 12.5px; }
.rk { width: 18px; height: 18px; border-radius: 6px; background: rgba(255, 255, 255, .08); color: #b7d8ca; font-size: 11px; font-weight: 700; display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0; }
.rk.r1 { background: #f6c344; color: #3d2b00; } .rk.r2 { background: #9fb6c9; color: #1c2b36; } .rk.r3 { background: #d99a6c; color: #3a2109; }
.rk-name { width: 56px; color: #d5ece2; flex-shrink: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.rk-bar { flex: 1; height: 6px; background: rgba(255, 255, 255, .07); border-radius: 6px; overflow: hidden; }
.rk-bar i { display: block; height: 100%; background: linear-gradient(90deg, rgba(54, 211, 153, .35), #36d399); border-radius: 6px; }
.rank-item b { width: 30px; text-align: right; color: #ffe3a1; font-variant-numeric: tabular-nums; }

.sc-foot { display: flex; justify-content: space-between; gap: 16px; font-size: 11.5px; color: #6e9688; padding: 4px 8px 2px; border-top: 1px solid rgba(120, 210, 175, .12); flex-wrap: wrap; }
@media (max-width: 1500px) { .sc-main { grid-template-columns: 1fr 1fr; } .sc-col.center { grid-column: span 2; order: -1; } .sc-title h1 { font-size: 22px; letter-spacing: 2px; } .sc-tag { display: none; } }
</style>
