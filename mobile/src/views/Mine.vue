<template>
  <div class="page mine">
    <header class="hero-head mine-head">
      <div class="u-row">
        <div class="u-avatar">
          <img v-if="store.user?.avatar" class="img" :src="imgUrl(store.user.avatar)" alt="" />
          <span v-else>{{ (store.user?.nickname || '观')[0] }}</span>
        </div>
        <div class="grow">
          <b class="u-name">{{ store.user?.nickname || '观测员' }}</b>
          <div class="u-tags">
            <span class="chip white">{{ roleCn }}</span>
            <span class="chip white">{{ store.user?.username }}</span>
          </div>
        </div>
        <div class="u-points">
          <b>{{ my?.points ?? store.user?.points ?? 0 }}</b>
          <span>积分</span>
        </div>
      </div>
      <p class="u-bio">{{ store.user?.bio || '记录校园里的每一声虫鸣与每一次振翅' }}</p>
    </header>

    <section class="card stat-card">
      <div class="st" @click="router.push('/my-obs')"><b>{{ my?.total ?? 0 }}</b><span>观测总数</span></div>
      <div class="st ok" @click="router.push('/my-obs')"><b>{{ my?.approved ?? 0 }}</b><span>已通过</span></div>
      <div class="st warn" @click="router.push('/my-obs')"><b>{{ my?.pending ?? 0 }}</b><span>待审核</span></div>
      <div class="st red" @click="router.push('/my-obs')"><b>{{ my?.rejected ?? 0 }}</b><span>已驳回</span></div>
    </section>

    <section class="card menu">
      <div class="m-item" @click="router.push('/my-obs')">
        <span class="m-ico" style="background:#e6f6ee">📋</span><b>我的观测</b><span class="m-sub">查看审核进度</span><i>›</i>
      </div>
      <div class="m-item" @click="openFavorites">
        <span class="m-ico" style="background:#fdf3e1">⭐</span><b>我的收藏</b><span class="m-sub">关注的物种</span><i>›</i>
      </div>
      <div class="m-item" @click="router.push('/species')">
        <span class="m-ico" style="background:#e8f1fb">🦋</span><b>物种图鉴</b><span class="m-sub">校园生物百科</span><i>›</i>
      </div>
      <div class="m-item" @click="router.push('/notices')">
        <span class="m-ico" style="background:#fdecea">📢</span><b>校园公告</b><span class="m-sub">活动与规则</span><i>›</i>
      </div>
      <div class="m-item" @click="router.push('/activities')">
        <span class="m-ico" style="background:#eaf5ef">🚩</span><b>观测活动</b><span class="m-sub">报名与签到</span><i>›</i>
      </div>
    </section>

    <section class="card menu">
      <div v-if="nativeBridge" class="m-item" @click="openModel">
        <span class="m-ico" style="background:#e6f3ec">🧠</span><b>端侧模型</b><span class="m-sub">{{ modelHint }}</span><i>›</i>
      </div>
      <div class="m-item" @click="openFeedback">
        <span class="m-ico" style="background:#f3eefb">💡</span><b>意见反馈</b><span class="m-sub">建议 / 问题</span><i>›</i>
      </div>
      <div class="m-item" @click="showAbout = true">
        <span class="m-ico" style="background:#eef3f0">ℹ️</span><b>关于平台</b><span class="m-sub">{{ IS_LOCAL ? 'v1.0.0 · 单机版' : 'v1.0.0 · H5' }}</span><i>›</i>
      </div>
    </section>

    <button class="logout-btn" @click="logout">退出登录</button>
    <p class="ver">{{ IS_LOCAL ? '虫鸣鸟迹 · 安卓单机版 v1.0.0（端侧 AI）' : '虫鸣鸟迹 · 移动端 H5 v1.0.0' }}</p>

    <!-- 收藏弹层 -->
    <van-popup v-model:show="showFav" position="bottom" round>
      <div class="sheet">
        <div class="sheet-title">我的收藏</div>
        <div v-if="!favs.length" class="empty-box"><div class="e-ico">⭐</div>还没有收藏物种，去图鉴里逛逛吧</div>
        <div class="fav-item" v-for="f in favs" :key="f.id" @click="showFav = false; router.push('/species/' + f.id)">
          <div class="fav-img"><img class="img" :src="imgUrl(f.coverImage)" alt="" @error="hide" /></div>
          <div class="grow">
            <b>{{ f.nameCn }}</b>
            <p class="muted small" style="margin:3px 0 0;font-style:italic">{{ f.nameLatin }}</p>
            <span class="chip" style="margin-top:6px">{{ f.category }}</span>
            <span class="chip gray" style="margin:6px 0 0 4px">{{ f.rarity || '常见' }}</span>
          </div>
          <span class="muted">›</span>
        </div>
      </div>
    </van-popup>

    <!-- 反馈弹层 -->
    <van-popup v-model:show="showFb" position="bottom" round>
      <div class="sheet">
        <div class="sheet-title">意见反馈</div>
        <div class="chips">
          <span v-for="t in fbTypes" :key="t.value" class="pick" :class="{ on: fb.type === t.value }" @click="fb.type = t.value">{{ t.text }}</span>
        </div>
        <div class="f-label">反馈内容</div>
        <van-field v-model="fb.content" type="textarea" rows="4" maxlength="500" show-word-limit placeholder="请描述你遇到的问题或建议（至少 5 个字）" />
        <button class="btn-grad" style="margin-top:16px" :disabled="fbSaving" @click="submitFb">{{ fbSaving ? '提交中…' : '提交反馈' }}</button>
      </div>
    </van-popup>

    <!-- 关于弹层 -->
    <van-popup v-model:show="showAbout" position="bottom" round>
      <div class="sheet about">
        <div class="sheet-title">关于虫鸣鸟迹</div>
        <div class="ab-logo">🦋</div>
        <p class="ab-desc">「虫鸣鸟迹」是一个面向校园的生物多样性公民观测平台：用手机拍下身边的昆虫、鸟类、植物、两栖爬行与真菌，借助本地图像分类模型与本地大语言模型完成辅助识别、科普问答与审核辅助，由审核专家确认后汇入校园物种图鉴与数据大屏。</p>
        <div class="ab-row"><span>版本</span><b>{{ IS_LOCAL ? 'v1.0.0（安卓单机版 · 端侧 AI）' : 'v1.0.0（H5 移动端）' }}</b></div>
        <div class="ab-row"><span>技术栈</span><b>{{ IS_LOCAL ? 'Vue 3 · Vant 4 · ONNX Runtime · llama.cpp' : 'Vue 3 · Vant 4 · Vite' }}</b></div>
        <div class="ab-row"><span>课程</span><b>数字化系统开发课程设计</b></div>
        <div class="ab-row"><span>团队</span><b>24 人工智能创新 3B 班 · 黄志锐 / 李响 / 项泓泽 / 郭城煜</b></div>
        <p class="ab-foot">观察公约：{{ config?.observeRules || '不采摘、不捕捉、不投喂、不打扰。' }}</p>
      </div>
    </van-popup>

    <TabBar :active="4" />
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import http from '../api'
import { store, imgUrl } from '../store'
import { hasNative, modelStatus } from '../local/bridge'
import TabBar from '../components/TabBar.vue'

