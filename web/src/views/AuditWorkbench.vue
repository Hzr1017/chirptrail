<template>
  <div class="page audit-page">
    <div class="page-head">
      <div>
        <h2>审核工作台</h2>
        <p>按风险等级优先排序的待审队列：结合 AI 候选物种与审核辅助建议，逐条确认或驳回，支持批量处理</p>
      </div>
      <div class="head-stats">
        <div class="hs"><b>{{ total }}</b><span>待审核</span></div>
        <div class="hs high"><b>{{ counts.high }}</b><span>高风险</span></div>
        <div class="hs mid"><b>{{ counts.mid }}</b><span>中风险</span></div>
      </div>
    </div>

    <div class="audit-grid">
      <!-- 左：待审队列 -->
      <section class="card queue">
        <div class="toolbar">
          <el-input v-model="query.keyword" placeholder="编号 / 物种 / 提交人" clearable size="default" style="flex: 1; min-width: 120px" @keyup.enter="reload">
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
          <el-select v-model="query.risk" placeholder="风险" clearable style="width: 96px" @change="reload">
            <el-option label="高风险" value="高" /><el-option label="中风险" value="中" /><el-option label="低风险" value="低" />
          </el-select>
          <el-select v-model="query.category" placeholder="类群" clearable style="width: 110px" @change="reload">
            <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
          </el-select>
          <el-button circle @click="reload"><el-icon><Refresh /></el-icon></el-button>
        </div>

        <div class="batch-bar">
          <el-checkbox v-model="checkAll" :indeterminate="indeterminate" @change="onCheckAll">全选本页</el-checkbox>
          <span class="muted small">已选 {{ selectedIds.length }} 条</span>
          <span class="grow"></span>
          <el-button size="small" type="success" plain :disabled="!selectedIds.length" @click="openBatch('APPROVE')">批量通过</el-button>
          <el-button size="small" type="danger" plain :disabled="!selectedIds.length" @click="openBatch('REJECT')">批量驳回</el-button>
        </div>

        <div class="q-list" v-loading="loading">
          <div v-for="r in records" :key="r.id" class="q-item" :class="{ active: current && current.id === r.id, high: r.riskLevel === '高' }" @click="select(r)">
            <el-checkbox :model-value="selectedIds.includes(r.id)" @click.stop @change="(v) => toggleOne(r.id, v)" />
            <div class="q-cover cover-box"><img class="thumb" :src="imgUrl(r.cover)" alt="" @error="onImgErr" /></div>
            <div class="q-main">
              <div class="q-title">
                <b class="ellipsis">{{ r.proposedName }}</b>
                <el-tag size="small" :type="RISK_MAP[r.riskLevel]?.type || 'info'" effect="dark" round>{{ RISK_MAP[r.riskLevel]?.text || r.riskLevel }}</el-tag>
              </div>
              <div class="q-meta muted small">
                <span>{{ r.category }}</span><span>·</span><span>{{ r.regionName }}</span><span>·</span><span>{{ r.count }} 只/株</span>
              </div>
              <div class="q-meta muted small">
                <span><el-icon><User /></el-icon> {{ r.userNickname }}</span>
                <span><el-icon><Clock /></el-icon> {{ shortTime(r.createTime) }}</span>
              </div>
            </div>
            <div class="q-conf" v-if="r.aiConfidence !== null && r.aiConfidence !== undefined">
              <b :style="{ color: r.aiConfidence >= 0.6 ? '#2f9e6e' : r.aiConfidence >= 0.3 ? '#c07a12' : '#d9534f' }">{{ pct(r.aiConfidence) }}</b>
              <span class="muted small">AI 置信</span>
            </div>
          </div>
          <el-empty v-if="!loading && !records.length" description="太棒了，队列已清空 🎉" :image-size="80" />
        </div>

        <div class="q-pager" v-if="total > query.size">
          <el-pagination small layout="prev, pager, next" :total="total" :page-size="query.size" :current-page="query.page" @current-change="(p) => { query.page = p; load() }" />
        </div>
      </section>

      <!-- 右：审核详情 -->
      <section class="card review">
        <template v-if="!current">
          <div class="empty-review">
            <div class="er-ico">📋</div>
            <h3>请从左侧队列选择一条观测记录</h3>
            <p class="muted">系统会展示观测照片、描述、AI 候选物种与风险等级，你可以一键获取 AI 审核建议</p>
            <div class="flow">
              <div><b>① 看照片</b><span>核对主体是否清晰、是否为野外实拍</span></div>
              <div><b>② 对候选</b><span>比较 AI 候选与描述、类群是否一致</span></div>
              <div><b>③ 做决定</b><span>确认物种通过，或填写理由驳回</span></div>
            </div>
          </div>
        </template>

        <template v-else>
          <div class="rv-head">
            <div>
              <div class="rv-no"><span class="mono">{{ current.obsNo }}</span><el-tag size="small" :type="RISK_MAP[current.riskLevel]?.type" effect="light" round>风险 {{ RISK_MAP[current.riskLevel]?.text || current.riskLevel }}</el-tag></div>
              <h3>{{ current.proposedName }} <small class="muted">上报物种</small></h3>
            </div>
            <div class="rv-head-right">
              <span class="muted small">提交于 {{ fmtDateTime(current.createTime) }}</span>
              <div class="user-line"><UserAvatar :user="{ nickname: current.userNickname, avatar: current.userAvatar }" :size="26" /><b>{{ current.userNickname }}</b><span class="muted small">积分 {{ current.userPoints ?? '-' }}</span></div>
            </div>
          </div>

          <div class="rv-body">
            <!-- 照片 -->
            <div class="rv-images">
              <el-image v-for="(im, i) in current.images" :key="im.id" :src="imgUrl(im.url)" :preview-src-list="current.images.map((x) => imgUrl(x.url))" :initial-index="i" fit="cover" class="rv-img" />
            </div>

            <div class="rv-cols">
              <!-- 左栏：信息 + AI 候选 -->
              <div class="rv-col">
                <div class="rv-block">
                  <h4>观测信息</h4>
                  <div class="kv-grid">
                    <div><span>类群</span><b>{{ current.category }}</b></div>
                    <div><span>数量</span><b>{{ current.count }}</b></div>
                    <div><span>观测区域</span><b>{{ current.regionName }}（{{ current.regionType || '—' }}）</b></div>
                    <div><span>观察时间</span><b>{{ fmtDateTime(current.observedAt) }}</b></div>
                    <div><span>生境</span><b>{{ current.habitat || '—' }}</b></div>
                    <div><span>天气</span><b>{{ current.weather || '—' }}</b></div>
                  </div>
                  <div class="desc-label muted small">观测描述</div>
                  <p class="desc">{{ current.description }}</p>
                </div>

                <div class="rv-block">
                  <h4>AI 候选物种 <span class="muted small" style="font-weight:400">点击即可采用为确认物种</span></h4>
                  <div v-if="current.aiCandidates?.length" class="rv-cands">
                    <div v-for="(c, i) in current.aiCandidates" :key="i" class="rv-cand" :class="{ chosen: speciesId === c.speciesId }" @click="chooseSpecies(c.speciesId, c.name)">
                      <div class="rc-rank">{{ i + 1 }}</div>
                      <div class="rc-main">
                        <b>{{ c.name }}</b><span class="muted small">{{ c.category }} · {{ srcText(c.source) }}</span>
                      </div>
                      <div class="rc-conf" :style="{ color: (c.confidence || 0) >= 0.6 ? '#2f9e6e' : (c.confidence || 0) >= 0.3 ? '#c07a12' : '#d9534f' }">{{ pct(c.confidence) }}</div>
                      <el-icon v-if="speciesId === c.speciesId" class="rc-ok"><CircleCheckFilled /></el-icon>
                    </div>
                  </div>
                  <p v-else class="muted small">提交时未附带 AI 候选，请手动选择确认物种。</p>

                  <div class="pick-species">
                    <span class="lbl">确认物种</span>
                    <el-select v-model="speciesId" filterable placeholder="搜索并选择最终确认的物种" style="flex: 1" @change="onSpeciesPick">
                      <el-option v-for="s in speciesOptions" :key="s.id" :label="`${s.nameCn}（${s.category}·${s.nameLatin}）`" :value="s.id" />
                    </el-select>
                  </div>
                </div>
              </div>

              <!-- 右栏：AI 建议 + 审核操作 -->
              <div class="rv-col">
                <div class="rv-block advice">
                  <div class="adv-head">
                    <h4>AI 审核辅助建议</h4>
                    <el-button size="small" type="primary" plain :loading="adviceLoading" @click="loadAdvice"><el-icon style="margin-right:3px"><MagicStick /></el-icon>获取建议</el-button>
                  </div>
                  <div v-if="!advice" class="adv-empty muted small">由本地大模型结合记录内容与 AI 置信度给出参考意见，仅供参考，最终以专家判断为准。</div>
                  <template v-else>
                    <div class="adv-tags">
                      <span class="adv-sug" :class="advice.suggestion?.toLowerCase()">{{ sugText(advice.suggestion) }}</span>
                      <span class="adv-risk">风险：{{ RISK_MAP[advice.riskLevel]?.text || advice.riskLevel }}</span>
                      <span class="muted small">{{ advice.costMs }} ms</span>
                    </div>
                    <p class="adv-text">{{ advice.reason }}</p>
                    <p v-if="advice.tips" class="adv-tips">💡 {{ advice.tips }}</p>
                  </template>
                </div>

                <div class="rv-block">
                  <h4>审核意见</h4>
                  <el-input v-model="remark" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="通过时可选填备注；驳回时必须填写理由，将展示给提交人并计入审核日志" />
                  <div class="quick-remarks">
                    <span v-for="t in quickRemarks" :key="t" class="qr" @click="appendRemark(t)">{{ t }}</span>
                  </div>
                </div>

                <div class="rv-actions">
                  <el-button type="success" size="large" :loading="acting" :disabled="!speciesId" @click="doAudit('APPROVE')">
                    <el-icon style="margin-right:4px"><CircleCheck /></el-icon>通过并确认物种
                  </el-button>
                  <el-button type="danger" size="large" plain :loading="acting" @click="doAudit('REJECT')">
                    <el-icon style="margin-right:4px"><CircleClose /></el-icon>驳回
                  </el-button>
                </div>
                <div v-if="!speciesId" class="muted small" style="margin-top:-6px">通过前请先从 AI 候选中采用一个物种，或在「确认物种」中手动选择。</div>

                <div class="rv-block" v-if="current.logs?.length">
                  <h4>审核轨迹</h4>
                  <el-timeline>
                    <el-timeline-item v-for="l in current.logs" :key="l.id" :timestamp="fmtDateTime(l.createTime)" :type="l.action === 'APPROVE' ? 'success' : l.action === 'REJECT' ? 'danger' : 'primary'">
                      {{ actionText(l.action) }} · {{ l.auditorName || '提交人' }}<span v-if="l.remark" class="muted">（{{ l.remark }}）</span>
                    </el-timeline-item>
                  </el-timeline>
                </div>
              </div>
            </div>
          </div>
        </template>
      </section>
    </div>

    <!-- 批量审核弹窗 -->
    <el-dialog v-model="batchVisible" :title="batchAction === 'APPROVE' ? '批量通过' : '批量驳回'" width="460px">
      <el-alert v-if="batchAction === 'APPROVE'" type="info" :closable="false" show-icon title="批量通过将以每条记录的 AI 首选物种作为确认物种；若某条缺少可确认物种，将单独列为失败并保留在队列中。" />
      <el-alert v-else type="warning" :closable="false" show-icon title="批量驳回将把同一个驳回理由应用到所选的全部记录。" />
      <el-input v-model="batchRemark" type="textarea" :rows="3" maxlength="200" show-word-limit :placeholder="batchAction === 'REJECT' ? '请填写驳回理由（必填）' : '备注（选填）'" style="margin-top: 14px" />
      <template #footer>
        <el-button @click="batchVisible = false">取消</el-button>
        <el-button :type="batchAction === 'APPROVE' ? 'success' : 'danger'" :loading="batchLoading" @click="doBatch">确认{{ batchAction === 'APPROVE' ? '通过' : '驳回' }} {{ selectedIds.length }} 条</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import UserAvatar from '@/components/UserAvatar.vue'
