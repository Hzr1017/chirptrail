<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>观测区域</h2>
        <p>校园生物多样性观测样区：每个区域记录中心坐标与覆盖半径，观测记录按区域汇总统计</p>
      </div>
      <el-button type="primary" size="large" @click="openEdit(null)"><el-icon style="margin-right:4px"><Plus /></el-icon>新增区域</el-button>
    </div>

    <div class="card">
      <div v-loading="loading" class="rg-grid">
        <div class="rg-card" v-for="r in records" :key="r.id" :class="{ off: r.status === 0 }">
          <div class="rg-cover">
            <div class="rg-ico">{{ areaIcon(r.areaType) }}</div>
            <div class="rg-obs"><b>{{ r.obsCount }}</b><span>条观测</span></div>
            <el-tag v-if="r.status === 0" size="small" type="info" effect="dark" class="rg-off">已停用</el-tag>
          </div>
          <div class="rg-body">
            <div class="rg-title"><b>{{ r.name }}</b><span class="tag-soft">{{ r.areaType || '样区' }}</span></div>
            <div class="rg-meta muted small"><el-icon><Location /></el-icon>{{ r.centerLng?.toFixed?.(4) }}, {{ r.centerLat?.toFixed?.(4) }} · 半径 {{ r.radius }} m</div>
            <p class="rg-desc ellipsis-2">{{ r.description || '暂无区域说明' }}</p>
          </div>
          <div class="rg-foot">
            <span class="grow"></span>
            <el-button size="small" link type="primary" @click="openEdit(r)">编辑</el-button>
            <el-button size="small" link type="danger" @click="remove(r)">删除</el-button>
          </div>
        </div>
        <el-empty v-if="!loading && !records.length" description="暂无观测区域" style="grid-column: 1 / -1" />
      </div>
    </div>

    <el-dialog v-model="editVisible" :title="form.id ? '编辑区域' : '新增区域'" width="560px" :close-on-click-modal="false">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="区域名称" prop="name"><el-input v-model.trim="form.name" maxlength="30" placeholder="如：东湖湿地区" /></el-form-item>
        <el-form-item label="区域类型" prop="areaType">
          <el-select v-model="form.areaType" style="width:100%">
            <el-option v-for="t in types" :key="t" :label="t" :value="t" />
          </el-select>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="中心经度" prop="lng"><el-input-number v-model="form.lng" :precision="6" :step="0.0001" :min="-180" :max="180" controls-position="right" style="width:100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="中心纬度" prop="lat"><el-input-number v-model="form.lat" :precision="6" :step="0.0001" :min="-90" :max="90" controls-position="right" style="width:100%" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="覆盖半径" prop="radius"><el-input-number v-model="form.radius" :min="20" :max="5000" :step="10" controls-position="right" style="width:100%" /><span class="muted small" style="margin-left:8px">单位：米</span></el-form-item>
        <el-form-item label="区域说明"><el-input v-model="form.description" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="植被类型、常见物种、观察注意事项等" /></el-form-item>
        <el-form-item v-if="form.id" label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="停用" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { regionApi } from '@/api'

const loading = ref(false)
const saving = ref(false)
const records = ref([])
const editVisible = ref(false)
const formRef = ref()
const types = ['湿地', '林带', '草坪', '绿化带', '花园', '运动场', '其他']
const form = reactive(emptyForm())
const rules = {
  name: [{ required: true, message: '请输入区域名称', trigger: 'blur' }, { min: 2, max: 30, message: '长度 2~30 个字符', trigger: 'blur' }],
  areaType: [{ required: true, message: '请选择区域类型', trigger: 'change' }],
  lng: [{ required: true, message: '请输入中心经度', trigger: 'blur' }],
  lat: [{ required: true, message: '请输入中心纬度', trigger: 'blur' }]
}
function emptyForm() { return { id: null, name: '', areaType: '草坪', lng: 113.478, lat: 24.152, radius: 200, description: '', status: 1 } }
function areaIcon(t) { return { 湿地: '💧', 林带: '🌲', 草坪: '🌱', 绿化带: '🌿', 花园: '🌸', 运动场: '🏃', 其他: '📍' }[t] || '📍' }

async function load() {
  loading.value = true
  try { const r = await regionApi.list(); records.value = r.data || [] } catch (e) { /* ignore */ } finally { loading.value = false }
}
function openEdit(r) {
  Object.assign(form, emptyForm())
  if (r) Object.assign(form, { id: r.id, name: r.name, areaType: r.areaType, lng: Number(r.centerLng), lat: Number(r.centerLat), radius: r.radius, description: r.description || '', status: r.status })
  editVisible.value = true
}
async function save() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (form.id) { await regionApi.update(form.id, { ...form }); ElMessage.success('保存成功') }
    else { await regionApi.create({ ...form }); ElMessage.success('新增成功') }
    editVisible.value = false
    load()
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function remove(r) {
  await ElMessageBox.confirm(`确定删除区域「${r.name}」吗？若区域下已有观测记录将无法删除，可改为停用。`, '删除区域', { type: 'warning' })
  try { await regionApi.remove(r.id); ElMessage.success('已删除'); load() } catch (e) { /* ignore */ }
}
onMounted(load)
</script>

<style scoped>
.rg-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; min-height: 160px; }
.rg-card { border: 1px solid var(--ct-line); border-radius: 16px; overflow: hidden; background: #fff; display: flex; flex-direction: column; transition: all .18s; }
.rg-card:hover { box-shadow: 0 12px 26px rgba(20, 80, 60, .10); transform: translateY(-2px); }
.rg-card.off { opacity: .75; }
.rg-cover { height: 92px; background: linear-gradient(120deg, #1b6b50, #2c8c68); position: relative; display: flex; align-items: center; padding: 0 16px; }
.rg-ico { width: 48px; height: 48px; border-radius: 14px; background: rgba(255, 255, 255, .18); display: flex; align-items: center; justify-content: center; font-size: 24px; }
.rg-obs { position: absolute; right: 16px; bottom: 10px; color: #fff; text-align: right; }
.rg-obs b { font-size: 22px; display: block; line-height: 1.1; }
.rg-obs span { font-size: 11px; opacity: .85; }
.rg-off { position: absolute; left: 76px; top: 12px; }
.rg-body { padding: 12px 16px 6px; }
.rg-title { display: flex; align-items: center; gap: 8px; margin-bottom: 4px; }
.rg-title b { font-size: 15px; }
.rg-meta { display: flex; align-items: center; gap: 4px; margin-bottom: 6px; }
.rg-desc { margin: 0; font-size: 12.5px; color: var(--ct-ink-2); line-height: 1.65; min-height: 41px; }
.rg-foot { display: flex; padding: 4px 12px 8px; }
.rg-foot .grow { flex: 1; }
@media (max-width: 1300px) { .rg-grid { grid-template-columns: repeat(2, 1fr); } }
</style>
