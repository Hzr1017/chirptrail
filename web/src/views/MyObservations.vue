<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>我的观测</h2>
        <p>记录你在校园里发现的每一个物种，提交后由专家审核确认，通过后可获得积分</p>
      </div>
      <el-button type="primary" size="large" @click="openForm()"><el-icon style="margin-right:4px"><Plus /></el-icon>提交新观测</el-button>
    </div>

    <!-- 我的数据概览 -->
    <div class="my-stats">
      <div class="ms-card" v-for="s in statCards" :key="s.label" :class="{ active: status === s.status }" @click="switchStatus(s.status)">
        <div class="ms-value">{{ s.value }}</div>
        <div class="ms-label">{{ s.label }}</div>
      </div>
      <div class="ms-card points">
        <div class="ms-value">{{ my.points ?? user?.points ?? 0 }}</div>
        <div class="ms-label">当前积分</div>
      </div>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-radio-group v-model="status" @change="reload">
          <el-radio-button label="">全部</el-radio-button>
          <el-radio-button label="PENDING">待审核</el-radio-button>
          <el-radio-button label="APPROVED">已通过</el-radio-button>
          <el-radio-button label="REJECTED">已驳回</el-radio-button>
        </el-radio-group>
        <span class="grow"></span>
        <span class="muted small">共 {{ page.total }} 条记录</span>
      </div>

      <div v-loading="loading" class="obs-list">
        <div class="obs-row" v-for="r in page.records" :key="r.id">
          <div class="obs-cover cover-box" @click="openDetail(r)">
            <img class="thumb" :src="imgUrl(r.cover || r.speciesCover)" alt="" @error="onImgErr" />
          </div>
          <div class="obs-main">
            <div class="obs-title">
              <b @click="openDetail(r)">{{ r.proposedName }}</b>
              <el-tag size="small" :type="STATUS_MAP[r.status]?.type" effect="light" round>{{ STATUS_MAP[r.status]?.text }}</el-tag>
              <span class="cat-tag" :style="{ background: (CATEGORY_COLORS[r.category] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[r.category] || '#2f9e6e' }">{{ r.category }}</span>
              <span v-if="r.speciesName && r.speciesName !== r.proposedName" class="muted small">审核确认：{{ r.speciesName }}</span>
            </div>
            <div class="obs-desc ellipsis-2">{{ r.description }}</div>
            <div class="obs-meta muted small">
              <span><el-icon><Location /></el-icon>{{ r.regionName }}</span>
              <span><el-icon><Clock /></el-icon>{{ fmtDateTime(r.observedAt) }}</span>
              <span><el-icon><Picture /></el-icon>{{ r.imageCount || '' }} 张照片</span>
              <span>编号 {{ r.obsNo }}</span>
            </div>
            <div v-if="r.status === 'REJECTED' && r.rejectReason" class="reject-line">
              <el-icon><WarningFilled /></el-icon> 驳回理由：{{ r.rejectReason }}
            </div>
          </div>
          <div class="obs-right">
            <div class="conf" v-if="r.aiConfidence !== null && r.aiConfidence !== undefined">
              <span class="muted small">AI 置信度</span>
              <b :style="{ color: r.aiConfidence >= 0.6 ? '#2f9e6e' : r.aiConfidence >= 0.3 ? '#c07a12' : '#d9534f' }">{{ pct(r.aiConfidence) }}</b>
            </div>
            <div class="conf" v-else><span class="muted small">未使用 AI 识别</span></div>
            <div class="obs-actions">
              <el-button size="small" link type="primary" @click="openDetail(r)">查看详情</el-button>
              <el-button v-if="r.status !== 'APPROVED'" size="small" link type="primary" @click="openForm(r)">修改重提</el-button>
              <el-button v-if="r.status !== 'APPROVED'" size="small" link type="danger" @click="withdraw(r)">撤回</el-button>
            </div>
          </div>
        </div>
        <el-empty v-if="!loading && !page.records.length" description="还没有观测记录，点击右上角「提交新观测」开始吧" />
      </div>

      <div class="pager" v-if="page.total > page.size">
        <el-pagination background layout="total, prev, pager, next" :total="page.total" :page-size="page.size" :current-page="page.current" @current-change="(p) => { params.page = p; load() }" />
      </div>
    </div>

    <!-- 提交 / 修改弹窗 -->
    <ObsForm v-model:visible="formVisible" :record="editing" @submitted="onSubmitted" />

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" title="观测记录详情" size="560px">
      <div v-if="detail" class="detail">
        <div class="d-images">
          <el-image v-for="(im, i) in detail.images" :key="im.id" :src="imgUrl(im.url)" :preview-src-list="detail.images.map((x) => imgUrl(x.url))" :initial-index="i" fit="cover" class="d-img" />
        </div>
        <div class="d-head">
          <h3>{{ detail.speciesName || detail.proposedName }}</h3>
          <el-tag :type="STATUS_MAP[detail.status]?.type" round>{{ STATUS_MAP[detail.status]?.text }}</el-tag>
        </div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="观测编号"><span class="mono">{{ detail.obsNo }}</span></el-descriptions-item>
          <el-descriptions-item label="上报物种">{{ detail.proposedName }}</el-descriptions-item>
          <el-descriptions-item label="类群">{{ detail.category }}</el-descriptions-item>
          <el-descriptions-item label="数量">{{ detail.count }}</el-descriptions-item>
          <el-descriptions-item label="观测区域">{{ detail.regionName }}</el-descriptions-item>
          <el-descriptions-item label="观察时间">{{ fmtDateTime(detail.observedAt) }}</el-descriptions-item>
          <el-descriptions-item label="生境">{{ detail.habitat || '-' }}</el-descriptions-item>
          <el-descriptions-item label="天气">{{ detail.weather || '-' }}</el-descriptions-item>
          <el-descriptions-item label="审核确认" v-if="detail.speciesName">{{ detail.speciesName }}（{{ detail.speciesLatin }}）</el-descriptions-item>
          <el-descriptions-item label="审核专家" v-if="detail.auditUserName">{{ detail.auditUserName }}</el-descriptions-item>
          <el-descriptions-item label="审核时间" v-if="detail.auditTime">{{ fmtDateTime(detail.auditTime) }}</el-descriptions-item>
          <el-descriptions-item label="AI 置信度">{{ detail.aiConfidence === null || detail.aiConfidence === undefined ? '-' : pct(detail.aiConfidence) }}</el-descriptions-item>
          <el-descriptions-item label="风险等级"><el-tag size="small" :type="RISK_MAP[detail.riskLevel]?.type">{{ RISK_MAP[detail.riskLevel]?.text || detail.riskLevel || '-' }}</el-tag></el-descriptions-item>
        </el-descriptions>
        <div class="d-block">
          <h4>观测描述</h4>
          <p>{{ detail.description }}</p>
        </div>
        <div v-if="detail.rejectReason" class="d-block reject">
          <h4>驳回理由</h4><p>{{ detail.rejectReason }}</p>
        </div>
        <div v-if="detail.aiCandidates?.length" class="d-block">
          <h4>提交时的 AI 候选</h4>
          <div class="cand-tags">
            <span v-for="(c, i) in detail.aiCandidates" :key="i" class="cand-tag">{{ c.name }} · {{ pct(c.confidence) }}</span>
          </div>
        </div>
        <div v-if="detail.logs?.length" class="d-block">
          <h4>审核轨迹</h4>
          <el-timeline>
            <el-timeline-item v-for="l in detail.logs" :key="l.id" :timestamp="fmtDateTime(l.createTime)" :type="l.action === 'APPROVE' ? 'success' : l.action === 'REJECT' ? 'danger' : 'primary'">
              {{ actionText(l.action) }} · {{ l.auditorName || '系统' }}<span v-if="l.remark" class="muted">（{{ l.remark }}）</span>
            </el-timeline-item>
          </el-timeline>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import ObsForm from '@/components/ObsForm.vue'
import { obsApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { imgUrl, fmtDateTime, pct, STATUS_MAP, RISK_MAP, CATEGORY_COLORS } from '@/utils/format'

const store = useUserStore()
const user = computed(() => store.user)
const loading = ref(false)
const status = ref('')
const my = ref({})
const params = reactive({ page: 1, size: 6 })
const page = reactive({ records: [], total: 0, current: 1, size: 6 })

const statCards = computed(() => [
  { label: '全部观测', value: my.value.total ?? 0, status: '' },
  { label: '已通过', value: my.value.approved ?? 0, status: 'APPROVED' },
  { label: '待审核', value: my.value.pending ?? 0, status: 'PENDING' },
  { label: '已驳回', value: my.value.rejected ?? 0, status: 'REJECTED' }
])

const formVisible = ref(false)
const editing = ref(null)
const detailVisible = ref(false)
const detail = ref(null)

function onImgErr(e) { e.target.style.visibility = 'hidden' }

async function load() {
  loading.value = true
  try {
    const r = await obsApi.my({ page: params.page, size: params.size, status: status.value })
    Object.assign(page, r.data)
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
async function loadStats() {
  try { const r = await obsApi.myStats(); my.value = r.data || {} } catch (e) { /* ignore */ }
}
function reload() { params.page = 1; load() }
function switchStatus(s) { status.value = s; reload() }
function openForm(r) { editing.value = r || null; formVisible.value = true }
function onSubmitted() { load(); loadStats(); store.refreshMe().catch(() => {}) }
async function openDetail(r) {
  try {
    const res = await obsApi.detail(r.id)
    detail.value = res.data
    detailVisible.value = true
  } catch (e) { /* ignore */ }
}
async function withdraw(r) {
  await ElMessageBox.confirm(`确定要撤回「${r.proposedName}」这条观测记录吗？撤回后记录将被删除且无法恢复。`, '撤回观测', { type: 'warning', confirmButtonText: '撤回', cancelButtonText: '再想想' })
  try {
    await obsApi.remove(r.id)
    ElMessage.success('已撤回')
    onSubmitted()
  } catch (e) { /* ignore */ }
}
function actionText(a) { return { APPROVE: '审核通过', REJECT: '审核驳回', RESUBMIT: '修改重提', WITHDRAW: '撤回' }[a] || a }

onMounted(() => { load(); loadStats() })
</script>

<style scoped>
.my-stats { display: grid; grid-template-columns: repeat(5, 1fr); gap: 14px; margin-bottom: 16px; }
.ms-card { background: #fff; border-radius: 14px; padding: 16px 18px; box-shadow: var(--ct-shadow); border: 1.5px solid transparent; cursor: pointer; transition: all .15s; }
.ms-card:hover { transform: translateY(-2px); }
.ms-card.active { border-color: var(--ct-green); background: var(--ct-green-soft); }
.ms-card.points { cursor: default; background: linear-gradient(135deg, #fff7e3, #fff); }
.ms-card.points .ms-value { color: #c07a12; }
.ms-value { font-size: 26px; font-weight: 800; line-height: 1.2; }
.ms-label { font-size: 12.5px; color: var(--ct-ink-3); margin-top: 2px; }

.obs-list { display: flex; flex-direction: column; gap: 12px; min-height: 180px; }
.obs-row { display: flex; gap: 14px; padding: 12px; border-radius: 14px; border: 1px solid var(--ct-line); background: #fff; transition: all .15s; }
.obs-row:hover { border-color: #b7dccb; box-shadow: 0 8px 20px rgba(20, 80, 60, .07); }
.obs-cover { width: 128px; height: 96px; flex-shrink: 0; cursor: pointer; }
.obs-main { flex: 1; min-width: 0; }
.obs-title { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.obs-title b { font-size: 15.5px; cursor: pointer; }
.cat-tag { font-size: 12px; padding: 0 8px; border-radius: 10px; line-height: 20px; }
.obs-desc { font-size: 13px; color: var(--ct-ink-2); line-height: 1.6; margin: 6px 0; }
.obs-meta { display: flex; gap: 14px; flex-wrap: wrap; }
.obs-meta span { display: inline-flex; align-items: center; gap: 3px; }
.reject-line { margin-top: 6px; font-size: 12.5px; color: #c0392b; background: #fdf0ef; border-radius: 8px; padding: 4px 8px; display: flex; align-items: center; gap: 4px; }
.obs-right { width: 150px; flex-shrink: 0; display: flex; flex-direction: column; align-items: flex-end; justify-content: space-between; }
.conf { text-align: right; }
.conf b { display: block; font-size: 20px; }
.obs-actions { display: flex; gap: 2px; flex-wrap: wrap; justify-content: flex-end; }

.detail { display: flex; flex-direction: column; gap: 14px; }
.d-images { display: flex; gap: 8px; flex-wrap: wrap; }
.d-img { width: 150px; height: 112px; border-radius: 10px; overflow: hidden; }
.d-head { display: flex; align-items: center; gap: 10px; }
.d-head h3 { margin: 0; font-size: 18px; }
.d-block h4 { margin: 0 0 6px; font-size: 13px; color: var(--ct-ink-3); font-weight: 600; }
.d-block p { margin: 0; line-height: 1.8; font-size: 13.5px; white-space: pre-wrap; }
.d-block.reject { background: #fdf0ef; border-radius: 10px; padding: 10px 12px; }
.d-block.reject p { color: #b93a32; }
.cand-tags { display: flex; gap: 8px; flex-wrap: wrap; }
.cand-tag { background: var(--ct-green-soft); color: var(--ct-green-dark); border-radius: 20px; padding: 2px 12px; font-size: 12.5px; }
</style>