import { aiApi, auditApi, obsApi, speciesApi } from '@/api'
import { imgUrl, fmtDateTime, shortTime, pct, CATEGORIES, RISK_MAP } from '@/utils/format'

const loading = ref(false)
const acting = ref(false)
const adviceLoading = ref(false)
const query = reactive({ keyword: '', risk: '', category: '', page: 1, size: 12 })
const records = ref([])
const total = ref(0)
const current = ref(null)
const speciesOptions = ref([])
const speciesId = ref(null)
const speciesName = ref('')
const remark = ref('')
const advice = ref(null)
const selectedIds = ref([])
const checkAll = ref(false)
const indeterminate = ref(false)

const batchVisible = ref(false)
const batchAction = ref('APPROVE')
const batchRemark = ref('')
const batchLoading = ref(false)

const quickRemarks = ['特征与描述一致，同意通过', '图片与上报物种不符，请重新拍摄确认', '描述信息过少，请补充形态与生境细节', '图片非本人拍摄或疑似来自网络，不予通过', '疑似重复提交，请勿重复上报']
const counts = computed(() => {
  const c = { high: 0, mid: 0 }
  for (const r of records.value) { if (r.riskLevel === '高') c.high++; if (r.riskLevel === '中') c.mid++ }
  return c
})

function onImgErr(e) { e.target.style.visibility = 'hidden' }
function srcText(s) { return { IMAGE: '图像模型', LLM: '大模型', RULE: '规则兜底' }[s] || s }
function sugText(s) { return { APPROVE: '建议通过', REJECT: '建议驳回', MANUAL: '建议人工复核' }[String(s || '').toUpperCase()] || s || '参考建议' }
function actionText(a) { return { APPROVE: '审核通过', REJECT: '审核驳回', RESUBMIT: '修改重提', WITHDRAW: '撤回' }[a] || a }

