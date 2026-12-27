<template>
  <el-dialog :model-value="visible" :title="record ? '修改观测记录' : '提交观测记录'" width="760px" top="4vh" :close-on-click-modal="false" @update:model-value="onVisible" @closed="reset">
    <div class="obs-form">
      <!-- 第一步：上传图片 + AI 识别 -->
      <div class="step">
        <div class="step-head"><span class="step-no">1</span><b>上传观测照片</b><span class="muted small">1~3 张，JPG/PNG/WEBP，单张不超过 5MB</span></div>
        <div class="up-row">
          <div v-for="(im, i) in images" :key="im.url" class="up-item">
            <img :src="imgUrl(im.url.startsWith('/api') ? im.thumb || im.url : im.url)" alt="" />
            <span class="up-del" @click="images.splice(i, 1)">×</span>
            <span class="up-badge">{{ i === 0 ? '封面' : '图 ' + (i + 1) }}</span>
          </div>
          <div v-if="images.length < 3" class="up-add" @click="chooseFile">
            <el-icon :size="22"><Plus /></el-icon><span>{{ uploading ? '上传中…' : '添加照片' }}</span>
          </div>
        </div>
        <input ref="fileInput" type="file" accept="image/jpeg,image/png,image/webp" multiple hidden @change="onFiles" />

        <div class="ai-box">
          <div class="ai-line">
            <el-button type="primary" plain size="small" :loading="recognizing" :disabled="!images.length" @click="runAi">
              <el-icon style="margin-right:4px"><MagicStick /></el-icon>AI 识别图中物种
            </el-button>
            <span class="muted small">{{ aiTip || '识别结果仅作候选参考，最终由人工确认并经专家审核' }}</span>
          </div>
          <div v-if="candidates.length" class="cand-list">
            <div v-for="(c, i) in candidates" :key="i" class="cand" :class="{ active: form.proposedName === c.name, low: (c.confidence || 0) < confLow }" @click="pickCandidate(c)">
              <div class="cand-top"><b>{{ c.name }}</b><span class="cand-conf">{{ pct(c.confidence) }}</span></div>
              <div class="muted small">{{ c.category }} · {{ c.family || '—' }} · {{ sourceText(c.source) }}</div>
              <el-progress :percentage="Math.round((c.confidence || 0) * 100)" :show-text="false" :stroke-width="4" :color="(c.confidence || 0) >= confHigh ? '#2f9e6e' : (c.confidence || 0) >= confLow ? '#e8a93a' : '#d9534f'" />
            </div>
          </div>
          <div v-if="aiFallback" class="ai-fallback">图像模型未命中或置信度偏低，已切换为「大模型文本推荐 / 规则兜底」，请结合图鉴仔细核对。</div>
        </div>
      </div>

      <!-- 第二步：填写观测信息 -->
      <div class="step">
        <div class="step-head"><span class="step-no">2</span><b>填写观测信息</b><span class="muted small">带 * 为必填项</span></div>
        <el-form ref="formRef" :model="form" :rules="rules" label-width="86px" size="default">
          <el-row :gutter="14">
            <el-col :span="12">
              <el-form-item label="物种名称" prop="proposedName">
                <el-autocomplete v-model="form.proposedName" :fetch-suggestions="suggest" placeholder="输入物种名，或从 AI 候选中选择" style="width:100%" clearable @select="onSelectName">
                  <template #default="{ item }">
                    <div class="sug"><b>{{ item.nameCn }}</b><span class="muted small">{{ item.category }} · {{ item.nameLatin }}</span></div>
                  </template>
                </el-autocomplete>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="所属类群" prop="category">
                <el-select v-model="form.category" placeholder="请选择类群" style="width:100%">
                  <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="观测区域" prop="regionId">
                <el-select v-model="form.regionId" placeholder="请选择校园观测区域" style="width:100%">
                  <el-option v-for="r in regions" :key="r.id" :label="r.name" :value="r.id" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="观测时间" prop="observedAt">
                <el-date-picker v-model="form.observedAt" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" placeholder="选择观测时间" style="width:100%" :disabled-date="(d) => d.getTime() > Date.now()" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="数量" prop="count"><el-input-number v-model="form.count" :min="1" :max="999" controls-position="right" style="width:100%" /></el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="生境" prop="habitat" label-width="60px">
                <el-select v-model="form.habitat" placeholder="生境" style="width:100%">
                  <el-option v-for="h in HABITATS" :key="h" :label="h" :value="h" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="天气" prop="weather" label-width="60px">
                <el-select v-model="form.weather" placeholder="天气" style="width:100%">
                  <el-option v-for="w in WEATHERS" :key="w" :label="w" :value="w" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="24">
              <el-form-item label="观测描述" prop="description">
                <el-input v-model="form.description" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="描述形态特征、行为、数量、生境等，越详细越有助于专家审核" />
                <div class="polish-row">
                  <el-button size="small" text type="primary" :loading="polishing" :disabled="form.description.length < 4" @click="polish"><el-icon style="margin-right:3px"><MagicStick /></el-icon>AI 润色描述</el-button>
                  <span v-if="polishTip" class="muted small">{{ polishTip }}</span>
                </div>
              </el-form-item>
            </el-col>
          </el-row>
        </el-form>
      </div>
    </div>
    <template #footer>
      <span class="muted small foot-tip">提交后进入待审核队列，审核通过可获得积分奖励</span>
      <el-button @click="onVisible(false)">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">{{ record ? '保存并重新提交' : '提交观测' }}</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { aiApi, fileApi, obsApi, regionApi, speciesApi, publicApi } from '@/api'