const IS_LOCAL = import.meta.env.VITE_LOCAL === '1'
const router = useRouter()
const nativeBridge = hasNative()
const modelHint = ref('')
function refreshModel() {
  const st = modelStatus()
  if (!st || !st.installed) modelHint.value = '未安装 · 点击导入'
  else if (st.ready) modelHint.value = (st.model || '端侧大模型') + ' 已就绪'
  else if (st.loading) modelHint.value = '加载中…'
  else modelHint.value = '已安装 · 待加载'
}
function openModel() {
  try { window.CtNative.openModelManager() } catch (e) { showToast('当前环境不支持模型管理') }
}
const my = ref(null)
const config = ref(null)
const showFav = ref(false)
const showFb = ref(false)
const showAbout = ref(false)
const favs = ref([])
const fbSaving = ref(false)
const fbTypes = [
  { value: 'EVAL', text: '功能评价' },
  { value: 'SUGGEST', text: '改进建议' },
  { value: 'ISSUE', text: '问题反馈' }
]
const fb = reactive({ type: 'SUGGEST', content: '' })
const roleCn = computed(() => ({ ADMIN: '管理员', EXPERT: '审核专家', USER: '观测员' }[store.user?.role] || '观测员'))
function hide(e) { e.target.style.visibility = 'hidden' }

async function openFavorites() {
  showFav.value = true
  try {
    const r = await http.get('/api/species/favorites/mine', { silent: true })
    favs.value = r.data || []
  } catch (e) { favs.value = [] }
}
function openFeedback() {
  fb.content = ''
  showFb.value = true
}
async function submitFb() {
  if (fb.content.trim().length < 5) { showToast('反馈内容至少 5 个字'); return }
  fbSaving.value = true
  try {
    await http.post('/api/feedback', { type: fb.type, content: fb.content.trim() }, { silent: true })
    showSuccessToast('感谢反馈，我们会认真阅读')
    showFb.value = false
  } catch (e) { showToast(e?.msg || '提交失败') } finally { fbSaving.value = false }
}
async function logout() {
  try {
    await showConfirmDialog({ title: '退出登录', message: '确定要退出当前账号吗？' })
  } catch (e) { return }
  http.post('/api/auth/logout', {}, { silent: true }).catch(() => {})
  store.logout()
  router.replace('/login')
}

