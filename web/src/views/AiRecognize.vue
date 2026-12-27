<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>AI 物种识别</h2>
        <p>上传一张照片，本地图像分类模型给出 Top-3 候选物种，置信度不足时自动调用大模型补充近缘物种或按描述推荐</p>
      </div>
      <el-button @click="router.push('/mine')"><el-icon style="margin-right:4px"><Notebook /></el-icon>去提交观测</el-button>
    </div>

    <div class="rec-grid">
      <!-- 左：上传与参数 -->
      <div class="card">
        <div class="card-title"><h3>上传图片</h3><span class="sub">JPG / PNG / WEBP，不超过 5MB</span></div>
        <div class="drop" :class="{ over: dragOver, has: preview }" @click="choose" @dragover.prevent="dragOver = true" @dragleave.prevent="dragOver = false" @drop.prevent="onDrop">
          <template v-if="preview">
            <img :src="preview" alt="预览" />
            <div class="drop-mask"><span>点击更换图片</span></div>
          </template>
          <template v-else>
            <div class="drop-ico">📷</div>
            <b>点击选择，或将图片拖到此处</b>
            <span class="muted small">建议主体清晰、占画面比例较大，识别效果更好</span>
          </template>
        </div>
        <input ref="fileInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onPick" />

        <el-form label-position="top" class="hint-form">
          <el-row :gutter="12">
            <el-col :span="10">
              <el-form-item label="类群提示（可选）">
                <el-select v-model="hintCategory" placeholder="不确定可不选" clearable style="width:100%">
                  <el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="14">
              <el-form-item label="描述提示（可选，图像未命中时供大模型参考）">
                <el-input v-model="hintText" placeholder="如：白色翅膀，飞行缓慢，停在菜叶上" clearable />
              </el-form-item>
            </el-col>
          </el-row>
        </el-form>
        <el-button type="primary" size="large" class="go-btn" :loading="loading" :disabled="!file" @click="recognize">
          <el-icon style="margin-right:6px"><MagicStick /></el-icon>{{ loading ? '正在识别…' : '开始识别' }}
        </el-button>

        <div class="pipeline">
          <div class="pl"><span>1</span><b>图像预处理</b><i>短边缩放 256 → 中心裁剪 224 → 标准化</i></div>
          <div class="pl"><span>2</span><b>MobileNetV2 推理</b><i>ONNX Runtime 本地执行，输出 1000 类概率</i></div>
          <div class="pl"><span>3</span><b>物种映射</b><i>ImageNet 索引 → 图鉴物种，Top-3 候选</i></div>
          <div class="pl"><span>4</span><b>大模型补充 / 兜底</b><i>未命中时由文本线索推荐或规则兜底</i></div>
        </div>
      </div>

      <!-- 右：结果 -->
      <div class="card result-card">
        <div class="card-title">
          <h3>识别结果</h3>
          <span v-if="res" class="sub">{{ res.model }} · {{ res.costMs }} ms</span>
        </div>

        <div v-if="!res && !loading" class="res-empty">
          <div class="res-empty-ico">🔍</div>
          <p>上传图片并点击「开始识别」，结果会显示在这里</p>
          <p class="muted small">AI 结果仅作为候选参考，提交观测后仍需专家审核确认</p>
        </div>
        <div v-if="loading" class="res-loading">
          <el-icon class="is-loading" :size="34"><Loading /></el-icon>
          <p>模型正在推理，请稍候…</p>
        </div>

        <template v-if="res && !loading">
          <div v-if="res.tip" class="res-tip" :class="{ warn: res.fallback }">
            <el-icon><InfoFilled /></el-icon><span>{{ res.tip }}</span>
          </div>
          <div class="cand-cards">
            <div v-for="(c, i) in res.candidates" :key="i" class="cand-card" :class="{ top: i === 0 }">
              <div class="cc-rank">{{ i + 1 }}</div>
              <div class="cc-body">
                <div class="cc-name">
                  <b>{{ c.name }}</b><i>{{ c.nameLatin }}</i>
                  <span class="cc-src" :class="c.source">{{ srcText(c.source) }}</span>
                </div>
                <div class="muted small">{{ c.category }} · {{ c.family || '科属待补充' }}</div>
                <div class="cc-bar">
                  <div class="cc-bar-in" :style="{ width: Math.max(4, (c.confidence || 0) * 100) + '%', background: barColor(c.confidence) }"></div>
                </div>
              </div>
              <div class="cc-conf" :style="{ color: barColor(c.confidence) }">{{ pct(c.confidence) }}</div>
            </div>
          </div>
          <el-empty v-if="!res.candidates?.length" description="没有匹配到图鉴中的物种，请手动选择" :image-size="70" />

          <div class="res-extra">
            <span class="muted small">图像模型原始首猜（ImageNet）：<b>{{ res.topImageNet || '—' }}</b></span>
            <span class="muted small">置信度等级：≥{{ pct(confHigh, 0) }} 较可信 · {{ pct(confLow, 0) }}~{{ pct(confHigh, 0) }} 需核对 · &lt;{{ pct(confLow, 0) }} 建议人工确认</span>
          </div>

          <div class="res-actions">
            <el-button type="primary" @click="askAi">就这个结果继续问 AI</el-button>
            <el-button @click="recognize">重新识别</el-button>
            <el-button text type="primary" @click="router.push('/mine')">去提交观测 →</el-button>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { aiApi, publicApi } from '@/api'