import { imgUrl, pct, CATEGORIES } from '@/utils/format'

const props = defineProps({
  visible: { type: Boolean, default: false },
  record: { type: Object, default: null }
})
const emit = defineEmits(['update:visible', 'submitted'])

const HABITATS = ['草丛', '林缘', '湿地', '花坛', '树干', '灌丛', '水边', '草坪', '腐木', '其他']
const WEATHERS = ['晴', '多云', '阴', '小雨', '雨后', '大风']
const fileInput = ref()
const formRef = ref()
const uploading = ref(false)
const recognizing = ref(false)
const polishing = ref(false)
const saving = ref(false)
const aiTip = ref('')
const polishTip = ref('')
const aiFallback = ref(false)
const confHigh = ref(0.6)
const confLow = ref(0.3)
const images = ref([])
const candidates = ref([])
const regions = ref([])
const speciesOptions = ref([])
const form = reactive(emptyForm())

function emptyForm() {
  const d = new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 19).replace('T', ' ')
  return { proposedName: '', category: '', regionId: null, count: 1, observedAt: d, habitat: '草丛', weather: '晴', description: '', lng: null, lat: null, imageIds: [], aiCandidates: [] }
}
const rules = {
  proposedName: [{ required: true, message: '请填写或选择物种名称', trigger: 'blur' }],
  category: [{ required: true, message: '请选择所属类群', trigger: 'change' }],
  regionId: [{ required: true, message: '请选择观测区域', trigger: 'change' }],
  observedAt: [{ required: true, message: '请选择观测时间', trigger: 'change' }],
  description: [{ required: true, min: 5, message: '请至少输入 5 个字的观测描述', trigger: 'blur' }]
}

function onVisible(v) { emit('update:visible', v) }

function chooseFile() { if (!uploading.value) fileInput.value?.click() }
async function onFiles(e) {
  const files = Array.from(e.target.files || [])
  e.target.value = ''
  if (!files.length) return
  uploading.value = true
  for (const f of files) {
    if (images.value.length >= 3) { ElMessage.warning('每条观测最多上传 3 张图片'); break }
    if (f.size > 5 * 1024 * 1024) { ElMessage.warning(`${f.name} 超过 5MB，已跳过`); continue }
    try {
      const r = await fileApi.upload(f)
      images.value.push({ imageId: r.data.imageId, url: r.data.url.replace('/api/file/view?path=', '/'), path: r.data.path })
    } catch (err) { /* 拦截器已提示 */ }
  }
  uploading.value = false
}

async function runAi() {
  if (!images.value.length) return
  recognizing.value = true
  try {
    const r = await aiApi.recognizeUrl({ imageUrl: images.value[0].path, hintCategory: form.category || '', hintText: form.description || '' })
    candidates.value = r.data.candidates || []
    aiFallback.value = !!r.data.fallback
    aiTip.value = r.data.tip || `模型 ${r.data.model} · 耗时 ${r.data.costMs} ms${r.data.topImageNet ? ' · ImageNet 首猜：' + r.data.topImageNet : ''}`
    if (candidates.value.length) pickCandidate(candidates.value[0])
  } catch (e) { /* 拦截器已提示 */ } finally { recognizing.value = false }
}

function pickCandidate(c) {
  form.proposedName = c.name
  form.category = c.category || form.category
}

async function polish() {
  polishing.value = true
  polishTip.value = ''
  try {
    const r = await aiApi.polish(form.description, form.category)
    const text = r.data?.content || r.data?.text || r.data?.polished || ''
    if (text) { form.description = text.trim().slice(0, 500); polishTip.value = r.data.fallback ? '大模型暂不可用，已使用规则润色' : `已由大模型润色（${r.data.costMs} ms）` }
  } catch (e) { /* ignore */ } finally { polishing.value = false }
}

async function suggest(q, cb) {
  if (!speciesOptions.value.length) {
    try { const r = await speciesApi.list(''); speciesOptions.value = r.data || [] } catch (e) { speciesOptions.value = [] }
  }
  const k = (q || '').trim().toLowerCase()
  const list = speciesOptions.value.filter((s) => !k || s.nameCn.includes(k) || (s.aliases || '').includes(k) || (s.nameLatin || '').toLowerCase().includes(k))
  cb(list.slice(0, 10).map((s) => ({ value: s.nameCn, ...s })))
}
function onSelectName(item) { form.proposedName = item.nameCn; form.category = item.category }

