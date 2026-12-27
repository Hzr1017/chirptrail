<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>公告管理</h2>
        <p>发布平台公告、观测规则与活动通知，置顶公告将优先展示在移动端首页</p>
      </div>
      <el-button type="primary" size="large" @click="openEdit(null)"><el-icon style="margin-right:4px"><Plus /></el-icon>发布公告</el-button>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="标题关键词" clearable style="width: 220px" @keyup.enter="reload"><template #prefix><el-icon><Search /></el-icon></template></el-input>
        <el-select v-model="query.type" placeholder="公告类型" clearable style="width: 130px" @change="reload">
          <el-option v-for="(v, k) in NOTICE_TYPES" :key="k" :label="v" :value="k" />
        </el-select>
        <el-select v-model="query.status" placeholder="发布状态" clearable style="width: 130px" @change="reload">
          <el-option label="已发布" :value="1" /><el-option label="草稿" :value="0" />
        </el-select>
        <el-button type="primary" @click="reload">查询</el-button>
        <span class="grow"></span>
        <span class="muted small">共 {{ total }} 条公告</span>
      </div>

      <el-table :data="records" v-loading="loading" stripe>
        <el-table-column label="标题" min-width="260">
          <template #default="{ row }">
            <div class="n-title">
              <el-tag v-if="row.top === 1" size="small" type="danger" effect="dark" round>置顶</el-tag>
              <b>{{ row.title }}</b>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="96">
          <template #default="{ row }"><el-tag size="small" effect="plain" round :type="row.type === 'RULE' ? 'warning' : row.type === 'EVENT' ? 'success' : 'primary'">{{ NOTICE_TYPES[row.type] || row.type }}</el-tag></template>
        </el-table-column>
        <el-table-column label="状态" width="96" align="center">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 1 ? 'success' : 'info'" effect="light" round>{{ row.status === 1 ? '已发布' : '草稿' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="views" label="浏览" width="80" align="center" />
        <el-table-column label="发布时间" width="160"><template #default="{ row }"><span class="small muted">{{ row.status === 1 ? fmtDateTime(row.publishTime) : '—' }}</span></template></el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="preview(row)">预览</el-button>
            <el-button size="small" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination background layout="total, prev, pager, next" :total="total" :page-size="query.size" :current-page="query.page" @current-change="(p) => { query.page = p; load() }" />
      </div>
    </div>

    <el-dialog v-model="editVisible" :title="form.id ? '编辑公告' : '发布公告'" width="680px" top="6vh" :close-on-click-modal="false">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="84px">
        <el-form-item label="标题" prop="title"><el-input v-model.trim="form.title" maxlength="80" show-word-limit placeholder="公告标题" /></el-form-item>
        <el-form-item label="类型" prop="type">
          <el-radio-group v-model="form.type"><el-radio-button v-for="(v, k) in NOTICE_TYPES" :key="k" :label="k">{{ v }}</el-radio-button></el-radio-group>
        </el-form-item>
        <el-form-item label="正文" prop="content"><el-input v-model="form.content" type="textarea" :rows="8" maxlength="10000" show-word-limit placeholder="支持换行，移动端将按段落展示" /></el-form-item>
        <el-form-item label="发布状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="立即发布" inactive-text="存为草稿" />
          <el-checkbox v-model="form.top" :true-value="1" :false-value="0" style="margin-left: 24px">置顶展示</el-checkbox>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="previewVisible" :title="pv?.title" width="560px">
      <div class="pv-meta"><el-tag size="small" effect="plain" round>{{ NOTICE_TYPES[pv?.type] }}</el-tag><span class="muted small">{{ fmtDateTime(pv?.publishTime || pv?.createTime) }}</span><span class="muted small">浏览 {{ pv?.views }}</span></div>
      <div class="pv-content">{{ pv?.content }}</div>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { noticeApi } from '@/api'
import { fmtDateTime, NOTICE_TYPES } from '@/utils/format'

const loading = ref(false)
const saving = ref(false)
const records = ref([])
const total = ref(0)
const query = reactive({ keyword: '', type: '', status: '', page: 1, size: 8 })
const editVisible = ref(false)
const formRef = ref()
const form = reactive(emptyForm())
const rules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }, { min: 2, max: 80, message: '标题长度 2~80 字', trigger: 'blur' }],
  content: [{ required: true, message: '请输入正文', trigger: 'blur' }, { min: 5, message: '正文至少 5 个字', trigger: 'blur' }],
  type: [{ required: true, message: '请选择类型', trigger: 'change' }]
}
const previewVisible = ref(false)
const pv = ref(null)
function emptyForm() { return { id: null, title: '', content: '', type: 'ANNOUNCE', status: 1, top: 0 } }

async function load() {
  loading.value = true
  try {
    const r = await noticeApi.page({ ...query, status: query.status === '' ? undefined : query.status })
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }
function openEdit(row) {
  Object.assign(form, emptyForm())
  if (row) Object.assign(form, { id: row.id, title: row.title, content: row.content || '', type: row.type, status: row.status, top: row.top || 0 })
  editVisible.value = true
}
async function save() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (form.id) { await noticeApi.update(form.id, { ...form }); ElMessage.success('保存成功') }
    else { await noticeApi.create({ ...form }); ElMessage.success('公告已保存') }
    editVisible.value = false
    load()
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function remove(row) {
  await ElMessageBox.confirm(`确定删除公告「${row.title}」吗？`, '删除公告', { type: 'warning' })
  try { await noticeApi.remove(row.id); ElMessage.success('已删除'); load() } catch (e) { /* ignore */ }
}
async function preview(row) {
  try {
    const r = await noticeApi.page({ keyword: row.title, page: 1, size: 1 })
    const full = (r.data.records || [])[0] || row
    // 列表接口已返回完整 content 字段
    pv.value = full
    previewVisible.value = true
    load()
  } catch (e) { /* ignore */ }
}
onMounted(load)
</script>

<style scoped>
.n-title { display: flex; align-items: center; gap: 8px; }
.n-title b { font-size: 14px; }
.pv-meta { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; }
.pv-content { font-size: 14px; line-height: 1.9; white-space: pre-wrap; color: #2c3e37; background: #fafcfb; border-radius: 12px; padding: 14px 16px; max-height: 60vh; overflow: auto; }
</style>