import { pct, CATEGORIES } from '@/utils/format'

const router = useRouter()
const fileInput = ref()
const file = ref(null)
const preview = ref('')
const dragOver = ref(false)
const loading = ref(false)
const res = ref(null)
const hintCategory = ref('')
const hintText = ref('')
const confHigh = ref(0.6)
const confLow = ref(0.3)

function srcText(s) { return { IMAGE: '图像模型', LLM: '大模型', RULE: '规则兜底' }[s] || s }
function barColor(c) { return c >= confHigh.value ? '#2f9e6a' : c >= confLow.value ? '#e8a93a' : '#d9534f' }

function choose() { fileInput.value?.click() }
function accept(f) {
  if (!f) return
  if (!/image\/(jpeg|png|webp)/.test(f.type)) { ElMessage.warning('仅支持 JPG / PNG / WEBP 图片'); return }
  if (f.size > 5 * 1024 * 1024) { ElMessage.warning('图片不能超过 5MB'); return }
  file.value = f
  res.value = null
  if (preview.value) URL.revokeObjectURL(preview.value)
  preview.value = URL.createObjectURL(f)
}
function onPick(e) { accept(e.target.files?.[0]); e.target.value = '' }
function onDrop(e) { dragOver.value = false; accept(e.dataTransfer?.files?.[0]) }

async function recognize() {
  if (!file.value) { ElMessage.warning('请先选择图片'); return }
  loading.value = true
  res.value = null
  try {
    const r = await aiApi.recognizeFile(file.value, { hintCategory: hintCategory.value, hintText: hintText.value })
    res.value = r.data
  } catch (e) { /* 拦截器已提示 */ } finally { loading.value = false }
}

function askAi() {
  if (!res.value?.candidates?.length) return
  const c = res.value.candidates[0]
  router.push({ path: '/chat', query: { q: `我在校园里拍到一张照片，AI 识别最可能是${c.name}（${c.category}），它有哪些识别特征？和哪些物种容易混淆？`, scene: 'SPECIES' } })
}

onMounted(async () => {
  try {
    const cfg = await publicApi.config()
    confHigh.value = cfg.data.confidenceHigh ?? 0.6
    confLow.value = cfg.data.confidenceLow ?? 0.3
  } catch (e) { /* ignore */ }
})
</script>

