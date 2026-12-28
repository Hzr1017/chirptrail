<template>
  <div class="page identify">
    <header class="hero-head id-head">
      <h1>AI 识物上报</h1>
      <p>拍下你遇见的生灵，本地图像模型会给出候选物种，专家审核通过后计入你的观测档案</p>
    </header>

    <section class="card up-card">
      <input ref="fileRef" type="file" accept="image/*" multiple hidden @change="onPick" />
      <div v-if="!images.length" class="up-empty" @click="pick">
        <div class="up-ico">📷</div>
        <b>拍照 / 从相册选择</b>
        <span>最多 3 张，单张不超过 5MB</span>
      </div>
      <template v-else>
        <div class="up-grid">
          <div class="up-item" v-for="(im, i) in images" :key="im.imageId">
            <img class="img" :src="im.url" alt="" />
            <span v-if="i === 0" class="up-main">主图</span>
            <span class="up-del" @click="removeImg(i)">×</span>
          </div>
          <div v-if="images.length < 3" class="up-add" @click="pick">＋</div>
        </div>
        <div class="up-actions">
          <button class="btn-mini" :disabled="recognizing || uploading" @click="runAi">
            {{ recognizing ? 'AI 识别中…' : '🔍 重新 AI 识别' }}
          </button>
          <span class="muted small">{{ uploading ? '图片上传中…' : '点击图片右上角可删除' }}</span>
        </div>
      </template>
    </section>

    <!-- AI 识别结果 -->
    <section class="card ai-card" v-if="candidates.length || aiTip">
      <div class="ai-head">
        <b>🤖 AI 识别候选</b>
        <span class="chip" :class="fallback ? 'gold' : ''">{{ fallback ? '规则兜底' : (aiModel || '本地模型') }}</span>
      </div>
      <p class="muted small ai-meta" v-if="aiTip">{{ aiTip }}</p>
      <div class="cand" v-for="(c, i) in candidates" :key="i" :class="{ on: proposedName === c.name && category === c.category }" @click="pickCand(c)">
        <div class="cand-ind">{{ i + 1 }}</div>
        <div class="grow">
          <div class="cand-top">
            <b>{{ c.name }}</b>
            <span class="chip" :class="c.confidence >= 0.6 ? '' : c.confidence >= 0.3 ? 'gold' : 'gray'">{{ srcCn(c.source) }}</span>
          </div>
          <div class="bar"><i :style="{ width: Math.max(6, Math.min(100, c.confidence * 100)) + '%', background: CATEGORY_COLORS[c.category] || '#2f9e6e' }"></i></div>
          <span class="muted small">{{ c.category }} · 置信度 {{ pct(c.confidence) }}</span>
        </div>
      </div>
      <p class="ai-warn">AI 结果仅供参考，请结合形态特征确认物种名称后再提交</p>
    </section>

    <!-- 观测信息表单 -->
    <section class="card form-card">
      <div class="f-label">物种名称 <i>*</i></div>
      <van-field v-model.trim="form.proposedName" placeholder="填写物种名称，或点击上方 AI 候选" clearable maxlength="30" />

      <div class="f-label">所属类群 <i>*</i></div>
      <div class="chips">
        <span v-for="c in CATEGORIES" :key="c" class="pick" :class="{ on: form.category === c }" :style="form.category === c ? { background: (CATEGORY_COLORS[c] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[c] || '#2f9e6e', borderColor: CATEGORY_COLORS[c] || '#2f9e6e' } : {}" @click="form.category = c">{{ c }}</span>
      </div>

      <div class="two-col">
        <div class="grow">
          <div class="f-label">观测区域 <i>*</i></div>
          <div class="pick-box" @click="showRegion = true">{{ regionName || '请选择区域' }} <span>›</span></div>
        </div>
        <div class="grow">
          <div class="f-label">观察时间 <i>*</i></div>
          <input v-model="observedLocal" type="datetime-local" class="native-input" />
        </div>
      </div>

      <div class="two-col">
        <div class="grow">
          <div class="f-label">数量</div>
          <van-stepper v-model="form.count" :min="1" :max="999" integer />
        </div>
        <div class="grow">
          <div class="f-label">天气</div>
          <div class="pick-box" @click="showWeather = true">{{ form.weather }} <span>›</span></div>
        </div>
      </div>

      <div class="f-label">生境</div>
      <div class="chips">
        <span v-for="h in HABITATS" :key="h" class="pick" :class="{ on: form.habitat === h }" @click="form.habitat = h">{{ h }}</span>
      </div>

      <div class="f-label" style="display:flex;align-items:center">
        <span style="flex:1">观测描述 <i>*</i></span>
        <button class="ai-btn" :disabled="polishing || form.description.trim().length < 4" @click="polish">{{ polishing ? '润色中…' : '✨ AI 润色' }}</button>
      </div>
      <van-field v-model="form.description" type="textarea" rows="3" maxlength="500" show-word-limit autosize placeholder="描述形态特征、行为、附近植物等，至少 5 个字" />
      <p class="muted small" v-if="polishTip" style="margin:6px 2px 0">{{ polishTip }}</p>

      <button class="btn-grad submit" :disabled="saving || uploading" @click="submit">{{ saving ? '提交中…' : '提交观测' }}</button>
      <p class="rules-line">《观察公约》：{{ config?.observeRules || '不采摘、不捕捉、不投喂、不打扰。' }}</p>
    </section>

    <!-- 区域选择 -->
    <van-popup v-model:show="showRegion" position="bottom" round>
      <van-picker title="选择观测区域" :columns="regionCols" @confirm="onRegion" @cancel="showRegion = false" />
    </van-popup>
    <!-- 天气选择 -->
    <van-popup v-model:show="showWeather" position="bottom" round>
      <van-picker title="选择天气" :columns="WEATHERS.map(w => ({ text: w, value: w }))" @confirm="(e) => { form.weather = e.selectedValues[0]; showWeather = false }" @cancel="showWeather = false" />
    </van-popup>

    <TabBar :active="1" />
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import http from '../api'
import { CATEGORIES, CATEGORY_COLORS, pct } from '../store'
import TabBar from '../components/TabBar.vue'

