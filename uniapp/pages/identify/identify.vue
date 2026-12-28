<template>
  <view class="page identify">
    <view class="hero-head id-head">
      <text class="id-title">AI 识物上报</text>
      <text class="id-sub">拍下你遇见的生灵，本地图像模型会给出候选物种，专家审核通过后计入你的观测档案</text>
    </view>

    <view class="card up-card">
      <view v-if="!images.length" class="up-empty" @click="pick">
        <text class="up-ico">📷</text>
        <text class="up-t">拍照 / 从相册选择</text>
        <text class="up-s">最多 3 张，单张不超过 5MB</text>
      </view>
      <template v-else>
        <view class="up-grid">
          <view class="up-item" v-for="(im, i) in images" :key="im.imageId">
            <image class="up-img" :src="showImg(im.url)" mode="aspectFill" />
            <text v-if="i === 0" class="up-main">主图</text>
            <text class="up-del" @click.stop="removeImg(i)">×</text>
          </view>
          <view v-if="images.length < 3" class="up-add" @click="pick"><text>＋</text></view>
        </view>
        <view class="up-actions">
          <view class="btn-mini" :class="{ disabled: recognizing || uploading }" @click="runAi">
            {{ recognizing ? 'AI 识别中…' : '🔍 重新 AI 识别' }}
          </view>
          <text class="muted small">{{ uploading ? '图片上传中…' : '点击图片右上角可删除' }}</text>
        </view>
      </template>
    </view>

    <!-- AI 识别结果 -->
    <view class="card ai-card" v-if="candidates.length || aiTip">
      <view class="ai-head">
        <text class="ai-title">🤖 AI 识别候选</text>
        <text class="chip" :class="fallback ? 'gold' : ''">{{ fallback ? '规则兜底' : (aiModel || '本地模型') }}</text>
      </view>
      <text class="muted small ai-meta" v-if="aiTip">{{ aiTip }}</text>
      <view class="cand" v-for="(c, i) in candidates" :key="i" :class="{ on: proposedName === c.name && category === c.category }" @click="pickCand(c)">
        <view class="cand-ind"><text>{{ i + 1 }}</text></view>
        <view class="grow">
          <view class="cand-top">
            <text class="cand-name">{{ c.name }}</text>
            <text class="chip" :class="c.confidence >= 0.6 ? '' : c.confidence >= 0.3 ? 'gold' : 'gray'">{{ srcCn(c.source) }}</text>
          </view>
          <view class="bar"><view class="bar-in" :style="{ width: Math.max(6, Math.min(100, c.confidence * 100)) + '%', background: CATEGORY_COLORS[c.category] || '#2f9e6e' }"></view></view>
          <text class="muted small">{{ c.category }} · 置信度 {{ pct(c.confidence) }}</text>
        </view>
      </view>
      <text class="ai-warn">AI 结果仅供参考，请结合形态特征确认物种名称后再提交</text>
    </view>

    <!-- 观测信息表单 -->
    <view class="card form-card">
      <view class="f-label">物种名称 <text class="req">*</text></view>
      <input class="field" v-model="proposedName" maxlength="30" placeholder="填写物种名称，或点击上方 AI 候选" placeholder-style="color:#9fb0a8" />

      <view class="f-label">所属类群 <text class="req">*</text></view>
      <view class="chips">
        <text v-for="c in CATEGORIES" :key="c" class="pick" :class="{ on: category === c }" :style="category === c ? { background: (CATEGORY_COLORS[c] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[c] || '#2f9e6e', borderColor: CATEGORY_COLORS[c] || '#2f9e6e' } : {}" @click="category = c">{{ c }}</text>
      </view>

      <view class="two-col">
        <view class="grow">
          <view class="f-label">观测区域 <text class="req">*</text></view>
          <picker mode="selector" :range="regions" range-key="name" :value="regionIdx" @change="onRegionPick">
            <view class="pick-box"><text>{{ regionName || '请选择区域' }}</text><text class="arr">›</text></view>
          </picker>
        </view>
        <view class="grow">
          <view class="f-label">观察日期 <text class="req">*</text></view>
          <picker mode="date" :value="observedDate" @change="onDatePick">
            <view class="pick-box"><text>{{ observedDate }}</text><text class="arr">›</text></view>
          </picker>
        </view>
      </view>

      <view class="two-col">
        <view class="grow">
          <view class="f-label">观察时间 <text class="req">*</text></view>
          <picker mode="time" :value="observedTime" @change="onTimePick">
            <view class="pick-box"><text>{{ observedTime }}</text><text class="arr">›</text></view>
          </picker>
        </view>
        <view class="grow">
          <view class="f-label">天气</view>
          <picker mode="selector" :range="WEATHERS" :value="weatherIdx" @change="onWeatherPick">
            <view class="pick-box"><text>{{ weather }}</text><text class="arr">›</text></view>
          </picker>
        </view>
      </view>

      <view class="f-label">数量</view>
      <view class="stepper">
        <view class="step-btn" @click="stepCount(-1)"><text>－</text></view>
        <input class="step-input" type="number" v-model="countText" @blur="onCountBlur" />
        <view class="step-btn" @click="stepCount(1)"><text>＋</text></view>
        <text class="muted small step-tip">只 / 株</text>
      </view>

      <view class="f-label">生境</view>
      <view class="chips">
        <text v-for="h in HABITATS" :key="h" class="pick" :class="{ on: habitat === h }" @click="habitat = h">{{ h }}</text>
      </view>

      <view class="f-label desc-label">
        <text>观测描述 <text class="req">*</text></text>
        <view class="ai-btn" :class="{ disabled: polishing || description.trim().length < 4 }" @click="polish">{{ polishing ? '润色中…' : '✨ AI 润色' }}</view>
      </view>
      <textarea class="field-area desc-area" v-model="description" maxlength="500" placeholder="描述形态特征、行为、附近植物等，至少 5 个字" placeholder-style="color:#9fb0a8" />
      <view class="desc-foot"><text class="muted small">{{ description.length }}/500</text></view>
      <text class="muted small polish-tip" v-if="polishTip">{{ polishTip }}</text>

      <view class="btn-grad submit" :class="{ disabled: saving || uploading }" @click="submit">{{ saving ? '提交中…' : '提交观测' }}</view>
      <text class="rules-line">《观察公约》：{{ (config && config.observeRules) || '不采摘、不捕捉、不投喂、不打扰。' }}</text>
    </view>

    <TabBar :active="1" />
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import http, { uploadImage } from '../../common/http'
import { CATEGORIES, CATEGORY_COLORS, pct } from '../../common/store'
import { isLocal } from '../../common/config'
import { toast } from '../../common/nav'
import TabBar from '../../components/TabBar.vue'

