<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>系统监控</h2>
        <p>JVM 内存、请求计数、数据库连接池、AI 模型状态与近 14 天识别趋势，每 5 秒自动刷新</p>
      </div>
      <div class="head-actions">
        <el-switch v-model="autoRefresh" active-text="自动刷新" />
        <el-button :loading="loading" @click="load"><el-icon style="margin-right:4px"><Refresh /></el-icon>立即刷新</el-button>
      </div>
    </div>

    <div class="mon-grid">
      <div class="card mon-card">
        <div class="card-title"><h3>运行时长</h3><span class="sub">自本次服务启动</span></div>
        <div class="big-num">{{ uptimeText }}</div>
        <div class="mon-sub muted small">启动后累计处理 {{ num(m.requests) }} 次请求，其中异常 {{ num(m.errors) }} 次</div>
        <div class="spark">
          <div><span>请求总数</span><b>{{ num(m.requests) }}</b></div>
          <div><span>异常次数</span><b :style="{ color: m.errors > 0 ? '#d9534f' : '#2f9e6e' }">{{ num(m.errors) }}</b></div>
          <div><span>AI 调用</span><b>{{ num(m.aiCalls) }}</b></div>
        </div>
      </div>

      <div class="card mon-card">
        <div class="card-title"><h3>JVM 内存</h3><span class="sub">已用 {{ m.jvmUsedMb }} MB / 最大 {{ m.jvmMaxMb }} MB</span></div>
        <div class="mem-wrap">
          <el-progress type="dashboard" :percentage="Math.min(100, Number(m.jvmUsedPercent || 0))" :width="128" :stroke-width="10" :color="memColor">
            <template #default><div class="mem-txt"><b>{{ m.jvmUsedPercent ?? 0 }}%</b><span class="muted small">已用占比</span></div></template>
          </el-progress>
          <div class="mem-facts">
            <div><span>堆已分配</span><b>{{ m.jvmTotalMb }} MB</b></div>
            <div><span>堆已使用</span><b>{{ m.jvmUsedMb }} MB</b></div>
            <div><span>最大堆</span><b>{{ m.jvmMaxMb }} MB</b></div>
            <div><span>活动线程</span><b>{{ m.threads }}</b></div>
          </div>
        </div>
      </div>

      <div class="card mon-card">
        <div class="card-title"><h3>AI 服务状态</h3><span class="sub">本地部署模型</span></div>
        <div class="ai-state">
          <div class="as-row"><span class="as-dot" :class="{ on: llmOk }"></span><div><b>文本大模型</b><span class="muted small">{{ m.llmProvider }} · {{ m.llmModel }}</span></div><el-tag size="small" :type="llmOk ? 'success' : 'danger'" effect="light" round>{{ llmOk ? '已就绪' : '离线' }}</el-tag></div>
          <div class="as-row"><span class="as-dot" :class="{ on: m.vision?.available }"></span><div><b>图像分类模型</b><span class="muted small">{{ m.vision?.model || 'MobileNetV2' }}</span></div><el-tag size="small" :type="m.vision?.available ? 'success' : 'danger'" effect="light" round>{{ m.vision?.available ? '已加载' : '未加载' }}</el-tag></div>
          <div class="as-row"><span class="as-dot on"></span><div><b>数据库连接池</b><span class="muted small">空闲连接 {{ m.dbPoolIdle }} 个</span></div><el-tag size="small" type="success" effect="light" round>正常</el-tag></div>
        </div>
      </div>
    </div>

    <div class="mon-row2">
      <div class="card">
        <div class="card-title"><h3>近 14 天图像识别调用趋势</h3><span class="sub">调用次数 / 平均耗时</span></div>
        <VChart :option="trendOption" height="260px" />
      </div>
      <div class="card">
        <div class="card-title"><h3>运行环境</h3><span class="sub">服务器信息</span></div>
        <div class="env-grid">
          <div><span>Java 版本</span><b>{{ m.javaVersion }}</b></div>
          <div><span>操作系统</span><b>{{ m.osName }}</b></div>
          <div><span>Web 容器</span><b>Apache Tomcat 9.0.125</b></div>
          <div><span>数据库</span><b>MySQL 8.4 · chirptrail</b></div>
          <div><span>接口路由数</span><b>{{ sys?.routes ?? '—' }} 个</b></div>
          <div><span>大模型接入</span><b>{{ sys?.llm?.provider }} · {{ sys?.llm?.model }}</b></div>
          <div><span>视觉模型</span><b>ONNX Runtime 1.18 · MobileNetV2</b></div>
          <div><span>应用版本</span><b>v{{ sys?.version }} · {{ sys?.course }}</b></div>
        </div>
        <div class="stack">
          <span v-for="(v, k) in (sys?.stack || {})" :key="k" class="stack-item"><i>{{ k }}</i>{{ v }}</span>
        </div>
      </div>
    </div>

    <div class="card" style="margin-top: 16px">
      <div class="card-title"><h3>AI 调用健康度</h3><span class="sub">识别日志统计</span></div>
      <div class="health">
        <div class="h-item"><span>累计调用</span><b>{{ ai.total ?? 0 }}</b></div>
        <div class="h-item"><span>成功次数</span><b style="color:#2f9e6e">{{ ai.successCount ?? 0 }}</b></div>
        <div class="h-item"><span>降级次数</span><b style="color:#c07a12">{{ ai.fallbackCount ?? 0 }}</b></div>
        <div class="h-item"><span>平均耗时</span><b>{{ ai.avgCost ?? 0 }} ms</b></div>
        <div class="h-item"><span>平均置信度</span><b>{{ pct(ai.avgConfidence) }}</b></div>
        <div class="h-item"><span>今日调用</span><b>{{ ai.todayCount ?? 0 }}</b></div>
        <div class="h-item"><span>问答会话</span><b>{{ ai.chatSessions ?? 0 }}</b></div>
        <div class="h-item"><span>问答回复</span><b>{{ ai.chatAnswers ?? 0 }}</b></div>
        <div class="h-item"><span>平均问答耗时</span><b>{{ ai.chatAvgCost ?? 0 }} ms</b></div>
        <div class="h-item"><span>点赞 / 点踩</span><b>{{ ai.likes ?? 0 }} / {{ ai.dislikes ?? 0 }}</b></div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import VChart from '@/components/VChart.vue'