const HABITATS = ['草丛', '林缘', '湿地', '花坛', '树干', '灌丛', '水边', '草坪', '其他']
const WEATHERS = ['晴', '多云', '阴', '小雨', '雨后', '大风']
const router = useRouter()
const fileRef = ref()
const images = ref([])
const uploading = ref(false)
const recognizing = ref(false)
const polishing = ref(false)
const saving = ref(false)
const candidates = ref([])
const aiModel = ref('')
const aiTip = ref('')
const fallback = ref(false)
const polishTip = ref('')
const regions = ref([])
const config = ref(null)
const showRegion = ref(false)
const showWeather = ref(false)
const observedLocal = ref(toLocal(new Date()))

const form = reactive({ proposedName: '', category: '', regionId: null, count: 1, weather: '晴', habitat: '草丛', description: '' })

function toLocal(d) {
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`
}
function toServer(v) { return v && v.length >= 16 ? v.replace('T', ' ') + ':00' : '' }
const regionName = computed(() => regions.value.find((r) => r.id === form.regionId)?.name || '')
const regionCols = computed(() => regions.value.filter((r) => r.status === 1 || r.status === true).map((r) => ({ text: r.name, value: r.id })))
function onRegion(e) {
  const v = e.selectedValues[0]
  form.regionId = v
  showRegion.value = false
}
function pick() { fileRef.value?.click() }
function srcCn(s) { return { IMAGE: '图像模型', LLM: '大模型推荐', RULE: '规则兜底' }[s] || s || '模型' }

async function onPick(e) {
  const files = Array.from(e.target.files || [])
  e.target.value = ''
  if (!files.length) return
  uploading.value = true
  let added = false
  for (const f of files) {
    if (images.value.length >= 3) { showToast('最多上传 3 张照片'); break }
    if (f.size > 5 * 1024 * 1024) { showToast('单张图片不能超过 5MB'); continue }
    try {
      const fd = new FormData()
      fd.append('file', f)
      const r = await http.post('/api/file/upload', fd, { headers: { 'Content-Type': 'multipart/form-data' }, silent: true })
      images.value.push({ imageId: r.data.imageId, path: r.data.path, url: r.data.url })
      added = true
    } catch (err) { showToast(err?.msg || '图片上传失败') }
  }
  uploading.value = false
  if (added && images.value.length) runAi()
}
function removeImg(i) {
  images.value.splice(i, 1)
  if (!images.value.length) { candidates.value = []; aiTip.value = '' }
  else if (i === 0) runAi()
}

async function runAi() {
  if (!images.value.length || recognizing.value) return
  recognizing.value = true
  candidates.value = []
  aiTip.value = ''
  try {
    const r = await http.post('/api/ai/recognize', { imageUrl: images.value[0].path, hintCategory: form.category || '', hintText: form.description || '' }, { silent: true })
    const d = r.data || {}
    candidates.value = d.candidates || []
    aiModel.value = d.model || ''
    fallback.value = !!d.fallback
    aiTip.value = `${d.model || '模型'} · 耗时 ${d.costMs ?? 0} ms${d.topImageNet ? ' · ImageNet 首猜：' + d.topImageNet : ''}`
    if (candidates.value.length && !form.proposedName) pickCand(candidates.value[0])
  } catch (e) {
    aiTip.value = e?.msg || 'AI 识别暂不可用，可直接手动填写物种名称'
    fallback.value = true
  } finally { recognizing.value = false }
}
function pickCand(c) {
  form.proposedName = c.name
  if (c.category) form.category = c.category
}
async function polish() {
  if (!form.description.trim()) return
  polishing.value = true
  polishTip.value = ''
  try {
    const r = await http.post('/api/ai/polish', { text: form.description, category: form.category || '' }, { silent: true })
    const text = (r.data?.content || '').trim()
    if (text) { form.description = text.slice(0, 500); polishTip.value = r.data.fallback ? '大模型暂不可用，已使用规则润色' : `已由大模型润色（${r.data.costMs ?? 0} ms）` }
  } catch (e) { polishTip.value = e?.msg || '润色失败，请稍后再试' } finally { polishing.value = false }
}

async function submit() {
  if (!images.value.length) { showToast('请先上传至少 1 张观测照片'); return }
  if (!form.proposedName) { showToast('请填写物种名称'); return }
  if (!form.category) { showToast('请选择所属类群'); return }
  if (!form.regionId) { showToast('请选择观测区域'); return }
  if (!observedLocal.value) { showToast('请选择观察时间'); return }
  if (form.description.trim().length < 5) { showToast('观测描述至少 5 个字'); return }
  saving.value = true
  const payload = {
    proposedName: form.proposedName.trim(), category: form.category, regionId: form.regionId, count: form.count,
    observedAt: toServer(observedLocal.value), habitat: form.habitat, weather: form.weather, description: form.description.trim(),
    imageIds: images.value.map((i) => i.imageId),
    aiCandidates: candidates.value.slice(0, 3).map((c) => ({ speciesId: c.speciesId, name: c.name, confidence: c.confidence, source: c.source }))
  }
  try {
    await http.post('/api/observation', payload, { silent: true })
    showSuccessToast(import.meta.env.VITE_LOCAL === '1' ? '提交成功，已由本机专家自动审核通过' : '提交成功，等待专家审核')
    router.push('/my-obs')
  } catch (e) { showToast(e?.msg || '提交失败，请稍后再试') } finally { saving.value = false }
}

onMounted(async () => {
  http.get('/api/region/list', { silent: true }).then((r) => {
    regions.value = r.data || []
    if (!form.regionId && regions.value.length) {
      const first = regions.value.find((x) => x.status === 1 || x.status === true) || regions.value[0]
      form.regionId = first.id
    }
  }).catch(() => {})
  http.get('/api/public/config', { silent: true }).then((r) => { config.value = r.data }).catch(() => {})
})
</script>

<style scoped>
.id-head { padding-bottom: 46px; }
.id-head h1 { margin: 0; font-size: 22px; letter-spacing: 1px; position: relative; z-index: 1; }
.id-head p { margin: 6px 0 0; font-size: 12px; color: #bfe0d0; line-height: 1.6; position: relative; z-index: 1; }
.identify > .card { margin: 14px 14px 0; }
.up-card { margin-top: -30px !important; position: relative; z-index: 2; }
.up-empty { border: 1.5px dashed #b9d8c8; border-radius: 14px; padding: 24px 0 20px; text-align: center; display: flex; flex-direction: column; align-items: center; gap: 4px; background: #f6fbf8; }
.up-ico { font-size: 34px; }
.up-empty b { font-size: 14px; color: var(--g); }
.up-empty span { font-size: 11.5px; color: var(--ink3); }
.up-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 9px; }
.up-item { position: relative; padding-top: 100%; border-radius: 12px; overflow: hidden; background: #e9f1ec; }
.up-item .img { position: absolute; inset: 0; }
.up-main { position: absolute; left: 6px; bottom: 6px; font-size: 10.5px; background: rgba(15, 59, 45, .72); color: #fff; padding: 1px 6px; border-radius: 8px; }
.up-del { position: absolute; right: 4px; top: 4px; width: 20px; height: 20px; line-height: 18px; text-align: center; border-radius: 50%; background: rgba(0, 0, 0, .55); color: #fff; font-size: 14px; }
.up-add { padding-top: 100%; position: relative; border: 1.5px dashed #b9d8c8; border-radius: 12px; background: #f6fbf8; color: var(--g); font-size: 26px; }
.up-add::after { content: ''; position: absolute; inset: 0; display: flex; align-items: center; justify-content: center; }
.up-actions { display: flex; align-items: center; justify-content: space-between; margin-top: 10px; }
.btn-mini { height: 32px; padding: 0 14px; border-radius: 16px; border: 1px solid #bfe0d0; background: #fff; color: var(--g); font-size: 12.5px; font-weight: 700; }
.ai-card { background: linear-gradient(180deg, #f7fcf9, #fff); border: 1px solid #d9eee3; }
.ai-head { display: flex; align-items: center; justify-content: space-between; }
.ai-meta { margin: 6px 0 10px; }
.cand { display: flex; align-items: center; gap: 10px; padding: 10px; border-radius: 12px; border: 1px solid var(--line); margin-bottom: 8px; background: #fff; }
.cand.on { border-color: var(--g2); background: #f1faf5; }
.cand-ind { width: 24px; height: 24px; border-radius: 50%; background: var(--g-soft); color: var(--g); font-weight: 800; font-size: 12.5px; display: flex; align-items: center; justify-content: center; flex: none; }
.cand-top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 5px; }
.bar { height: 6px; border-radius: 4px; background: #edf3ef; overflow: hidden; margin-bottom: 4px; }
.bar i { display: block; height: 100%; border-radius: 4px; }
.ai-warn { margin: 2px 0 0; font-size: 11.5px; color: #b0731a; }
.form-card { padding-bottom: 18px; }
.f-label i { color: #d9534f; font-style: normal; }
.form-card :deep(.van-field) { padding: 10px 12px; background: #f7faf8; border-radius: 10px; margin-top: 2px; }
.chips { display: flex; flex-wrap: wrap; gap: 8px; }
.pick { padding: 6px 13px; border-radius: 18px; border: 1px solid var(--line); font-size: 12.5px; color: var(--ink2); background: #fff; }
.pick.on { border-color: var(--g2); background: var(--g-soft); color: var(--g); font-weight: 700; }
.two-col { display: flex; gap: 10px; }
.pick-box { height: 40px; border-radius: 10px; background: #f7faf8; display: flex; align-items: center; justify-content: space-between; padding: 0 12px; font-size: 13.5px; color: var(--ink); }
.pick-box span { color: var(--ink3); }
.native-input { width: 100%; height: 40px; border: none; border-radius: 10px; background: #f7faf8; padding: 0 10px; font-family: inherit; font-size: 13px; color: var(--ink); }
.ai-btn { height: 28px; padding: 0 12px; border-radius: 14px; border: none; background: linear-gradient(135deg, #e8a93a, #f4c95d); color: #3c2b00; font-size: 12px; font-weight: 700; }
.ai-btn:disabled { opacity: .5; }
.submit { margin-top: 20px; }
.rules-line { margin: 10px 0 0; text-align: center; font-size: 11px; color: var(--ink3); }
</style>
