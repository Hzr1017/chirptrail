<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>观测活动管理</h2>
        <p>组织校园观鸟、夜观昆虫、真菌观察等活动：发布报名、进行中签到、结束后自动为已签到用户发放积分</p>
      </div>
      <el-button type="primary" size="large" @click="openEdit(null)"><el-icon style="margin-right:4px"><Plus /></el-icon>发布活动</el-button>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="活动标题 / 组织者" clearable style="width: 240px" @keyup.enter="reload">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px" @change="reload">
          <el-option v-for="(v, k) in ACTIVITY_STATUS" :key="k" :label="v.text" :value="k" />
        </el-select>
        <el-button type="primary" @click="reload">查询</el-button>
        <span class="grow"></span>
        <span class="muted small">共 {{ total }} 场活动</span>
      </div>

      <div v-loading="loading" class="act-grid">
        <div class="act-card" v-for="a in records" :key="a.id">
          <div class="act-head">
            <div class="act-date">
              <b>{{ dayOf(a.startTime) }}</b><span>{{ monthOf(a.startTime) }}月</span>
            </div>
            <div class="act-title">
              <b class="ellipsis-2">{{ a.title }}</b>
              <div class="muted small">{{ a.organizer }} · {{ a.regionName || '全校' }}</div>
            </div>
            <el-tag :type="ACTIVITY_STATUS[a.status]?.type" effect="light" round>{{ ACTIVITY_STATUS[a.status]?.text }}</el-tag>
          </div>
          <p class="act-desc ellipsis-2">{{ a.description }}</p>
          <div class="act-meta">
            <span><el-icon><Clock /></el-icon>{{ shortTime(a.startTime) }} ~ {{ shortTime(a.endTime) }}</span>
            <span><el-icon><User /></el-icon><b>{{ a.signedCount ?? a.signupCount }}</b> / {{ a.quota }} 人</span>
            <span><el-icon><Medal /></el-icon>签到得 {{ a.points }} 积分</span>
          </div>
          <el-progress :percentage="Math.min(100, Math.round((a.signedCount ?? a.signupCount) * 100 / Math.max(1, a.quota)))" :stroke-width="6" :show-text="false" color="#2f9e6e" />
          <div class="act-foot">
            <el-button size="small" @click="openSignups(a)">报名名单</el-button>
            <el-dropdown trigger="click" @command="(s) => changeStatus(a, s)">
              <el-button size="small">流转状态<el-icon style="margin-left:3px"><ArrowDown /></el-icon></el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-for="(v, k) in ACTIVITY_STATUS" :key="k" :command="k" :disabled="a.status === k">{{ v.text }}</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <span class="grow"></span>
            <el-button size="small" link type="primary" @click="openEdit(a)">编辑</el-button>
            <el-button v-if="store.isAdmin" size="small" link type="danger" @click="removeAct(a)">删除</el-button>
          </div>
        </div>
        <el-empty v-if="!loading && !records.length" description="暂无活动" style="grid-column: 1 / -1" />
      </div>

      <div class="pager">
        <el-pagination background layout="total, prev, pager, next" :total="total" :page-size="query.size" :current-page="query.page" @current-change="(p) => { query.page = p; load() }" />
      </div>
    </div>

    <!-- 新增/编辑 -->
    <el-dialog v-model="editVisible" :title="form.id ? '编辑活动' : '发布活动'" width="680px" top="5vh" :close-on-click-modal="false">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="活动标题" prop="title"><el-input v-model.trim="form.title" maxlength="60" show-word-limit placeholder="如：春季观鸟周：寻找校园里的羽翼邻居" /></el-form-item>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="组织者" prop="organizer"><el-input v-model.trim="form.organizer" placeholder="如：生物社团" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="观测区域" prop="regionId">
            <el-select v-model="form.regionId" clearable placeholder="不限区域" style="width:100%"><el-option v-for="r in regions" :key="r.id" :label="r.name" :value="r.id" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="开始时间" prop="startTime"><el-date-picker v-model="form.startTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="结束时间" prop="endTime"><el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="报名截止" prop="signupDeadline"><el-date-picker v-model="form.signupDeadline" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="活动状态" prop="status">
            <el-select v-model="form.status" style="width:100%"><el-option v-for="(v, k) in ACTIVITY_STATUS" :key="k" :label="v.text" :value="k" /></el-select>
          </el-form-item></el-col>
          <el-col :span="8"><el-form-item label="名额" prop="quota"><el-input-number v-model="form.quota" :min="1" :max="500" controls-position="right" style="width:100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="签到积分" prop="points" label-width="80px"><el-input-number v-model="form.points" :min="0" :max="100" controls-position="right" style="width:100%" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="活动介绍" prop="description"><el-input v-model="form.description" type="textarea" :rows="4" maxlength="1000" show-word-limit placeholder="活动目的、集合地点、需携带物品、注意事项等" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <!-- 报名名单 -->
    <el-drawer v-model="signVisible" :title="`报名名单 · ${signAct?.title || ''}`" size="460px">
      <div class="sign-sum">
        <span>名额 {{ signAct?.quota }}</span><span>已报名 {{ signAct?.signedCount ?? signAct?.signupCount }}</span><span>签到可得 {{ signAct?.points }} 积分</span>
      </div>
      <el-table :data="signs" v-loading="signLoading" size="small">
        <el-table-column label="用户" min-width="140">
          <template #default="{ row }"><div class="u-cell"><UserAvatar :user="row" :size="26" /><b>{{ row.nickname }}</b></div></template>
        </el-table-column>
        <el-table-column label="角色" width="82"><template #default="{ row }"><span class="small">{{ ROLE_MAP[row.role]?.text || row.role }}</span></template></el-table-column>
        <el-table-column label="状态" width="84">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 2 ? 'success' : row.status === 1 ? 'warning' : 'info'" effect="light">{{ row.status === 2 ? '已签到' : row.status === 1 ? '已报名' : '已取消' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="报名时间" width="140"><template #default="{ row }"><span class="small muted">{{ shortTime(row.signupTime) }}</span></template></el-table-column>
      </el-table>
      <div class="pager" v-if="signTotal > signSize"><el-pagination small layout="prev, pager, next" :total="signTotal" :page-size="signSize" :current-page="signPage" @current-change="(p) => { signPage = p; loadSigns() }" /></div>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import UserAvatar from '@/components/UserAvatar.vue'
