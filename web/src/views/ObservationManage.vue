<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>观测数据管理</h2>
        <p>全平台观测记录检索、审核状态跟踪与数据导出（CSV 可直接用 Excel 打开）</p>
      </div>
      <el-button type="primary" :loading="exporting" @click="doExport"><el-icon style="margin-right:4px"><Download /></el-icon>导出当前筛选结果</el-button>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="编号 / 物种 / 提交人" clearable style="width: 220px" @keyup.enter="reload">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="query.status" placeholder="审核状态" clearable style="width: 120px" @change="reload">
          <el-option label="待审核" value="PENDING" /><el-option label="已通过" value="APPROVED" /><el-option label="已驳回" value="REJECTED" />
        </el-select>
        <el-select v-model="query.category" placeholder="类群" clearable style="width: 120px" @change="reload">
          <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
        </el-select>
        <el-select v-model="query.regionId" placeholder="观测区域" clearable style="width: 150px" @change="reload">
          <el-option v-for="r in regions" :key="r.id" :label="r.name" :value="r.id" />
        </el-select>
        <el-select v-model="query.risk" placeholder="风险等级" clearable style="width: 110px" @change="reload">
          <el-option label="高风险" value="高" /><el-option label="中风险" value="中" /><el-option label="低风险" value="低" />
        </el-select>
        <el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" style="width: 250px" @change="reload" />
        <el-button type="primary" @click="reload">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>

      <el-table :data="records" v-loading="loading" stripe size="default" @row-dblclick="openDetail">
        <el-table-column label="照片" width="76">
          <template #default="{ row }">
            <div class="t-cover cover-box"><img class="thumb" :src="imgUrl(row.cover || row.speciesCover)" alt="" @error="onImgErr" /></div>
          </template>
        </el-table-column>
        <el-table-column label="观测信息" min-width="230">
          <template #default="{ row }">
            <div class="t-main">
              <div class="t-name"><b>{{ row.proposedName }}</b><span class="muted small">→ {{ row.speciesName || '未确认' }}</span></div>
              <div class="muted small ellipsis">{{ row.obsNo }} · {{ row.description }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类群" width="96">
          <template #default="{ row }"><span class="cat-tag" :style="{ background: (CATEGORY_COLORS[row.category] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[row.category] }">{{ row.category }}</span></template>
        </el-table-column>
        <el-table-column prop="regionName" label="区域" width="128" show-overflow-tooltip />
        <el-table-column label="提交人" width="128">
          <template #default="{ row }">
            <div class="t-user"><UserAvatar :user="{ nickname: row.userNickname, avatar: row.userAvatar }" :size="24" /><span class="ellipsis">{{ row.userNickname }}</span></div>
          </template>
        </el-table-column>
        <el-table-column label="观察时间" width="150">
          <template #default="{ row }"><span class="small">{{ fmtDateTime(row.observedAt) }}</span></template>
        </el-table-column>
        <el-table-column label="AI 置信度" width="100" align="center">
          <template #default="{ row }">
            <b v-if="row.aiConfidence !== null && row.aiConfidence !== undefined" :style="{ color: row.aiConfidence >= 0.6 ? '#2f9e6e' : row.aiConfidence >= 0.3 ? '#c07a12' : '#d9534f' }">{{ pct(row.aiConfidence) }}</b>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="风险" width="84" align="center">
          <template #default="{ row }"><el-tag size="small" :type="RISK_MAP[row.riskLevel]?.type || 'info'" effect="light">{{ RISK_MAP[row.riskLevel]?.text || row.riskLevel || '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="状态" width="92" align="center">
          <template #default="{ row }"><el-tag size="small" :type="STATUS_MAP[row.status]?.type" effect="light" round>{{ STATUS_MAP[row.status]?.text }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="110" fixed="right">
          <template #default="{ row }"><el-button size="small" link type="primary" @click="openDetail(row)">查看详情</el-button></template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination background layout="total, sizes, prev, pager, next, jumper" :total="total" :page-size="query.size" :page-sizes="[10, 20, 50]" :current-page="query.page"
          @current-change="(p) => { query.page = p; load() }" @size-change="(s) => { query.size = s; reload() }" />
      </div>
    </div>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" title="观测记录详情" size="600px">
      <div v-if="detail" class="dt">
        <div class="dt-imgs">
          <el-image v-for="(im, i) in detail.images" :key="im.id" :src="imgUrl(im.url)" :preview-src-list="detail.images.map((x) => imgUrl(x.url))" :initial-index="i" fit="cover" class="dt-img" />
        </div>
        <div class="dt-head">
          <h3>{{ detail.proposedName }}</h3>
          <el-tag :type="STATUS_MAP[detail.status]?.type" round>{{ STATUS_MAP[detail.status]?.text }}</el-tag>
          <el-tag v-if="detail.speciesName" type="success" effect="plain" round>确认：{{ detail.speciesName }}</el-tag>
          <el-tag :type="RISK_MAP[detail.riskLevel]?.type" effect="plain" round>风险 {{ RISK_MAP[detail.riskLevel]?.text || detail.riskLevel }}</el-tag>
        </div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="观测编号"><span class="mono">{{ detail.obsNo }}</span></el-descriptions-item>
          <el-descriptions-item label="类群">{{ detail.category }}</el-descriptions-item>
          <el-descriptions-item label="提交人">{{ detail.userNickname }}（{{ detail.userRole }}）</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ fmtDateTime(detail.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="观测区域">{{ detail.regionName }}</el-descriptions-item>
          <el-descriptions-item label="观察时间">{{ fmtDateTime(detail.observedAt) }}</el-descriptions-item>
          <el-descriptions-item label="数量">{{ detail.count }}</el-descriptions-item>
          <el-descriptions-item label="生境 / 天气">{{ detail.habitat || '—' }} / {{ detail.weather || '—' }}</el-descriptions-item>
          <el-descriptions-item label="AI 置信度">{{ detail.aiConfidence === null || detail.aiConfidence === undefined ? '—' : pct(detail.aiConfidence) }}</el-descriptions-item>
          <el-descriptions-item label="AI 首选">{{ detail.aiTop1Name || '—' }}</el-descriptions-item>
          <el-descriptions-item label="审核人">{{ detail.auditUserName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="审核时间">{{ detail.auditTime ? fmtDateTime(detail.auditTime) : '—' }}</el-descriptions-item>
          <el-descriptions-item label="坐标" :span="2">{{ detail.lng && detail.lat ? `${detail.lng}, ${detail.lat}` : '—' }}</el-descriptions-item>
        </el-descriptions>
        <div class="dt-block"><h4>观测描述</h4><p>{{ detail.description }}</p></div>
        <div v-if="detail.rejectReason" class="dt-block reject"><h4>驳回理由</h4><p>{{ detail.rejectReason }}</p></div>
        <div v-if="detail.aiCandidates?.length" class="dt-block">
          <h4>AI 候选物种</h4>
          <div class="dt-cands">
            <div v-for="(c, i) in detail.aiCandidates" :key="i" class="dt-cand">
              <span class="r">{{ i + 1 }}</span><b>{{ c.name }}</b><span class="muted small">{{ c.category }} · {{ srcText(c.source) }}</span><span class="conf">{{ pct(c.confidence) }}</span>
            </div>
          </div>
        </div>
        <div v-if="detail.logs?.length" class="dt-block">
          <h4>审核轨迹</h4>
          <el-timeline>
            <el-timeline-item v-for="l in detail.logs" :key="l.id" :timestamp="fmtDateTime(l.createTime)" :type="l.action === 'APPROVE' ? 'success' : l.action === 'REJECT' ? 'danger' : 'primary'">
              {{ actionText(l.action) }} · {{ l.auditorName || '—' }}<span v-if="l.remark" class="muted">（{{ l.remark }}）</span>
            </el-timeline-item>
          </el-timeline>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import UserAvatar from '@/components/UserAvatar.vue'
import { obsApi, regionApi } from '@/api'
import { imgUrl, fmtDateTime, pct, CATEGORIES, CATEGORY_COLORS, STATUS_MAP, RISK_MAP } from '@/utils/format'

const loading = ref(false)
const exporting = ref(false)
const records = ref([])
const total = ref(0)
const regions = ref([])
const dates = ref([])
const query = reactive({ keyword: '', status: '', category: '', regionId: null, risk: '', page: 1, size: 10 })
const detailVisible = ref(false)
const detail = ref(null)

function onImgErr(e) { e.target.style.visibility = 'hidden' }
function srcText(s) { return { IMAGE: '图像模型', LLM: '大模型', RULE: '规则兜底' }[s] || s }
function actionText(a) { return { APPROVE: '审核通过', REJECT: '审核驳回', RESUBMIT: '修改重提', WITHDRAW: '撤回' }[a] || a }

function params() {
  return { keyword: query.keyword, status: query.status, category: query.category, regionId: query.regionId || undefined, risk: query.risk, startDate: dates.value?.[0] || '', endDate: dates.value?.[1] || '' }
}
async function load() {
  loading.value = true
  try {
    const r = await obsApi.adminPage({ ...params(), page: query.page, size: query.size })
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }
function resetQuery() { Object.assign(query, { keyword: '', status: '', category: '', regionId: null, risk: '', page: 1 }); dates.value = []; load() }

async function openDetail(row) {
  try { const r = await obsApi.detail(row.id); detail.value = r.data; detailVisible.value = true } catch (e) { /* ignore */ }
}
async function doExport() {
  exporting.value = true
  try {
    const res = await fetch(obsApi.exportUrl(params()), { headers: { Authorization: 'Bearer ' + (localStorage.getItem('ct_token') || '') } })
    if (!res.ok) throw new Error('导出失败')
    const blob = await res.blob()
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `虫鸣鸟迹_观测记录_${new Date().toISOString().slice(0, 10)}.csv`
    document.body.appendChild(a); a.click(); a.remove()
    URL.revokeObjectURL(url)
    ElMessage.success('导出成功')
  } catch (e) { ElMessage.error('导出失败，请稍后重试') } finally { exporting.value = false }
}

onMounted(async () => {
  load()
  try { const r = await regionApi.list(); regions.value = r.data || [] } catch (e) { /* ignore */ }
})
</script>

<style scoped>
.t-cover { width: 50px; height: 38px; border-radius: 8px; }
.t-main { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
.t-name { display: flex; align-items: baseline; gap: 6px; }
.t-name b { font-size: 13.5px; }
.t-user { display: flex; align-items: center; gap: 6px; }
.cat-tag { font-size: 12px; padding: 1px 8px; border-radius: 10px; }
.dt { display: flex; flex-direction: column; gap: 14px; }
.dt-imgs { display: flex; gap: 8px; flex-wrap: wrap; }
.dt-img { width: 168px; height: 126px; border-radius: 12px; overflow: hidden; background: #eef3f0; }
.dt-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.dt-head h3 { margin: 0; font-size: 19px; }
.dt-block h4 { margin: 0 0 6px; font-size: 13px; color: var(--ct-ink-3); }
.dt-block p { margin: 0; font-size: 13.5px; line-height: 1.85; white-space: pre-wrap; }
.dt-block.reject { background: #fdf0ef; border-radius: 10px; padding: 10px 12px; }
.dt-block.reject p { color: #b93a32; }
.dt-cands { display: flex; flex-direction: column; gap: 6px; }
.dt-cand { display: flex; align-items: center; gap: 8px; background: var(--ct-green-soft); border-radius: 10px; padding: 6px 10px; }
.dt-cand .r { width: 20px; height: 20px; border-radius: 50%; background: #fff; display: inline-flex; align-items: center; justify-content: center; font-size: 11px; font-weight: 700; }
.dt-cand .conf { margin-left: auto; font-weight: 700; color: var(--ct-green); }
</style>