function sourceText(s) { return { IMAGE: '图像模型', LLM: '大模型推荐', RULE: '规则兜底' }[s] || s }

async function submit() {
  if (!images.value.length) { ElMessage.warning('请至少上传 1 张观测照片'); return }
  await formRef.value.validate()
  saving.value = true
  const payload = {
    proposedName: form.proposedName.trim(), category: form.category, regionId: form.regionId, count: form.count,
    observedAt: form.observedAt, habitat: form.habitat, weather: form.weather, description: form.description.trim(),
    lng: form.lng, lat: form.lat, imageIds: images.value.map((i) => i.imageId),
    aiCandidates: candidates.value.slice(0, 3).map((c) => ({ speciesId: c.speciesId, name: c.name, confidence: c.confidence, source: c.source }))
  }
  try {
    if (props.record) await obsApi.update(props.record.id, payload)
    else await obsApi.submit(payload)
    ElMessage.success(props.record ? '已修改并重新提交审核' : '观测已提交，等待专家审核')
    emit('submitted')
    emit('update:visible', false)
  } catch (e) { /* 拦截器已提示 */ } finally { saving.value = false }
}

function reset() {
  Object.assign(form, emptyForm())
  images.value = []
  candidates.value = []
  aiTip.value = ''
  polishTip.value = ''
  aiFallback.value = false
}

watch(() => props.visible, async (v) => {
  if (!v) return
  reset()
  try {
    const [rg, cfg] = await Promise.all([regionApi.list(), publicApi.config()])
    regions.value = rg.data || []
    confHigh.value = cfg.data.confidenceHigh ?? 0.6
    confLow.value = cfg.data.confidenceLow ?? 0.3
    if (!form.regionId && regions.value.length) form.regionId = regions.value[0].id
  } catch (e) { /* ignore */ }
  if (props.record) {
    const r = props.record
    Object.assign(form, {
      proposedName: r.proposedName || '', category: r.category || '', regionId: r.regionId, count: r.count || 1,
      observedAt: r.observedAt || form.observedAt, habitat: r.habitat || '草丛', weather: r.weather || '晴', description: r.description || '', lng: r.lng, lat: r.lat
    })
    try {
      const d = await obsApi.detail(r.id)
      images.value = (d.data.images || []).map((im) => ({ imageId: im.id, url: imgUrl(im.url), path: im.url }))
    } catch (e) { /* ignore */ }
  }
})
</script>

<style scoped>
.obs-form { display: flex; flex-direction: column; gap: 18px; }
.step-head { display: flex; align-items: center; gap: 8px; margin-bottom: 10px; }
.step-no { width: 22px; height: 22px; border-radius: 50%; background: var(--ct-green); color: #fff; font-size: 12px; display: inline-flex; align-items: center; justify-content: center; font-weight: 700; }
.up-row { display: flex; gap: 10px; flex-wrap: wrap; }
.up-item { position: relative; width: 112px; height: 112px; border-radius: 12px; overflow: hidden; border: 1px solid var(--ct-line); }
.up-item img { width: 100%; height: 100%; object-fit: cover; display: block; }
.up-del { position: absolute; right: 4px; top: 4px; width: 20px; height: 20px; line-height: 18px; text-align: center; border-radius: 50%; background: rgba(0, 0, 0, .55); color: #fff; cursor: pointer; font-size: 14px; }
.up-badge { position: absolute; left: 0; bottom: 0; right: 0; background: rgba(0, 0, 0, .45); color: #fff; font-size: 11px; text-align: center; line-height: 18px; }
.up-add { width: 112px; height: 112px; border-radius: 12px; border: 1.5px dashed #b9d3c6; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px; color: #4b8d72; cursor: pointer; background: var(--ct-green-soft); font-size: 12px; }
.up-add:hover { border-color: var(--ct-green); background: #eaf5ef; }
.ai-box { margin-top: 12px; background: var(--ct-green-soft); border-radius: 12px; padding: 12px; }
.ai-line { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.cand-list { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; margin-top: 10px; }
.cand { background: #fff; border-radius: 10px; padding: 10px; border: 1.5px solid transparent; cursor: pointer; transition: all .15s; }
.cand:hover { border-color: #9fd3bd; }
.cand.active { border-color: var(--ct-green); box-shadow: 0 4px 12px rgba(31, 122, 90, .12); }
.cand-top { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 2px; }
.cand-conf { font-weight: 700; color: var(--ct-green); }
.cand.low .cand-conf { color: #d9534f; }
.ai-fallback { margin-top: 8px; font-size: 12px; color: #a06a12; background: #fdf3e1; border-radius: 8px; padding: 6px 10px; }
.sug { display: flex; justify-content: space-between; gap: 10px; }
.polish-row { display: flex; align-items: center; gap: 8px; margin-top: 2px; }
.foot-tip { float: left; line-height: 32px; }
</style>