const HABITATS = ['草丛', '林缘', '湿地', '花坛', '树干', '灌丛', '水边', '草坪', '其他']
const WEATHERS = ['晴', '多云', '阴', '小雨', '雨后', '大风']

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

const proposedName = ref('')
const category = ref('')
const regionId = ref(null)
const countText = ref('1')
const weather = ref('晴')
const habitat = ref('草丛')
const description = ref('')

function pad(n) { return String(n).padStart(2, '0') }
const nowD = new Date()
const observedDate = ref(`${nowD.getFullYear()}-${pad(nowD.getMonth() + 1)}-${pad(nowD.getDate())}`)
const observedTime = ref(`${pad(nowD.getHours())}:${pad(nowD.getMinutes())}`)

const regionName = computed(() => (regions.value.find((r) => Number(r.id) === Number(regionId.value)) || {}).name || '')
const regionIdx = computed(() => { const i = regions.value.findIndex((r) => Number(r.id) === Number(regionId.value)); return i < 0 ? 0 : i })
const weatherIdx = computed(() => { const i = WEATHERS.indexOf(weather.value); return i < 0 ? 0 : i })
const local = isLocal()

function showImg(u) {
  if (!u) return ''
  const s = String(u)
  if (s.startsWith('data:') || /^https?:\/\//.test(s)) return s
  return s
}
function errMsg(e, dft) { return (e && e.msg) || dft }
function srcCn(s) { return { IMAGE: '图像模型', LLM: '大模型推荐', RULE: '规则兜底' }[s] || s || '模型' }

function onRegionPick(e) {
  const r = regions.value[Number(e.detail.value)]
  if (r) regionId.value = r.id
}
function onDatePick(e) { observedDate.value = e.detail.value }
function onTimePick(e) { observedTime.value = e.detail.value }
function onWeatherPick(e) { weather.value = WEATHERS[Number(e.detail.value)] || '晴' }
function stepCount(d) {
  let n = parseInt(countText.value, 10)
  if (!Number.isFinite(n)) n = 1
  n = Math.max(1, Math.min(999, n + d))
  countText.value = String(n)
}
function onCountBlur() {
  let n = parseInt(countText.value, 10)
  if (!Number.isFinite(n) || n < 1) n = 1
  if (n > 999) n = 999
  countText.value = String(n)
}

function pick() {
  if (uploading.value) return
  const remain = 3 - images.value.length
  if (remain <= 0) { toast('最多上传 3 张照片'); return }
  uni.chooseImage({
    count: remain,
    sizeType: ['compressed'],
    sourceType: ['album', 'camera'],
    success: async (res) => {
      const files = res.tempFiles || []
      if (!files.length) return
      uploading.value = true
      let added = false
      for (const f of files) {
        if (images.value.length >= 3) { toast('最多上传 3 张照片'); break }
        const size = f.size || 0
        if (size > 5 * 1024 * 1024) { toast('单张图片不能超过 5MB'); continue }
        try {
          const d = await uploadImage(f.path || f.tempFilePath)
          images.value.push({ imageId: d.imageId, path: d.path, url: d.url })
          added = true
        } catch (err) { toast(errMsg(err, '图片上传失败')) }
      }
      uploading.value = false
      if (added && images.value.length) runAi()
    }
  })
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
    const r = await http.post('/api/ai/recognize', { imageUrl: images.value[0].path, hintCategory: category.value || '', hintText: description.value || '' }, { silent: true, timeout: 180000 })
    const d = r.data || {}
    candidates.value = d.candidates || []
    aiModel.value = d.model || ''
    fallback.value = !!d.fallback
    aiTip.value = `${d.model || '模型'} · 耗时 ${d.costMs ?? 0} ms${d.topImageNet ? ' · ImageNet 首猜：' + d.topImageNet : ''}`
    if (candidates.value.length && !proposedName.value) pickCand(candidates.value[0])
  } catch (e) {
    aiTip.value = errMsg(e, 'AI 识别暂不可用，可直接手动填写物种名称')
    fallback.value = true
  } finally { recognizing.value = false }
}
function pickCand(c) {
  proposedName.value = c.name
  if (c.category) category.value = c.category
}
async function polish() {
  if (!description.value.trim() || polishing.value) return
  polishing.value = true
  polishTip.value = ''
  try {
    const r = await http.post('/api/ai/polish', { text: description.value, category: category.value || '' }, { silent: true, timeout: 180000 })
    const text = ((r.data && r.data.content) || '').trim()
    if (text) {
      description.value = text.slice(0, 500)
      polishTip.value = r.data.fallback ? '大模型暂不可用，已使用规则润色' : `已由大模型润色（${r.data.costMs ?? 0} ms）`
    }
  } catch (e) { polishTip.value = errMsg(e, '润色失败，请稍后再试') } finally { polishing.value = false }
}