import { activityApi, regionApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { ACTIVITY_STATUS, ROLE_MAP, fmtDateTime, shortTime } from '@/utils/format'

const store = useUserStore()
const loading = ref(false)
const saving = ref(false)
const records = ref([])
const total = ref(0)
const regions = ref([])
const query = reactive({ keyword: '', status: '', page: 1, size: 9 })

const editVisible = ref(false)
const formRef = ref()
const form = reactive(emptyForm())
const rules = {
  title: [{ required: true, message: '请输入活动标题', trigger: 'blur' }],
  organizer: [{ required: true, message: '请输入组织者', trigger: 'blur' }],
  description: [{ required: true, min: 5, message: '请填写活动介绍（至少 5 个字）', trigger: 'blur' }],
  startTime: [{ required: true, message: '请选择开始时间', trigger: 'change' }],
  endTime: [{ required: true, message: '请选择结束时间', trigger: 'change' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}
function emptyForm() {
  const fmt = (d) => d.toISOString().slice(0, 19).replace('T', ' ')
  const start = new Date(Date.now() + 3 * 86400000); start.setHours(8, 0, 0, 0)
  return { id: null, title: '', cover: '', description: '', regionId: null, startTime: fmt(start), endTime: fmt(new Date(start.getTime() + 4 * 3600000)), signupDeadline: fmt(new Date(start.getTime() - 86400000)), quota: 30, points: 10, organizer: '生物社团', status: 'SIGNUP' }
}
const dayOf = (t) => String(t || '').slice(8, 10)
const monthOf = (t) => String(t || '').slice(5, 7)

async function load() {
  loading.value = true
  try {
    const r = await activityApi.page({ ...query })
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }

function openEdit(a) {
  Object.assign(form, emptyForm())
  if (a) Object.assign(form, { id: a.id, title: a.title, cover: a.cover || '', description: a.description || '', regionId: a.regionId, startTime: a.startTime, endTime: a.endTime, signupDeadline: a.signupDeadline || '', quota: a.quota, points: a.points, organizer: a.organizer, status: a.status })
  editVisible.value = true
}
async function save() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (form.id) { await activityApi.update(form.id, { ...form }); ElMessage.success('保存成功') }
    else { await activityApi.create({ ...form }); ElMessage.success('活动已发布') }
    editVisible.value = false
    load()
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function changeStatus(a, status) {
  let tip = `将「${a.title}」状态变更为「${ACTIVITY_STATUS[status]?.text}」？`
  if (status === 'FINISHED') tip = '活动结束后将为已签到用户发放积分，且不可恢复为进行中，确定结束活动吗？'
  await ElMessageBox.confirm(tip, '流转状态', { type: 'warning' })
  try {
    await activityApi.updateStatus(a.id, status)
    ElMessage.success('状态已更新')
    load()
  } catch (e) { /* ignore */ }
}
async function removeAct(a) {
  await ElMessageBox.confirm(`确定删除活动「${a.title}」吗？报名记录也会一并删除。`, '删除活动', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  try { await activityApi.remove(a.id); ElMessage.success('删除成功'); load() } catch (e) { /* ignore */ }
}

const signVisible = ref(false)
const signAct = ref(null)
const signs = ref([])
const signLoading = ref(false)
const signPage = ref(1)
const signSize = 10
const signTotal = ref(0)
async function loadSigns() {
  signLoading.value = true
  try { const r = await activityApi.signups(signAct.value.id, { page: signPage.value, size: signSize }); signs.value = r.data.records || []; signTotal.value = r.data.total || 0 } catch (e) { /* ignore */ } finally { signLoading.value = false }
}
function openSignups(a) { signAct.value = a; signPage.value = 1; signVisible.value = true; loadSigns() }

onMounted(async () => {
  load()
  try { const r = await regionApi.list(); regions.value = r.data || [] } catch (e) { /* ignore */ }
})
</script>

<style scoped>
.act-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; min-height: 200px; }
.act-card { border: 1px solid var(--ct-line); border-radius: 16px; padding: 14px 16px; background: #fff; display: flex; flex-direction: column; gap: 10px; transition: all .18s; }
.act-card:hover { box-shadow: 0 12px 26px rgba(20, 80, 60, .10); border-color: #b7dccb; transform: translateY(-2px); }
.act-head { display: flex; gap: 10px; align-items: flex-start; }
.act-date { width: 46px; height: 50px; border-radius: 12px; background: linear-gradient(160deg, #1f7a5a, #2f9e6e); color: #fff; display: flex; flex-direction: column; align-items: center; justify-content: center; flex-shrink: 0; line-height: 1.1; }
.act-date b { font-size: 19px; font-weight: 800; }
.act-date span { font-size: 11px; opacity: .85; }
.act-title { flex: 1; min-width: 0; }
.act-title b { font-size: 14.5px; line-height: 1.4; display: block; margin-bottom: 3px; }
.act-desc { margin: 0; font-size: 12.5px; color: var(--ct-ink-2); line-height: 1.65; min-height: 41px; }
.act-meta { display: flex; flex-wrap: wrap; gap: 6px 12px; font-size: 12px; color: var(--ct-ink-2); }
.act-meta span { display: inline-flex; align-items: center; gap: 3px; }
.act-foot { display: flex; align-items: center; gap: 6px; padding-top: 8px; border-top: 1px dashed var(--ct-line); }
.act-foot .grow { flex: 1; }
.u-cell { display: flex; align-items: center; gap: 8px; }
.sign-sum { display: flex; gap: 14px; background: var(--ct-green-soft); border-radius: 10px; padding: 10px 12px; font-size: 12.5px; color: var(--ct-ink-2); margin-bottom: 12px; }
@media (max-width: 1400px) { .act-grid { grid-template-columns: repeat(2, 1fr); } }
</style>