<style scoped>
.rec-grid { display: grid; grid-template-columns: 1fr 1.1fr; gap: 16px; align-items: start; }
.drop { position: relative; height: 300px; border-radius: 16px; border: 2px dashed #b9d3c6; background: var(--ct-green-soft); display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; cursor: pointer; overflow: hidden; transition: all .15s; }
.drop:hover, .drop.over { border-color: var(--ct-green); background: #eaf5ef; }
.drop.has { border-style: solid; border-color: var(--ct-line); background: #0d1f18; }
.drop img { width: 100%; height: 100%; object-fit: contain; }
.drop-mask { position: absolute; inset: auto 0 0 0; background: rgba(0, 0, 0, .45); color: #fff; text-align: center; font-size: 12px; padding: 6px; opacity: 0; transition: opacity .15s; }
.drop:hover .drop-mask { opacity: 1; }
.drop-ico { font-size: 46px; }
.hint-form { margin-top: 16px; }
.hint-form :deep(.el-form-item) { margin-bottom: 8px; }
.go-btn { width: 100%; height: 44px; font-size: 15px; font-weight: 700; margin-top: 4px; }

.pipeline { margin-top: 20px; display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.pl { background: #fafcfb; border: 1px solid var(--ct-line); border-radius: 12px; padding: 10px 12px; display: flex; flex-direction: column; gap: 2px; position: relative; padding-left: 38px; }
.pl span { position: absolute; left: 10px; top: 10px; width: 20px; height: 20px; border-radius: 50%; background: var(--ct-green); color: #fff; font-size: 11px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.pl b { font-size: 12.5px; }
.pl i { font-style: normal; font-size: 11.5px; color: var(--ct-ink-3); line-height: 1.5; }

.result-card { min-height: 560px; }
.res-empty, .res-loading { display: flex; flex-direction: column; align-items: center; justify-content: center; height: 440px; color: var(--ct-ink-3); gap: 8px; text-align: center; }
.res-empty-ico { font-size: 54px; opacity: .8; }
.res-empty p { margin: 0; }
.res-tip { display: flex; gap: 8px; align-items: flex-start; background: #eaf5ef; color: #1c5c45; border-radius: 10px; padding: 10px 12px; font-size: 13px; line-height: 1.6; margin-bottom: 12px; }
.res-tip.warn { background: #fdf3e1; color: #8a5a0d; }
.cand-cards { display: flex; flex-direction: column; gap: 10px; }
.cand-card { display: flex; align-items: center; gap: 14px; padding: 14px 16px; border-radius: 14px; border: 1.5px solid var(--ct-line); background: #fff; }
.cand-card.top { border-color: #8fd0b3; background: linear-gradient(100deg, #f1faf5, #fff 60%); box-shadow: 0 8px 22px rgba(31, 122, 90, .10); }
.cc-rank { width: 30px; height: 30px; border-radius: 50%; background: #eef3f0; color: #5b6b64; display: flex; align-items: center; justify-content: center; font-weight: 800; flex-shrink: 0; }
.cand-card.top .cc-rank { background: var(--ct-green); color: #fff; }
.cc-body { flex: 1; min-width: 0; }
.cc-name { display: flex; align-items: baseline; gap: 8px; flex-wrap: wrap; margin-bottom: 2px; }
.cc-name b { font-size: 17px; }
.cc-name i { font-style: italic; color: var(--ct-ink-3); font-size: 12.5px; }
.cc-src { font-size: 11px; padding: 0 7px; border-radius: 8px; line-height: 18px; background: #eef3f0; color: #5b6b64; }
.cc-src.IMAGE { background: #e6f6ee; color: #1f7a5a; }
.cc-src.LLM { background: #eef0fb; color: #4454b8; }
.cc-src.RULE { background: #fdf3e1; color: #9a6410; }
.cc-bar { height: 6px; border-radius: 6px; background: #edf3f0; margin-top: 8px; overflow: hidden; }
.cc-bar-in { height: 100%; border-radius: 6px; }
.cc-conf { font-size: 22px; font-weight: 800; width: 84px; text-align: right; flex-shrink: 0; }
.res-extra { margin-top: 16px; display: flex; flex-direction: column; gap: 4px; }
.res-actions { margin-top: 18px; display: flex; gap: 6px; flex-wrap: wrap; }

@media (max-width: 1250px) { .rec-grid { grid-template-columns: 1fr; } }
</style>