async function submit() {
  if (saving.value) return
  if (!images.value.length) { toast('请先上传至少 1 张观测照片'); return }
  if (!proposedName.value.trim()) { toast('请填写物种名称'); return }
  if (!category.value) { toast('请选择所属类群'); return }
  if (!regionId.value) { toast('请选择观测区域'); return }
  if (!observedDate.value || !observedTime.value) { toast('请选择观察时间'); return }
  if (description.value.trim().length < 5) { toast('观测描述至少 5 个字'); return }
  saving.value = true
  const n = Math.max(1, parseInt(countText.value, 10) || 1)
  const payload = {
    proposedName: proposedName.value.trim(),
    category: category.value,
    regionId: regionId.value,
    count: n,
    observedAt: `${observedDate.value} ${observedTime.value}:00`,
    habitat: habitat.value,
    weather: weather.value,
    description: description.value.trim(),
    imageIds: images.value.map((i) => i.imageId),
    aiCandidates: candidates.value.slice(0, 3).map((c) => ({ speciesId: c.speciesId, name: c.name, confidence: c.confidence, source: c.source }))
  }
  try {
    await http.post('/api/observation', payload, { silent: true })
    toast(local ? '提交成功，已由本机专家自动审核通过' : '提交成功，等待专家审核')
    setTimeout(() => { uni.redirectTo({ url: '/pages/my-obs/my-obs' }) }, 700)
  } catch (e) { toast(errMsg(e, '提交失败，请稍后再试')) } finally { saving.value = false }
}

onLoad(() => {
  if (!uni.getStorageSync('ct_m_token')) { uni.reLaunch({ url: '/pages/login/login' }); return }
  http.get('/api/region/list', { silent: true }).then((r) => {
    regions.value = r.data || []
    if (!regionId.value && regions.value.length) {
      const first = regions.value.find((x) => x.status === 1 || x.status === true) || regions.value[0]
      regionId.value = first.id
    }
  }).catch(() => {})
  http.get('/api/public/config', { silent: true }).then((r) => { config.value = r.data }).catch(() => {})
})
</script>

