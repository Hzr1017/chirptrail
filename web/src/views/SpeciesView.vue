<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>物种图鉴</h2>
        <p>校园生物多样性知识库：{{ total }} 个物种，点击卡片查看形态特征、科普简介与最近观测记录</p>
      </div>
      <el-button v-if="store.isExpert" type="primary" size="large" @click="openEdit(null)"><el-icon style="margin-right:4px"><Plus /></el-icon>新增物种</el-button>
    </div>

    <!-- 类群快捷筛选 -->
    <div class="cat-row">
      <div class="cat-pill" :class="{ active: query.category === '' }" @click="setCategory('')">
        <span class="cp-ico">🌏</span><div><b>全部</b><i>{{ catTotal }}</i></div>
      </div>
      <div class="cat-pill" v-for="c in catStats" :key="c.name" :class="{ active: query.category === c.name }" @click="setCategory(c.name)">
        <span class="cp-ico">{{ CATEGORY_ICONS[c.name] }}</span><div><b>{{ c.name }}</b><i>{{ c.speciesCount }} 种</i></div>
      </div>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="搜索中文名、拉丁学名、别名或科属" style="width: 300px" clearable @keyup.enter="reload">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="query.rarity" placeholder="稀有度" clearable style="width: 120px" @change="reload">
          <el-option label="常见" value="常见" /><el-option label="少见" value="少见" /><el-option label="珍稀" value="珍稀" />
        </el-select>
        <el-select v-if="store.isExpert" v-model="query.status" placeholder="上架状态" clearable style="width: 120px" @change="reload">
          <el-option label="已上架" :value="1" /><el-option label="已下架" :value="0" />
        </el-select>
        <el-button type="primary" @click="reload">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="grow"></span>
        <el-radio-group v-model="viewMode" size="small">
          <el-radio-button label="card"><el-icon><Grid /></el-icon></el-radio-button>
          <el-radio-button label="table"><el-icon><List /></el-icon></el-radio-button>
        </el-radio-group>
      </div>

      <!-- 卡片视图 -->
      <div v-if="viewMode === 'card'" v-loading="loading" class="sp-grid">
        <div class="sp-card" v-for="s in records" :key="s.id" :class="{ off: s.status === 0 }" @click="openDetail(s)">
          <div class="sp-cover cover-box">
            <img class="thumb" :src="imgUrl(s.coverImage)" alt="" @error="onImgErr" />
            <span class="sp-cat" :style="{ background: CATEGORY_COLORS[s.category] || '#2f9e6e' }">{{ CATEGORY_ICONS[s.category] }} {{ s.category }}</span>
            <span v-if="s.rarity !== '常见'" class="sp-rarity" :class="s.rarity === '珍稀' ? 'rare' : 'uncommon'">{{ s.rarity }}</span>
            <span v-if="s.status === 0" class="sp-off">已下架</span>
          </div>
          <div class="sp-body">
            <div class="sp-name"><b>{{ s.nameCn }}</b><i>{{ s.nameLatin }}</i></div>
            <div class="sp-sub muted small">{{ s.family || '科属待补充' }} · 观测通过 {{ s.obsCount }} 条</div>
            <div class="sp-desc ellipsis-2">{{ s.appearance || s.description }}</div>
            <div class="sp-foot">
              <span class="muted small"><el-icon><View /></el-icon> {{ s.viewCount }}</span>
              <span v-if="s.aiClassIndex !== null && s.aiClassIndex !== undefined" class="ai-tag">AI #{{ s.aiClassIndex }}</span>
              <span class="grow"></span>
              <template v-if="store.isExpert">
                <el-button size="small" link type="primary" @click.stop="openEdit(s)">编辑</el-button>
                <el-button size="small" link :type="s.status === 1 ? 'warning' : 'success'" @click.stop="toggleStatus(s)">{{ s.status === 1 ? '下架' : '上架' }}</el-button>
                <el-button v-if="store.isAdmin" size="small" link type="danger" @click.stop="removeSp(s)">删除</el-button>
              </template>
            </div>
          </div>
        </div>
        <el-empty v-if="!loading && !records.length" description="没有找到符合条件的物种" style="grid-column: 1 / -1" />
      </div>

      <!-- 表格视图 -->
      <el-table v-else :data="records" v-loading="loading" stripe>
        <el-table-column label="物种" min-width="200">
          <template #default="{ row }">
            <div class="t-sp">
              <div class="t-cover"><img class="thumb" :src="imgUrl(row.coverImage)" alt="" @error="onImgErr" /></div>
              <div><b>{{ row.nameCn }}</b><div class="muted small" style="font-style:italic">{{ row.nameLatin }}</div></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="category" label="类群" width="96">
          <template #default="{ row }"><span class="cat-tag" :style="{ background: (CATEGORY_COLORS[row.category] || '#2f9e6e') + '1a', color: CATEGORY_COLORS[row.category] }">{{ row.category }}</span></template>
        </el-table-column>
        <el-table-column prop="family" label="科" width="120" />
        <el-table-column prop="rarity" label="稀有度" width="84" />
        <el-table-column prop="obsCount" label="通过观测" width="90" align="center" />
        <el-table-column prop="aiClassIndex" label="AI 索引" width="86" align="center">
          <template #default="{ row }">{{ row.aiClassIndex ?? '—' }}</template>
        </el-table-column>
        <el-table-column prop="viewCount" label="浏览" width="80" align="center" />
        <el-table-column label="状态" width="86" align="center">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 1 ? 'success' : 'info'" effect="light">{{ row.status === 1 ? '已上架' : '已下架' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openDetail(row)">详情</el-button>
            <template v-if="store.isExpert">
              <el-button size="small" link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button size="small" link type="danger" @click="removeSp(row)">删除</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination background layout="total, sizes, prev, pager, next" :total="total" :page-size="query.size" :page-sizes="[12, 24, 48]" :current-page="query.page"
          @current-change="(p) => { query.page = p; load() }" @size-change="(s) => { query.size = s; reload() }" />
      </div>
    </div>

    <!-- 物种详情抽屉 -->
    <el-drawer v-model="detailVisible" size="640px" :with-header="false">
      <div v-if="detail" class="sp-detail" v-loading="introLoading">
        <div class="sd-hero">
          <img v-if="detail.coverImage" :src="imgUrl(detail.coverImage)" alt="" class="sd-cover" />
          <div class="sd-hero-mask"></div>
          <div class="sd-hero-text">
            <span class="sp-cat" :style="{ background: CATEGORY_COLORS[detail.category] || '#2f9e6e' }">{{ CATEGORY_ICONS[detail.category] }} {{ detail.category }} · {{ detail.rarity }}</span>
            <h2>{{ detail.nameCn }}</h2>
            <i>{{ detail.nameLatin }}</i>
          </div>
        </div>
        <div class="sd-actions">
          <el-button :type="detail.favorited ? 'warning' : 'default'" @click="toggleFav">{{ detail.favorited ? '★ 已收藏' : '☆ 收藏' }}</el-button>
          <el-button type="primary" plain :loading="introLoading" @click="loadIntro"><el-icon style="margin-right:4px"><MagicStick /></el-icon>{{ intro ? '重新生成科普' : 'AI 科普简介' }}</el-button>
          <el-button v-if="store.isExpert" @click="openEdit(detail)">编辑物种</el-button>
          <span class="grow"></span>
          <span class="muted small">浏览 {{ detail.viewCount }} · 收藏 {{ detail.favoriteCount }} · 通过观测 {{ detail.obsCount }}</span>
        </div>

        <div v-if="intro" class="intro-box">
          <div class="intro-head"><b>🦉 生态助手 · AI 科普</b><span class="muted small">{{ intro.costMs }} ms · {{ intro.fallback ? '模板兜底' : '大模型生成' }}</span></div>
          <p>{{ intro.intro || intro.content }}</p>
        </div>

        <div class="sd-grid">
          <div><span class="muted small">所属科</span><b>{{ detail.family || '—' }}</b></div>
          <div><span class="muted small">保护级别</span><b>{{ detail.protectionLevel || '无' }}</b></div>
          <div><span class="muted small">ImageNet 索引</span><b>{{ detail.aiClassIndex ?? '未映射' }}</b></div>
          <div><span class="muted small">别名</span><b>{{ detail.aliases || '—' }}</b></div>
        </div>

        <h4>形态特征</h4>
        <p class="sd-p">{{ detail.appearance || '暂无记录' }}</p>
        <h4>生境分布</h4>
        <p class="sd-p">{{ detail.habitat || '暂无记录' }}</p>
        <h4>科普简介</h4>
        <p class="sd-p">{{ detail.description || '暂无记录' }}</p>

        <h4>最近通过的观测</h4>
        <div class="sd-obs" v-if="detail.recentObservations?.length">
          <div class="sd-obs-item" v-for="o in detail.recentObservations" :key="o.id">
            <div class="cover-box"><img class="thumb" :src="imgUrl(o.cover)" alt="" @error="onImgErr" /></div>
            <div><b>{{ o.regionName }}</b><span class="muted small">{{ fmtDate(o.observedAt) }} · {{ o.userNickname }} · {{ o.count }} 只/株</span></div>
          </div>
        </div>
        <p v-else class="muted small">暂无通过审核的观测记录</p>
      </div>
    </el-drawer>

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="editVisible" :title="editForm.id ? '编辑物种' : '新增物种'" width="720px" top="4vh" :close-on-click-modal="false">
      <el-form ref="editRef" :model="editForm" :rules="editRules" label-width="96px">
        <el-row :gutter="14">
          <el-col :span="24">
            <el-form-item label="物种封面">
              <div class="cover-edit">
                <div class="cover-preview cover-box" @click="chooseCover">
                  <img v-if="editForm.coverImage" :src="imgUrl(editForm.coverImage)" class="thumb" alt="" />
                  <div v-else class="cover-empty"><el-icon :size="22"><Plus /></el-icon><span>上传封面</span></div>
                </div>
                <div class="muted small">建议 4:3 横图。封面上传后立即生效；新增物种保存后自动绑定封面。</div>
              </div>
              <input ref="coverInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onCoverPick" />
            </el-form-item>
          </el-col>
          <el-col :span="12"><el-form-item label="中文名" prop="nameCn"><el-input v-model.trim="editForm.nameCn" maxlength="24" placeholder="如：菜粉蝶" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="拉丁学名" prop="nameLatin"><el-input v-model.trim="editForm.nameLatin" maxlength="80" placeholder="如：Pieris rapae" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="类群" prop="category">
            <el-select v-model="editForm.category" style="width:100%"><el-option v-for="c in CATEGORIES" :key="c" :label="c" :value="c" /></el-select>
          </el-form-item></el-col>
          <el-col :span="8"><el-form-item label="科" prop="family" label-width="60px"><el-input v-model.trim="editForm.family" placeholder="如：粉蝶科" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="稀有度" prop="rarity" label-width="70px">
            <el-select v-model="editForm.rarity" style="width:100%"><el-option label="常见" value="常见" /><el-option label="少见" value="少见" /><el-option label="珍稀" value="珍稀" /></el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="别名"><el-input v-model.trim="editForm.aliases" placeholder="多个别名用英文逗号分隔" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="保护级别"><el-input v-model.trim="editForm.protectionLevel" placeholder="如：无 / 国家二级 / 三有保护动物" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="生境"><el-input v-model.trim="editForm.habitat" placeholder="如：菜地、花坛、草坪边缘" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="ImageNet 索引" prop="aiClassIndex">
            <el-input-number v-model="editForm.aiClassIndex" :min="0" :max="999" controls-position="right" style="width:100%" placeholder="0~999，留空表示不参与图像识别映射" />
          </el-form-item></el-col>
          <el-col :span="24"><el-form-item label="形态特征"><el-input v-model="editForm.appearance" type="textarea" :rows="2" maxlength="500" show-word-limit placeholder="体型、体色、翅面斑纹、叶形等辨识要点" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="科普简介" prop="description"><el-input v-model="editForm.description" type="textarea" :rows="3" maxlength="800" show-word-limit placeholder="习性、食性、分布、与校园的关系等" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="上架状态"><el-switch v-model="editForm.status" :active-value="1" :inactive-value="0" active-text="上架" inactive-text="下架" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveSp">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { speciesApi, aiApi, fileApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { imgUrl, CATEGORIES, CATEGORY_COLORS, CATEGORY_ICONS, fmtDate } from '@/utils/format'