async function load() {
  loading.value = true
  try {
    const r = await auditApi.queue({ ...query })
    records.value = r.data.records || []
    total.value = r.data.total || 0
    selectedIds.value = selectedIds.value.filter((id) => records.value.some((x) => x.id === id))
    syncCheckState()
    // 保持右侧选中项为最新数据；若当前项已不在列表则自动选第一条
    if (current.value) {
      const still = records.value.find((x) => x.id === current.value.id)
      if (still) current.value = still
      else if (records.value.length) select(records.value[0])
      else current.value = null
    } else if (records.value.length) {
      select(records.value[0])
    }
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }

async function select(r) {
  current.value = r
  speciesId.value = null
  speciesName.value = ''
  remark.value = ''
  advice.value = null
  try {
    const res = await obsApi.detail(r.id)
    if (current.value && current.value.id === r.id) {
      current.value = { ...r, ...res.data }
      // 默认采用 AI 首选候选（若有），减少专家点击
      const top = (res.data.aiCandidates || [])[0]
      if (top && !speciesId.value) { speciesId.value = top.speciesId; speciesName.value = top.name }
      else if (res.data.aiTop1SpeciesId) { speciesId.value = res.data.aiTop1SpeciesId }
    }
  } catch (e) { /* ignore */ }
}

function chooseSpecies(id, name) { speciesId.value = id; speciesName.value = name }
function onSpeciesPick(id) { const s = speciesOptions.value.find((x) => x.id === id); speciesName.value = s ? s.nameCn : '' }
function appendRemark(t) { remark.value = remark.value ? (remark.value.replace(/[；;]\s*$/, '') + '；' + t) : t }

async function loadAdvice() {
  if (!current.value) return
  adviceLoading.value = true
  try {
    const r = await aiApi.auditAdvice(current.value.id)
    advice.value = r.data
  } catch (e) { /* ignore */ } finally { adviceLoading.value = false }
}

async function doAudit(action) {
  if (action === 'APPROVE' && !speciesId.value) { ElMessage.warning('请先确认物种'); return }
  if (action === 'REJECT' && !remark.value.trim()) { ElMessage.warning('驳回时必须填写理由'); return }
  if (action === 'REJECT') {
    await ElMessageBox.confirm(`确定驳回「${current.value.proposedName}」这条观测记录吗？`, '驳回确认', { type: 'warning', confirmButtonText: '驳回', cancelButtonText: '取消' })
  }
  acting.value = true
  try {
    const r = await auditApi.audit(current.value.id, { action, speciesId: action === 'APPROVE' ? speciesId.value : null, remark: remark.value.trim(), version: current.value.version })
    ElMessage.success(action === 'APPROVE' ? `已通过，确认物种：${r.data.speciesName}` : '已驳回并通知提交人')
    current.value = null
    load()
  } catch (e) {
    if (e?.code === 409) load()
  } finally { acting.value = false }
}

// ---------------- 批量审核
function syncCheckState() {
  const ids = records.value.map((r) => r.id)
  const sel = ids.filter((id) => selectedIds.value.includes(id))
  checkAll.value = ids.length > 0 && sel.length === ids.length
  indeterminate.value = sel.length > 0 && sel.length < ids.length
}
function onCheckAll(v) {
  selectedIds.value = v ? records.value.map((r) => r.id) : []
  syncCheckState()
}
function toggleOne(id, v) {
  if (v) { if (!selectedIds.value.includes(id)) selectedIds.value.push(id) } else { selectedIds.value = selectedIds.value.filter((x) => x !== id) }
  syncCheckState()
}
function openBatch(action) {
  if (!selectedIds.value.length) { ElMessage.warning('请先勾选要处理的记录'); return }
  batchAction.value = action
  batchRemark.value = ''
  batchVisible.value = true
}
async function doBatch() {
  if (batchAction.value === 'REJECT' && !batchRemark.value.trim()) { ElMessage.warning('请填写统一的驳回理由'); return }
  batchLoading.value = true
  try {
    const r = await auditApi.batch({ ids: selectedIds.value, action: batchAction.value, remark: batchRemark.value.trim() })
    const d = r.data
    if (d.failed?.length) {
      ElMessage.warning(`成功 ${d.success} 条，失败 ${d.failed.length} 条：${d.failed[0].reason}`)
      selectedIds.value = d.failed.map((f) => f.id)
    } else {
      ElMessage.success(`批量${batchAction.value === 'APPROVE' ? '通过' : '驳回'}成功 ${d.success} 条`)
      selectedIds.value = []
    }
    batchVisible.value = false
    load()
  } catch (e) { /* ignore */ } finally { batchLoading.value = false }
}

function onPushEvent(e) {
  const t = e.detail?.type
  if (t === 'observation.created' || t === 'observation.audit-changed') load()
}

onMounted(async () => {
  window.addEventListener('ct-push', onPushEvent)
  load()
  try { const r = await speciesApi.list(''); speciesOptions.value = r.data || [] } catch (e) { /* ignore */ }
})
onBeforeUnmount(() => window.removeEventListener('ct-push', onPushEvent))
</script>

<style scoped>
.audit-page { display: flex; flex-direction: column; height: 100%; }
.head-stats { display: flex; gap: 10px; }
.hs { background: #fff; border-radius: 12px; padding: 8px 16px; text-align: center; box-shadow: var(--ct-shadow); min-width: 82px; }
.hs b { display: block; font-size: 20px; font-weight: 800; line-height: 1.2; }
.hs span { font-size: 11.5px; color: var(--ct-ink-3); }
.hs.high b { color: #d9534f; }
.hs.mid b { color: #c07a12; }

.audit-grid { display: grid; grid-template-columns: 420px 1fr; gap: 16px; align-items: start; }
.queue { display: flex; flex-direction: column; padding: 14px; position: sticky; top: 0; }
.queue .toolbar { margin-bottom: 10px; }
.batch-bar { display: flex; align-items: center; gap: 10px; padding: 8px 4px; border-top: 1px solid var(--ct-line); border-bottom: 1px solid var(--ct-line); margin-bottom: 8px; }
.batch-bar .grow { flex: 1; }
.q-list { display: flex; flex-direction: column; gap: 8px; min-height: 240px; max-height: calc(100vh - 330px); overflow-y: auto; padding-right: 2px; }
.q-item { display: flex; align-items: center; gap: 10px; padding: 10px; border-radius: 12px; border: 1.5px solid var(--ct-line); cursor: pointer; transition: all .15s; background: #fff; }
.q-item:hover { border-color: #b7dccb; background: #fafdfb; }
.q-item.active { border-color: var(--ct-green); background: var(--ct-green-soft); box-shadow: 0 6px 16px rgba(31, 122, 90, .10); }
.q-item.high { border-left: 4px solid #e0655f; }
.q-cover { width: 66px; height: 54px; flex-shrink: 0; border-radius: 10px; }
.q-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.q-title { display: flex; align-items: center; gap: 6px; }
.q-title b { font-size: 14px; }
.q-meta { display: flex; align-items: center; gap: 5px; flex-wrap: wrap; }
.q-conf { text-align: right; flex-shrink: 0; display: flex; flex-direction: column; align-items: flex-end; }
.q-conf b { font-size: 16px; line-height: 1.2; }
.q-pager { display: flex; justify-content: center; padding-top: 10px; }

.review { padding: 0; overflow: hidden; min-height: 560px; }
.empty-review { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 70px 30px; text-align: center; }
.er-ico { font-size: 56px; margin-bottom: 8px; }
.empty-review h3 { margin: 0 0 6px; font-size: 17px; }
.empty-review p { margin: 0 0 24px; }
.flow { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; max-width: 640px; }
.flow > div { background: var(--ct-green-soft); border-radius: 12px; padding: 12px; text-align: left; }
.flow b { display: block; font-size: 13px; margin-bottom: 4px; color: var(--ct-green-dark); }
.flow span { font-size: 12px; color: var(--ct-ink-2); line-height: 1.6; }

.rv-head { display: flex; justify-content: space-between; gap: 16px; padding: 16px 20px; border-bottom: 1px solid var(--ct-line); background: linear-gradient(100deg, #f6fbf8, #fff); }
.rv-no { display: flex; align-items: center; gap: 8px; margin-bottom: 4px; }
.rv-head h3 { margin: 0; font-size: 21px; letter-spacing: .5px; }
.rv-head h3 small { font-size: 12px; font-weight: 400; margin-left: 4px; }
.rv-head-right { text-align: right; display: flex; flex-direction: column; gap: 6px; align-items: flex-end; }
.user-line { display: flex; align-items: center; gap: 6px; }
.rv-body { padding: 16px 20px 22px; }
.rv-images { display: flex; gap: 10px; flex-wrap: wrap; margin-bottom: 14px; }
.rv-img { width: 170px; height: 128px; border-radius: 12px; overflow: hidden; cursor: zoom-in; background: #eef3f0; }
.rv-cols { display: grid; grid-template-columns: 1.05fr 1fr; gap: 18px; }
.rv-col { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
.rv-block { background: #fbfdfc; border: 1px solid var(--ct-line); border-radius: 14px; padding: 12px 14px; }
.rv-block h4 { margin: 0 0 10px; font-size: 13.5px; }
.kv-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px 14px; margin-bottom: 10px; }
.kv-grid > div { display: flex; flex-direction: column; gap: 1px; }
.kv-grid span { font-size: 11.5px; color: var(--ct-ink-3); }
.kv-grid b { font-size: 13px; font-weight: 600; }
.desc-label { margin-bottom: 2px; }
.desc { margin: 0; font-size: 13.5px; line-height: 1.85; color: #2c3e37; white-space: pre-wrap; }
.rv-cands { display: flex; flex-direction: column; gap: 8px; margin-bottom: 12px; }
.rv-cand { display: flex; align-items: center; gap: 10px; padding: 9px 10px; border-radius: 10px; border: 1.5px solid var(--ct-line); background: #fff; cursor: pointer; transition: all .15s; }
.rv-cand:hover { border-color: #9fd3bd; }
.rv-cand.chosen { border-color: var(--ct-green); background: var(--ct-green-soft); }
.rc-rank { width: 22px; height: 22px; border-radius: 50%; background: #eef3f0; color: #5b6b64; font-size: 12px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.rv-cand.chosen .rc-rank { background: var(--ct-green); color: #fff; }
.rc-main { flex: 1; min-width: 0; display: flex; flex-direction: column; line-height: 1.3; }
.rc-main b { font-size: 14px; }
.rc-conf { font-weight: 800; font-size: 16px; }
.rc-ok { color: var(--ct-green); font-size: 18px; }
.pick-species { display: flex; align-items: center; gap: 10px; }
.pick-species .lbl { font-size: 12.5px; color: var(--ct-ink-2); flex-shrink: 0; }

.adv-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
.adv-head h4 { margin: 0; }
.adv-empty { line-height: 1.7; }
.adv-tags { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-bottom: 8px; }
.adv-sug { padding: 2px 12px; border-radius: 20px; font-size: 12.5px; font-weight: 700; background: #eef3f0; color: #4a5c55; }
.adv-sug.approve { background: #e3f6ec; color: #1a7a52; }
.adv-sug.reject { background: #fdecea; color: #b93a32; }
.adv-sug.manual { background: #fdf3e1; color: #9a6410; }
.adv-risk { font-size: 12.5px; color: var(--ct-ink-2); }
.adv-text { margin: 0 0 6px; font-size: 13px; line-height: 1.8; }
.adv-tips { margin: 0; font-size: 12.5px; color: #7a5a12; background: #fdf6e8; border-radius: 8px; padding: 6px 8px; line-height: 1.7; }
.quick-remarks { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.qr { font-size: 12px; background: var(--ct-green-soft); color: var(--ct-green-dark); padding: 3px 9px; border-radius: 20px; cursor: pointer; }
.qr:hover { background: #dcefe5; }
.rv-actions { display: flex; gap: 10px; }
.rv-actions .el-button { flex: 1; height: 44px; font-weight: 700; }

@media (max-width: 1350px) { .audit-grid { grid-template-columns: 360px 1fr; } .rv-cols { grid-template-columns: 1fr; } }
@media (max-width: 1050px) { .audit-grid { grid-template-columns: 1fr; } .queue { position: static; } .q-list { max-height: 360px; } }
</style>