onMounted(async () => {
  refreshModel()
  window.addEventListener('ct-model-changed', refreshModel)
  try {
    const r = await http.get('/api/observation/my/stats', { silent: true })
    my.value = r.data
    if (r.data && store.user) store.setUser({ ...store.user, points: r.data.points })
  } catch (e) { /* ignore */ }
  http.get('/api/public/config', { silent: true }).then((r) => { config.value = r.data }).catch(() => {})
})
onUnmounted(() => { window.removeEventListener('ct-model-changed', refreshModel) })
</script>

<style scoped>
.mine-head { padding-bottom: 46px; }
.u-row { display: flex; align-items: center; gap: 12px; position: relative; z-index: 1; }
.u-avatar { width: 56px; height: 56px; border-radius: 50%; background: rgba(255, 255, 255, .2); border: 2px solid rgba(255, 255, 255, .4); overflow: hidden; display: flex; align-items: center; justify-content: center; font-size: 22px; font-weight: 800; flex: none; }
.u-avatar .img { width: 100%; height: 100%; object-fit: cover; }
.u-name { font-size: 19px; letter-spacing: .5px; }
.u-tags { display: flex; gap: 6px; margin-top: 7px; }
.u-points { text-align: center; padding-left: 10px; }
.u-points b { display: block; font-size: 24px; color: #f4d27a; line-height: 1.1; }
.u-points span { font-size: 11px; color: #bfe0d0; }
.u-bio { margin: 12px 0 0; font-size: 12.5px; color: #cfe6db; position: relative; z-index: 1; }
.stat-card { display: grid; grid-template-columns: repeat(4, 1fr); text-align: center; margin: -30px 14px 0; position: relative; z-index: 2; padding: 15px 4px; }
.st b { display: block; font-size: 20px; font-weight: 800; color: var(--ink); }
.st span { font-size: 11.5px; color: var(--ink3); margin-top: 3px; display: block; }
.st.ok b { color: var(--g2); } .st.warn b { color: #c07a12; } .st.red b { color: #c0392b; }
.menu { margin: 14px 14px 0; padding: 2px 14px; }
.m-item { display: flex; align-items: center; gap: 10px; padding: 13px 0; border-bottom: 1px solid var(--line); }
.m-item:last-child { border-bottom: none; }
.m-ico { width: 32px; height: 32px; border-radius: 10px; display: flex; align-items: center; justify-content: center; font-size: 16px; }
.m-item b { font-size: 14px; }
.m-sub { flex: 1; text-align: right; font-size: 11.5px; color: var(--ink3); }
.m-item i { font-style: normal; color: #b7c5be; font-size: 16px; }
.logout-btn { display: block; width: calc(100% - 28px); margin: 18px 14px 0; height: 46px; border-radius: 23px; border: 1px solid #f0c9c4; background: #fff; color: #c0392b; font-size: 14.5px; font-weight: 700; }
.ver { text-align: center; font-size: 11px; color: #a9b8b1; margin: 14px 0 8px; }
.fav-item { display: flex; align-items: center; gap: 11px; padding: 10px 0; border-bottom: 1px solid var(--line); }
.fav-item:last-child { border-bottom: none; }
.fav-img { width: 60px; height: 60px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
.chips { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 4px; }
.pick { padding: 6px 13px; border-radius: 18px; border: 1px solid var(--line); font-size: 12.5px; color: var(--ink2); background: #fff; }
.pick.on { border-color: var(--g2); background: var(--g-soft); color: var(--g); font-weight: 700; }
.about { text-align: center; }
.ab-logo { width: 60px; height: 60px; margin: 0 auto 10px; border-radius: 18px; background: var(--g-soft); display: flex; align-items: center; justify-content: center; font-size: 32px; }
.ab-desc { font-size: 13px; line-height: 1.8; color: var(--ink2); text-align: left; margin: 0 0 12px; }
.ab-row { display: flex; justify-content: space-between; gap: 14px; padding: 9px 0; border-top: 1px solid var(--line); font-size: 12.5px; text-align: left; }
.ab-row span { color: var(--ink3); flex: none; }
.ab-row b { font-weight: 600; text-align: right; }
.ab-foot { font-size: 11.5px; color: var(--ink3); margin: 14px 0 0; }
</style>