const store = useUserStore()
const loading = ref(false)
const viewMode = ref('card')
const records = ref([])
const total = ref(0)
const catStats = ref([])
const catTotal = computed(() => catStats.value.reduce((s, c) => s + Number(c.speciesCount || 0), 0))
const query = reactive({ keyword: '', category: '', rarity: '', status: null, page: 1, size: 12 })

const detailVisible = ref(false)
const detail = ref(null)
const intro = ref(null)
const introLoading = ref(false)

const editVisible = ref(false)
const editRef = ref()
const saving = ref(false)
const coverInput = ref()
const editForm = reactive(emptyEdit())
const editRules = {
  nameCn: [{ required: true, message: '请输入中文名', trigger: 'blur' }, { min: 2, max: 24, message: '长度 2~24 个字符', trigger: 'blur' }],
  category: [{ required: true, message: '请选择类群', trigger: 'change' }],
  description: [{ required: true, message: '请填写科普简介', trigger: 'blur' }]
}
function emptyEdit() {
  return { id: null, nameCn: '', nameLatin: '', category: '', family: '', aliases: '', habitat: '', appearance: '', protectionLevel: '', rarity: '常见', description: '', aiClassIndex: null, status: 1, coverImage: '' }
}

function onImgErr(e) { e.target.style.visibility = 'hidden' }