import { aiApi, statsApi } from '@/api'
import { pct, numberWithCommas } from '@/utils/format'

const loading = ref(false)
const autoRefresh = ref(true)
const m = ref({})
const sys = ref(null)
const ai = ref({})
let timer = null
const num = (n) => numberWithCommas(n ?? 0)
const llmOk = computed(() => sys.value?.llm?.inited !== false)

const uptimeText = computed(() => {
  let s = Number(m.value.uptimeSeconds || 0)
  const d = Math.floor(s / 86400); s %= 86400
  const h = Math.floor(s / 3600); s %= 3600
  const mi = Math.floor(s / 60); s %= 60
  return `${d > 0 ? d + ' 天 ' : ''}${String(h).padStart(2, '0')}:${String(mi).padStart(2, '0')}:${String(s).padStart(2, '0')}`
})
const memColor = computed(() => {
  const p = Number(m.value.jvmUsedPercent || 0)
  return p < 60 ? '#2f9e6e' : p < 80 ? '#e8a93a' : '#d9534f'
})
const trendOption = computed(() => {
  const rows = ai.value.trend || []
  const days = rows.map((r) => String(r.day).slice(5))
  return {
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, icon: 'roundRect', itemWidth: 10, itemHeight: 10, textStyle: { color: '#5b6b64' } },
    grid: { left: 10, right: 16, top: 36, bottom: 6, containLabel: true },
    xAxis: { type: 'category', data: days, axisTick: { show: false }, axisLine: { lineStyle: { color: '#dbe6e0' } }, axisLabel: { color: '#7d8f87' } },
    yAxis: [{ type: 'value', name: '次数', nameTextStyle: { color: '#8a9a93', fontSize: 11 }, splitLine: { lineStyle: { color: '#eef3f0' } }, axisLabel: { color: '#7d8f87' } },
      { type: 'value', name: 'ms', nameTextStyle: { color: '#8a9a93', fontSize: 11 }, splitLine: { show: false }, axisLabel: { color: '#7d8f87' } }],
    series: [
      { name: '调用次数', type: 'bar', barWidth: '42%', data: rows.map((r) => r.calls), itemStyle: { color: 'rgba(47,158,110,.78)', borderRadius: [5, 5, 0, 0] } },
      { name: '平均耗时(ms)', type: 'line', yAxisIndex: 1, smooth: true, symbol: 'circle', symbolSize: 5, data: rows.map((r) => r.avgCost), lineStyle: { color: '#e8a93a', width: 2 }, itemStyle: { color: '#e8a93a' } }
    ]
  }
})

