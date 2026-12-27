<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>AI 与参数配置</h2>
        <p>维护大模型提示词模板、系统参数与类群字典；修改后即时热加载生效，无需重启服务</p>
      </div>
      <div>
        <el-button :loading="pinging" @click="pingModel"><el-icon style="margin-right:4px"><Connection /></el-icon>测试模型连通性</el-button>
        <el-button type="primary" @click="reloadDict"><el-icon style="margin-right:4px"><Refresh /></el-icon>重载提示词与参数</el-button>
      </div>
    </div>

    <!-- 模型状态 -->
    <div class="model-row">
      <div class="model-card">
        <div class="mc-ico">🧠</div>
        <div class="mc-main">
          <span class="muted small">文本大模型（AI 问答 / 科普 / 审核建议 / 周报 / 润色）</span>
          <b>{{ info?.llm?.model || '—' }}</b>
          <div class="muted small">接入方式：{{ info?.llm?.provider }} · {{ info?.llm?.inited ? '已初始化' : '未就绪' }}</div>
        </div>
        <el-tag :type="pingResult ? (pingResult.ok ? 'success' : 'danger') : 'info'" effect="light" round>
          {{ pingResult ? (pingResult.ok ? `可用 · ${pingResult.costMs} ms` : '不可用') : '未测试' }}
        </el-tag>
      </div>
      <div class="model-card">
        <div class="mc-ico">👁️</div>
        <div class="mc-main">
          <span class="muted small">图像分类模型（物种识别 Top-3）</span>
          <b>{{ info?.vision?.model || 'MobileNetV2 (ONNX Runtime)' }}</b>
          <div class="muted small">本地 ONNX 推理 · ImageNet 1000 类 → 图鉴物种映射</div>
        </div>
        <el-tag :type="info?.vision?.available ? 'success' : 'danger'" effect="light" round>{{ info?.vision?.available ? '已加载' : '未加载' }}</el-tag>
      </div>
      <div class="model-card">
        <div class="mc-ico">📈</div>
        <div class="mc-main">
          <span class="muted small">AI 调用统计（图像识别日志）</span>
          <b>{{ aiStats?.total ?? 0 }} 次 · 成功率 {{ aiStats?.successRate ?? 0 }}%</b>
          <div class="muted small">平均耗时 {{ aiStats?.avgConfidence !== undefined ? aiStats?.avgCost : '—' }} ms · 降级率 {{ aiStats?.fallbackRate ?? 0 }}%</div>
        </div>
        <el-button size="small" round @click="router.push('/monitor')">查看监控</el-button>
      </div>
    </div>
    <div v-if="pingResult" class="ping-box" :class="{ bad: !pingResult.ok }">
      <b>{{ pingResult.ok ? '模型响应正常' : '模型响应异常' }}</b>
      <span v-if="pingResult.ok">回复：「{{ pingResult.reply }}」 · 模型 {{ pingResult.model }} · 耗时 {{ pingResult.costMs }} ms（首次调用含模型加载，耗时可能偏长）</span>
      <span v-else>{{ pingResult.error || '请检查 Ollama 服务与模型是否已启动' }}</span>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-radio-group v-model="dtype" @change="reload">
          <el-radio-button label="AI_PROMPT">AI 提示词模板</el-radio-button>
          <el-radio-button label="SYS_PARAM">系统参数</el-radio-button>
          <el-radio-button label="CATEGORY">类群字典</el-radio-button>
        </el-radio-group>
        <el-input v-model="keyword" placeholder="搜索标签 / 说明 / 内容" clearable style="width: 220px" @keyup.enter="reload"><template #prefix><el-icon><Search /></el-icon></template></el-input>
        <el-button @click="reload">查询</el-button>
        <span class="grow"></span>
        <el-tooltip :content="dtype === 'CATEGORY' ? '新增一个类群字典项' : '提示词与系统参数键名由程序约定，不支持新增，仅可编辑内容或停用'" placement="top">
          <span><el-button type="primary" :disabled="dtype !== 'CATEGORY'" @click="openEdit(null)"><el-icon style="margin-right:4px"><Plus /></el-icon>新增</el-button></span>
        </el-tooltip>
      </div>

      <el-table :data="records" v-loading="loading" stripe>
        <el-table-column label="键名 / 标签" width="170">
          <template #default="{ row }"><span class="mono">{{ row.dictLabel }}</span></template>
        </el-table-column>
        <el-table-column label="内容 / 取值" min-width="380">
          <template #default="{ row }">
            <div class="val" :class="{ long: dtype === 'AI_PROMPT' }">{{ row.dictValue }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="说明" width="200" show-overflow-tooltip />
        <el-table-column prop="sort" label="排序" width="70" align="center" />
        <el-table-column label="状态" width="84" align="center">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 1 ? 'success' : 'info'" effect="light" round>{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="更新时间" width="160"><template #default="{ row }"><span class="small muted">{{ fmtDateTime(row.updateTime) }}</span></template></el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.dictType === 'CATEGORY'" size="small" link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination background layout="total, prev, pager, next" :total="total" :page-size="size" :current-page="page" @current-change="(p) => { page = p; load() }" />
      </div>
    </div>

    <el-dialog v-model="editVisible" :title="form.id ? '编辑字典项' : '新增类群字典'" width="640px" :close-on-click-modal="false">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="字典类型"><el-input :model-value="DICT_TYPES[form.dictType] || form.dictType" disabled /></el-form-item>
        <el-form-item label="键名 / 标签" prop="dictLabel">
          <el-input v-model.trim="form.dictLabel" :disabled="!!form.id && form.dictType !== 'CATEGORY'" placeholder="程序读取的键名，如 chat_guide" />
        </el-form-item>
        <el-form-item label="内容 / 取值" prop="dictValue">
          <el-input v-model="form.dictValue" type="textarea" :rows="form.dictType === 'AI_PROMPT' ? 10 : 2" maxlength="4000" show-word-limit placeholder="提示词正文或参数取值" />
        </el-form-item>
        <el-form-item label="说明"><el-input v-model.trim="form.remark" maxlength="200" placeholder="用途说明，便于后续维护" /></el-form-item>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="排序"><el-input-number v-model="form.sort" :min="0" :max="999" controls-position="right" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="停用" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存并立即生效</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { aiApi, dictApi, statsApi } from '@/api'
import { fmtDateTime, DICT_TYPES } from '@/utils/format'

const router = useRouter()
const dtype = ref('AI_PROMPT')
const keyword = ref('')
const loading = ref(false)
const saving = ref(false)
const pinging = ref(false)
const records = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const info = ref(null)
const aiStats = ref(null)
const pingResult = ref(null)

const editVisible = ref(false)
const formRef = ref()
const form = reactive(emptyForm())
const rules = {
  dictLabel: [{ required: true, message: '请输入键名 / 标签', trigger: 'blur' }],
  dictValue: [{ required: true, message: '请输入内容 / 取值', trigger: 'blur' }]
}
function emptyForm() { return { id: null, dictType: 'CATEGORY', dictLabel: '', dictValue: '', remark: '', sort: 10, status: 1 } }

async function load() {
  loading.value = true
  try {
    const r = await dictApi.page({ type: dtype.value, keyword: keyword.value, page: page.value, size: size.value })
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { page.value = 1; load() }
async function loadMeta() {
  try { const r = await statsApi.systemInfo(); info.value = r.data } catch (e) { /* ignore */ }
  try { const r = await aiApi.stats(); aiStats.value = r.data } catch (e) { /* ignore */ }
}
async function pingModel() {
  pinging.value = true
  pingResult.value = null
  try { const r = await aiApi.ping(); pingResult.value = r.data } catch (e) { pingResult.value = { ok: false, error: e?.msg || '请求失败' } } finally { pinging.value = false; loadMeta() }
}
async function reloadDict() {
  try { await dictApi.reload(); ElMessage.success('提示词与系统参数已重新加载'); load() } catch (e) { /* ignore */ }
}
function openEdit(row) {
  Object.assign(form, emptyForm())
  form.dictType = dtype.value
  if (row) Object.assign(form, { id: row.id, dictType: row.dictType, dictLabel: row.dictLabel, dictValue: row.dictValue, remark: row.remark || '', sort: row.sort, status: row.status })
  editVisible.value = true
}
async function save() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (form.id) { await dictApi.update(form.id, { ...form }); ElMessage.success('保存成功，已即时生效') }
    else { await dictApi.create({ ...form }); ElMessage.success('新增成功') }
    editVisible.value = false
    load()
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function remove(row) {
  await ElMessageBox.confirm(`确定删除字典项「${row.dictLabel}」吗？`, '删除字典项', { type: 'warning' })
  try { await dictApi.remove(row.id); ElMessage.success('已删除'); load() } catch (e) { /* ignore */ }
}

onMounted(() => { load(); loadMeta() })
</script>

<style scoped>
.model-row { display: grid; grid-template-columns: repeat(3, 1fr); gap: 14px; margin-bottom: 14px; }
.model-card { background: #fff; border-radius: 14px; padding: 14px 16px; display: flex; align-items: center; gap: 12px; box-shadow: var(--ct-shadow); border: 1px solid rgba(227, 236, 231, .8); }
.mc-ico { width: 42px; height: 42px; border-radius: 12px; background: var(--ct-green-soft); display: flex; align-items: center; justify-content: center; font-size: 20px; flex-shrink: 0; }
.mc-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 1px; }
.mc-main b { font-size: 14px; }
.ping-box { background: #e9f7f0; border: 1px solid #bfe3d1; color: #175c43; border-radius: 12px; padding: 10px 14px; font-size: 13px; margin-bottom: 14px; display: flex; gap: 10px; align-items: baseline; flex-wrap: wrap; }
.ping-box.bad { background: #fdecea; border-color: #f3c1bd; color: #9c2f28; }
.val { font-size: 12.5px; line-height: 1.7; color: #34463f; }
.val.long { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
@media (max-width: 1250px) { .model-row { grid-template-columns: 1fr; } }
</style>