async function load() {
  loading.value = true
  try {
    const r = await speciesApi.page({ ...query, status: query.status === null || query.status === '' ? undefined : query.status })
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }
function resetQuery() { Object.assign(query, { keyword: '', category: '', rarity: '', status: null, page: 1 }); load() }
function setCategory(c) { query.category = c; reload() }

async function openDetail(s) {
  try {
    const r = await speciesApi.detail(s.id)
    detail.value = r.data
    intro.value = null
    detailVisible.value = true
  } catch (e) { /* ignore */ }
}
async function toggleFav() {
  try {
    const r = await speciesApi.toggleFavorite(detail.value.id)
    detail.value.favorited = r.data
    detail.value.favoriteCount = (detail.value.favoriteCount || 0) + (r.data ? 1 : -1)
  } catch (e) { /* ignore */ }
}
async function loadIntro() {
  introLoading.value = true
  try {
    const r = await aiApi.speciesIntro(detail.value.id)
    intro.value = r.data
  } catch (e) { /* ignore */ } finally { introLoading.value = false }
}

function openEdit(s) {
  Object.assign(editForm, emptyEdit())
  if (s) {
    Object.assign(editForm, {
      id: s.id, nameCn: s.nameCn, nameLatin: s.nameLatin || '', category: s.category, family: s.family || '', aliases: s.aliases || '',
      habitat: s.habitat || '', appearance: s.appearance || '', protectionLevel: s.protectionLevel || '', rarity: s.rarity || '常见',
      description: s.description || '', aiClassIndex: s.aiClassIndex ?? null, status: s.status ?? 1, coverImage: s.coverImage || ''
    })
  }
  detailVisible.value = false
  editVisible.value = true
}
function chooseCover() { coverInput.value?.click() }
async function onCoverPick(e) {
  const f = e.target.files?.[0]
  e.target.value = ''
  if (!f) return
  try {
    const r = await fileApi.upload(f)
    editForm.coverImage = r.data.path
    if (editForm.id) {
      await speciesApi.setCover(editForm.id, r.data.path)
      ElMessage.success('封面已更新')
      load()
    }
  } catch (err) { /* ignore */ }
}
async function saveSp() {
  await editRef.value.validate()
  saving.value = true
  const payload = { ...editForm }
  try {
    if (editForm.id) {
      await speciesApi.update(editForm.id, payload)
      ElMessage.success('保存成功')
    } else {
      const r = await speciesApi.create(payload)
      const newId = r.data
      if (editForm.coverImage) await speciesApi.setCover(newId, editForm.coverImage)
      ElMessage.success('新增成功')
    }
    editVisible.value = false
    load()
    speciesApi.categoryStats().then((r) => { catStats.value = r.data || [] })
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function toggleStatus(s) {
  try {
    await speciesApi.updateStatus(s.id, s.status === 1 ? 0 : 1)
    ElMessage.success(s.status === 1 ? '已下架' : '已上架')
    load()
  } catch (e) { /* ignore */ }
}
async function removeSp(s) {
  await ElMessageBox.confirm(`确定删除物种「${s.nameCn}」吗？若已被观测记录引用将无法删除。`, '删除物种', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  try {
    await speciesApi.remove(s.id)
    ElMessage.success('删除成功')
    load()
  } catch (e) { /* ignore */ }
}

onMounted(async () => {
  load()
  try { const r = await speciesApi.categoryStats(); catStats.value = r.data || [] } catch (e) { /* ignore */ }
})
</script>

<style scoped>
.cat-row { display: grid; grid-template-columns: repeat(6, 1fr); gap: 12px; margin-bottom: 16px; }
.cat-pill { background: #fff; border-radius: 14px; padding: 12px 14px; display: flex; align-items: center; gap: 10px; cursor: pointer; border: 1.5px solid transparent; box-shadow: var(--ct-shadow); transition: all .15s; }
.cat-pill:hover { transform: translateY(-2px); }
.cat-pill.active { border-color: var(--ct-green); background: var(--ct-green-soft); }
.cp-ico { font-size: 24px; }
.cat-pill b { display: block; font-size: 14px; }
.cat-pill i { font-style: normal; font-size: 12px; color: var(--ct-ink-3); }

.sp-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; min-height: 200px; }
.sp-card { background: #fff; border-radius: 16px; overflow: hidden; border: 1px solid var(--ct-line); cursor: pointer; transition: all .2s; display: flex; flex-direction: column; }
.sp-card:hover { transform: translateY(-4px); box-shadow: 0 14px 30px rgba(20, 80, 60, .12); border-color: #b7dccb; }
.sp-card.off { opacity: .72; }
.sp-cover { height: 168px; }
.sp-cat { position: absolute; left: 10px; top: 10px; color: #fff; font-size: 12px; padding: 2px 9px; border-radius: 10px; }
.sp-rarity { position: absolute; right: 10px; top: 10px; font-size: 11px; padding: 2px 8px; border-radius: 10px; background: #fff; }
.sp-rarity.uncommon { color: #b06f10; }
.sp-rarity.rare { color: #c0392b; }
.sp-off { position: absolute; inset: 0; background: rgba(30, 40, 36, .45); color: #fff; display: flex; align-items: center; justify-content: center; font-size: 14px; letter-spacing: 2px; }
.sp-body { padding: 12px 14px 12px; display: flex; flex-direction: column; gap: 4px; flex: 1; }
.sp-name { display: flex; align-items: baseline; gap: 8px; flex-wrap: wrap; }
.sp-name b { font-size: 16px; }
.sp-name i { font-style: italic; font-size: 12px; color: var(--ct-ink-3); }
.sp-desc { font-size: 12.5px; color: var(--ct-ink-2); line-height: 1.6; min-height: 40px; }
.sp-foot { display: flex; align-items: center; gap: 8px; margin-top: 4px; padding-top: 8px; border-top: 1px dashed var(--ct-line); }
.sp-foot .grow { flex: 1; }
.ai-tag { font-size: 11px; background: #eef0fb; color: #4454b8; border-radius: 6px; padding: 1px 6px; }
.cat-tag { font-size: 12px; padding: 1px 8px; border-radius: 10px; }
.t-sp { display: flex; align-items: center; gap: 10px; }
.t-cover { width: 52px; height: 40px; border-radius: 8px; overflow: hidden; flex-shrink: 0; background: #eef3f0; }

.sp-detail { padding: 0 4px 20px; }
.sd-hero { position: relative; height: 232px; border-radius: 16px; overflow: hidden; background: linear-gradient(135deg, #1b6b50, #2c8c68); }
.sd-cover { width: 100%; height: 100%; object-fit: cover; display: block; }
.sd-hero-mask { position: absolute; inset: 0; background: linear-gradient(180deg, rgba(0, 0, 0, 0) 30%, rgba(8, 30, 22, .82) 100%); }
.sd-hero-text { position: absolute; left: 18px; right: 18px; bottom: 14px; color: #fff; }
.sd-hero-text h2 { margin: 8px 0 2px; font-size: 26px; letter-spacing: 1px; }
.sd-hero-text i { font-size: 13px; color: #cfe7db; }
.sd-actions { display: flex; align-items: center; gap: 8px; margin: 14px 0 6px; flex-wrap: wrap; }
.sd-actions .grow { flex: 1; }
.intro-box { background: linear-gradient(135deg, #f1faf5, #f8fbfa); border: 1px solid #d5ead f; border: 1px solid #d5eadf; border-radius: 14px; padding: 12px 14px; margin: 8px 0 4px; }
.intro-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px; }
.intro-box p { margin: 0; font-size: 13.5px; line-height: 1.9; white-space: pre-wrap; color: #26403a; }
.sd-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; margin: 14px 0 6px; }
.sd-grid > div { background: var(--ct-green-soft); border-radius: 10px; padding: 8px 10px; display: flex; flex-direction: column; gap: 2px; }
.sd-grid b { font-size: 13px; }
.sp-detail h4 { margin: 16px 0 6px; font-size: 13.5px; }
.sd-p { margin: 0; font-size: 13.5px; line-height: 1.85; color: #33463f; white-space: pre-wrap; }
.sd-obs { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
.sd-obs-item { display: flex; gap: 8px; align-items: center; background: #fafcfb; border: 1px solid var(--ct-line); border-radius: 10px; padding: 6px; }
.sd-obs-item .cover-box { width: 62px; height: 46px; flex-shrink: 0; border-radius: 8px; }
.sd-obs-item b { display: block; font-size: 12.5px; }
.sd-obs-item span { display: block; font-size: 11px; }

.cover-edit { display: flex; align-items: center; gap: 12px; }
.cover-preview { width: 150px; height: 104px; cursor: pointer; border: 1px dashed #b9d3c6; background: var(--ct-green-soft); }
.cover-empty { width: 100%; height: 100%; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px; color: #4b8d72; font-size: 12px; }

@media (max-width: 1500px) { .sp-grid { grid-template-columns: repeat(3, 1fr); } }
@media (max-width: 1150px) { .sp-grid { grid-template-columns: repeat(2, 1fr); } .cat-row { grid-template-columns: repeat(3, 1fr); } }
</style>