async function load() {
  loading.value = true
  try {
    const [a, b, c] = await Promise.all([statsApi.monitor(), statsApi.systemInfo(), aiApi.stats()])
    m.value = a.data || {}
    sys.value = b.data || null
    ai.value = c.data || {}
  } catch (e) { /* ignore */ } finally { loading.value = false }
}

onMounted(() => {
  load()
  timer = setInterval(() => { if (autoRefresh.value) load() }, 5000)
})
onBeforeUnmount(() => { if (timer) clearInterval(timer) })
</script>

<style scoped>
.head-actions { display: flex; align-items: center; gap: 12px; }
.mon-grid { display: grid; grid-template-columns: 1fr 1.1fr 1.1fr; gap: 16px; }
.mon-card + .mon-card { margin-top: 0; }
.big-num { font-size: 34px; font-weight: 800; letter-spacing: 1px; color: var(--ct-green-dark); line-height: 1.2; }
.mon-sub { margin: 6px 0 14px; }
.spark { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.spark > div { background: var(--ct-green-soft); border-radius: 10px; padding: 8px 10px; display: flex; flex-direction: column; gap: 2px; }
.spark span { font-size: 11.5px; color: var(--ct-ink-3); }
.spark b { font-size: 17px; }
.mem-wrap { display: flex; align-items: center; gap: 16px; }
.mem-txt { display: flex; flex-direction: column; align-items: center; line-height: 1.3; }
.mem-txt b { font-size: 20px; }
.mem-facts { flex: 1; display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
.mem-facts > div { display: flex; flex-direction: column; gap: 1px; border-bottom: 1px dashed var(--ct-line); padding-bottom: 4px; }
.mem-facts span { font-size: 11.5px; color: var(--ct-ink-3); }
.mem-facts b { font-size: 14px; }
.ai-state { display: flex; flex-direction: column; gap: 12px; }
.as-row { display: flex; align-items: center; gap: 10px; }
.as-row > div { flex: 1; min-width: 0; display: flex; flex-direction: column; line-height: 1.35; }
.as-row b { font-size: 13.5px; }
.as-dot { width: 9px; height: 9px; border-radius: 50%; background: #d9534f; box-shadow: 0 0 0 4px rgba(217, 83, 79, .15); flex-shrink: 0; }
.as-dot.on { background: #2f9e6e; box-shadow: 0 0 0 4px rgba(47, 158, 110, .16); }

.mon-row2 { display: grid; grid-template-columns: 1.15fr 1fr; gap: 16px; margin-top: 16px; }
.mon-row2 > .card + .card { margin-top: 0; }
.mon-row2 .card { min-width: 0; }
.env-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px 16px; }
.env-grid > div { display: flex; flex-direction: column; gap: 1px; }
.env-grid span { font-size: 11.5px; color: var(--ct-ink-3); }
.env-grid b { font-size: 13px; font-weight: 600; }
.stack { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 14px; padding-top: 12px; border-top: 1px dashed var(--ct-line); }
.stack-item { background: var(--ct-green-soft); border-radius: 8px; padding: 4px 9px; font-size: 12px; color: #2c463c; }
.stack-item i { font-style: normal; color: #7a9188; margin-right: 4px; }

.health { display: grid; grid-template-columns: repeat(5, 1fr); gap: 10px; }
.h-item { background: #fafcfb; border: 1px solid var(--ct-line); border-radius: 12px; padding: 10px 12px; display: flex; flex-direction: column; gap: 2px; }
.h-item span { font-size: 11.5px; color: var(--ct-ink-3); }
.h-item b { font-size: 17px; font-weight: 800; }
@media (max-width: 1250px) { .mon-grid { grid-template-columns: 1fr; } .mon-row2 { grid-template-columns: 1fr; } .health { grid-template-columns: repeat(3, 1fr); } }
</style>