<style scoped>
.id-head { padding-bottom: 46px; }
.id-title { display: block; font-size: 22px; font-weight: 700; letter-spacing: 1px; position: relative; z-index: 1; }
.id-sub { display: block; margin-top: 6px; font-size: 12px; color: #bfe0d0; line-height: 1.6; position: relative; z-index: 1; }
.identify > .card { margin: 14px 14px 0; }
.up-card { margin-top: -30px !important; position: relative; z-index: 2; }
.up-empty { border: 1.5px dashed #b9d8c8; border-radius: 14px; padding: 24px 0 20px; display: flex; flex-direction: column; align-items: center; gap: 4px; background: #f6fbf8; }
.up-ico { font-size: 34px; }
.up-t { font-size: 14px; color: var(--g); font-weight: 700; }
.up-s { font-size: 11.5px; color: var(--ink3); }
.up-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 9px; }
.up-item { position: relative; height: 0; padding-top: 100%; border-radius: 12px; overflow: hidden; background: #e9f1ec; }
.up-img { position: absolute; left: 0; top: 0; width: 100%; height: 100%; }
.up-main { position: absolute; left: 6px; bottom: 6px; font-size: 10.5px; background: rgba(15, 59, 45, .72); color: #fff; padding: 1px 6px; border-radius: 8px; }
.up-del { position: absolute; right: 4px; top: 4px; width: 22px; height: 22px; line-height: 20px; text-align: center; border-radius: 50%; background: rgba(0, 0, 0, .55); color: #fff; font-size: 15px; }
.up-add { height: 0; padding-top: 100%; position: relative; border: 1.5px dashed #b9d8c8; border-radius: 12px; background: #f6fbf8; color: var(--g); }
.up-add text { position: absolute; left: 0; right: 0; top: 50%; transform: translateY(-50%); text-align: center; font-size: 28px; }
.up-actions { display: flex; align-items: center; justify-content: space-between; margin-top: 10px; }
.btn-mini { height: 32px; padding: 0 14px; border-radius: 16px; border: 1px solid #bfe0d0; background: #fff; color: var(--g); font-size: 12.5px; font-weight: 700; display: flex; align-items: center; }
.btn-mini.disabled { opacity: .5; }
.ai-card { background: linear-gradient(180deg, #f7fcf9, #fff); border: 1px solid #d9eee3; }
.ai-head { display: flex; align-items: center; justify-content: space-between; }
.ai-title { font-weight: 700; font-size: 14px; }
.ai-meta { display: block; margin: 6px 0 10px; }
.cand { display: flex; align-items: center; gap: 10px; padding: 10px; border-radius: 12px; border: 1px solid var(--line); margin-bottom: 8px; background: #fff; }
.cand.on { border-color: var(--g2); background: #f1faf5; }
.cand-ind { width: 24px; height: 24px; border-radius: 50%; background: var(--g-soft); color: var(--g); font-weight: 800; font-size: 12.5px; display: flex; align-items: center; justify-content: center; flex: none; }
.cand-top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 5px; }
.cand-name { font-weight: 700; font-size: 14px; }
.bar { height: 6px; border-radius: 4px; background: #edf3ef; overflow: hidden; margin-bottom: 4px; }
.bar-in { height: 100%; border-radius: 4px; }
.ai-warn { display: block; margin-top: 4px; font-size: 11.5px; color: #b0731a; }
.form-card { padding-bottom: 18px; }
.two-col { display: flex; gap: 10px; }
.desc-label { display: flex; align-items: center; justify-content: space-between; }
.ai-btn { height: 28px; padding: 0 12px; border-radius: 14px; background: linear-gradient(135deg, #e8a93a, #f4c95d); color: #3c2b00; font-size: 12px; font-weight: 700; display: flex; align-items: center; }
.ai-btn.disabled { opacity: .5; }
.stepper { display: flex; align-items: center; gap: 8px; }
.step-btn { width: 34px; height: 34px; border-radius: 10px; background: #f1f6f3; display: flex; align-items: center; justify-content: center; font-size: 18px; color: var(--g); font-weight: 700; }
.step-input { width: 64px; height: 34px; border-radius: 10px; background: #f7faf8; text-align: center; font-size: 14px; color: var(--ink); }
.step-tip { margin-left: 4px; }
.desc-area { width: 100%; height: 88px; }
.desc-foot { display: flex; justify-content: flex-end; margin-top: 4px; }
.polish-tip { display: block; margin: 6px 2px 0; }
.submit { margin-top: 20px; }
.rules-line { display: block; margin-top: 10px; text-align: center; font-size: 11px; color: var(--ink3); }
</style>
