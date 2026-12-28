<template>
  <view class="page mine">
    <view class="hero-head mine-head">
      <view class="u-row">
        <view class="u-avatar">
          <image v-if="store.user?.avatar" class="img" :src="imgUrl(store.user.avatar)" mode="aspectFill" />
          <text v-else>{{ (store.user?.nickname || '观')[0] }}</text>
        </view>
        <view class="grow">
          <text class="u-name">{{ store.user?.nickname || '观测员' }}</text>
          <view class="u-tags">
            <text class="chip white">{{ roleCn }}</text>
            <text class="chip white">{{ store.user?.username }}</text>
          </view>
        </view>
        <view class="u-points">
          <text class="u-pts-n">{{ my?.points ?? store.user?.points ?? 0 }}</text>
          <text class="u-pts-l">积分</text>
        </view>
      </view>
      <text class="u-bio">{{ store.user?.bio || '记录校园里的每一声虫鸣与每一次振翅' }}</text>
    </view>

    <view class="card stat-card">
      <view class="st" @click="go('/pages/my-obs/my-obs')"><text class="st-n">{{ my?.total ?? 0 }}</text><text class="st-l">观测总数</text></view>
      <view class="st ok" @click="go('/pages/my-obs/my-obs')"><text class="st-n">{{ my?.approved ?? 0 }}</text><text class="st-l">已通过</text></view>
      <view class="st warn" @click="go('/pages/my-obs/my-obs')"><text class="st-n">{{ my?.pending ?? 0 }}</text><text class="st-l">待审核</text></view>
      <view class="st red" @click="go('/pages/my-obs/my-obs')"><text class="st-n">{{ my?.rejected ?? 0 }}</text><text class="st-l">已驳回</text></view>
    </view>

    <view class="card menu">
      <view class="m-item" @click="go('/pages/messages/messages')">
        <text class="m-ico" style="background:#e6f6ee">🔔</text><text class="m-t">实时消息</text>
        <text v-if="pushState.unread" class="unread-pill">{{ pushState.unread > 99 ? '99+' : pushState.unread }}</text>
        <text class="m-sub">电脑审核 / 公告实时推送</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="scanOrConnect">
        <text class="m-ico" style="background:#e8f1fb">📷</text><text class="m-t">扫一扫</text><text class="m-sub">连接电脑 / 授权电脑扫码登录</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="go('/pages/my-obs/my-obs')">
        <text class="m-ico" style="background:#e6f6ee">📋</text><text class="m-t">我的观测</text><text class="m-sub">查看审核进度</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="openFavorites">
        <text class="m-ico" style="background:#fdf3e1">⭐</text><text class="m-t">我的收藏</text><text class="m-sub">关注的物种</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="go('/pages/species/species')">
        <text class="m-ico" style="background:#e8f1fb">🦋</text><text class="m-t">物种图鉴</text><text class="m-sub">校园生物百科</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="go('/pages/notices/notices')">
        <text class="m-ico" style="background:#fdecea">📢</text><text class="m-t">校园公告</text><text class="m-sub">活动与规则</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="goTab('/pages/activities/activities')">
        <text class="m-ico" style="background:#eaf5ef">🚩</text><text class="m-t">观测活动</text><text class="m-sub">报名与签到</text><text class="m-arr">›</text>
      </view>
    </view>

    <view class="card menu">
      <view v-if="nativeBridge" class="m-item" @click="openModel">
        <text class="m-ico" style="background:#e6f3ec">🧠</text><text class="m-t">端侧模型</text><text class="m-sub">{{ modelHint }}</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="openFeedback">
        <text class="m-ico" style="background:#f3eefb">💡</text><text class="m-t">意见反馈</text><text class="m-sub">建议 / 问题</text><text class="m-arr">›</text>
      </view>
      <view class="m-item" @click="showAbout = true">
        <text class="m-ico" style="background:#eef3f0">ℹ️</text><text class="m-t">关于平台</text><text class="m-sub">{{ IS_LOCAL ? 'v1.0.0 · 离线模式' : 'v1.0.0 · 联网模式' }}</text><text class="m-arr">›</text>
      </view>
    </view>

    <view class="logout-btn" @click="logout"><text>退出登录</text></view>
    <text class="ver">{{ IS_LOCAL ? '虫鸣鸟迹 · uni-app 离线版 v1.0.0' : '虫鸣鸟迹 · uni-app 移动端 v1.0.0' }}</text>

    <!-- 收藏弹层 -->
    <view class="mask" v-if="showFav" @click="showFav = false">
      <view class="sheet" @click.stop>
        <view class="sheet-title">我的收藏</view>
        <view v-if="!favs.length" class="empty-box"><view class="e-ico">⭐</view>还没有收藏物种，去图鉴里逛逛吧</view>
        <view class="fav-item" v-for="f in favs" :key="f.id" @click="openFav(f)">
          <view class="fav-img"><image class="img" :src="imgUrl(f.coverImage)" mode="aspectFill" /></view>
          <view class="grow">
            <text class="fav-name">{{ f.nameCn }}</text>
            <text class="muted small fav-latin">{{ f.nameLatin }}</text>
            <view class="fav-tags">
              <text class="chip">{{ f.category }}</text>
              <text class="chip gray" style="margin-left:4px">{{ f.rarity || '常见' }}</text>
            </view>
          </view>
          <text class="muted">›</text>
        </view>
      </view>
    </view>

    <!-- 反馈弹层 -->
    <view class="mask" v-if="showFb" @click="showFb = false">
      <view class="sheet" @click.stop>
        <view class="sheet-title">意见反馈</view>
        <view class="chips">
          <text v-for="t in fbTypes" :key="t.value" class="pick" :class="{ on: fb.type === t.value }" @click="fb.type = t.value">{{ t.text }}</text>
        </view>
        <view class="f-label">反馈内容</view>
        <textarea class="field-area" v-model="fb.content" maxlength="500" placeholder="请描述你遇到的问题或建议（至少 5 个字）" placeholder-style="color:#9fb0a8" />
        <view class="btn-grad" style="margin-top:16px" :class="{ disabled: fbSaving }" @click="submitFb">{{ fbSaving ? '提交中…' : '提交反馈' }}</view>
      </view>
    </view>

    <!-- 关于弹层 -->
    <view class="mask" v-if="showAbout" @click="showAbout = false">
      <view class="sheet about" @click.stop>
        <view class="sheet-title">关于虫鸣鸟迹</view>
        <view class="ab-logo"><text>🦋</text></view>
        <text class="ab-desc">「虫鸣鸟迹」是一个面向校园的生物多样性公民观测平台：用手机拍下身边的昆虫、鸟类、植物、两栖爬行与真菌，借助图像分类模型与大语言模型完成辅助识别、科普问答与审核辅助，由审核专家确认后汇入校园物种图鉴与数据大屏。</text>
        <view class="ab-row"><text class="k">版本</text><text class="v">{{ IS_LOCAL ? 'v1.0.0（uni-app 离线版）' : 'v1.0.0（uni-app 移动端）' }}</text></view>
        <view class="ab-row"><text class="k">技术栈</text><text class="v">{{ IS_LOCAL ? 'Vue 3 · uni-app · 本地数据 · 规则兜底' : 'Vue 3 · uni-app · Spring Servlet' }}</text></view>
        <view class="ab-row"><text class="k">课程</text><text class="v">数字化系统开发课程设计</text></view>
        <view class="ab-row"><text class="k">团队</text><text class="v">24 人工智能创新 3B 班 · 黄志锐 / 李响 / 项泓泽 / 郭城煜</text></view>
        <text class="ab-foot">观察公约：{{ (config && config.observeRules) || '不采摘、不捕捉、不投喂、不打扰。' }}</text>
      </view>
    </view>

    <TabBar :active="4" />
  </view>
</template>

<script setup>
import { computed, reactive, ref } from 'vue'
import { onShow, onUnload } from '@dcloudio/uni-app'
import http from '../../common/http'
import { store, imgUrl } from '../../common/store'
import { isLocal, hasNativeBridge } from '../../common/config'
import { go, goTab, confirm, okToast, toast } from '../../common/nav'
import { hasNative, modelStatus } from '../../common/local/bridge'
import { pushState, startPush, stopPush } from '../../common/push'
import { scanOrConnect } from '../../common/scan'
import TabBar from '../../components/TabBar.vue'

const IS_LOCAL = isLocal()
const nativeBridge = hasNative() || hasNativeBridge()
const local = IS_LOCAL
const modelHint = ref('')
function refreshModel() {
  const st = modelStatus()
  if (!st || !st.installed) modelHint.value = '未安装 · 点击导入'
  else if (st.ready) modelHint.value = (st.model || '端侧大模型') + ' 已就绪'
  else if (st.loading) modelHint.value = '加载中…'
  else modelHint.value = '已安装 · 待加载'
}
function openModel() {
  try { window.CtNative.openModelManager() } catch (e) { toast('当前环境不支持模型管理') }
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

function onModelEvent() { refreshModel() }
function openFav(f) { showFav.value = false; go('/pages/species-detail/species-detail?id=' + f.id) }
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
  if (fbSaving.value) return
  if (fb.content.trim().length < 5) { toast('反馈内容至少 5 个字'); return }
  fbSaving.value = true
  try {
    await http.post('/api/feedback', { type: fb.type, content: fb.content.trim() }, { silent: true })
    okToast('感谢反馈，我们会认真阅读')
    showFb.value = false
  } catch (e) { toast((e && e.msg) || '提交失败') } finally { fbSaving.value = false }
}
async function logout() {
  const yes = await confirm('退出登录', '确定要退出当前账号吗？')
  if (!yes) return
  http.post('/api/auth/logout', {}, { silent: true }).catch(() => {})
  stopPush()
  store.logout()
  uni.reLaunch({ url: '/pages/login/login' })
}

onShow(async () => {
  startPush()
  if (!store.token) { uni.reLaunch({ url: '/pages/login/login' }); return }
  refreshModel()
  try { window.addEventListener('ct-model-changed', onModelEvent) } catch (e) { /* ignore */ }
  try {
    const r = await http.get('/api/observation/my/stats', { silent: true })
    my.value = r.data
    if (r.data && store.user) store.setUser({ ...store.user, points: r.data.points })
  } catch (e) { /* ignore */ }
  http.get('/api/public/config', { silent: true }).then((r) => { config.value = r.data }).catch(() => {})
})
onUnload(() => { try { window.removeEventListener('ct-model-changed', onModelEvent) } catch (e) { /* ignore */ } })
</script>

<style scoped>
.mine-head { padding-bottom: 46px; }
.u-row { display: flex; align-items: center; gap: 12px; position: relative; z-index: 1; }
.u-avatar { width: 56px; height: 56px; border-radius: 50%; background: rgba(255, 255, 255, .2); border: 2px solid rgba(255, 255, 255, .4); overflow: hidden; display: flex; align-items: center; justify-content: center; font-size: 22px; font-weight: 800; flex: none; }
.u-name { display: block; font-size: 19px; letter-spacing: .5px; font-weight: 700; }
.u-tags { display: flex; gap: 6px; margin-top: 7px; }
.u-points { text-align: center; padding-left: 10px; display: flex; flex-direction: column; }
.u-pts-n { font-size: 24px; color: #f4d27a; line-height: 1.1; font-weight: 700; }
.u-pts-l { font-size: 11px; color: #bfe0d0; }
.u-bio { display: block; margin-top: 12px; font-size: 12.5px; color: #cfe6db; position: relative; z-index: 1; }
.stat-card { display: grid; grid-template-columns: repeat(4, 1fr); text-align: center; margin: -30px 14px 0; position: relative; z-index: 2; padding: 15px 4px; }
.st { display: flex; flex-direction: column; }
.st-n { font-size: 20px; font-weight: 800; color: var(--ink); }
.st-l { font-size: 11.5px; color: var(--ink3); margin-top: 3px; }
.st.ok .st-n { color: var(--g2); } .st.warn .st-n { color: #c07a12; } .st.red .st-n { color: #c0392b; }
.menu { margin: 14px 14px 0; padding: 2px 14px; }
.m-item { display: flex; align-items: center; gap: 10px; padding: 13px 0; border-bottom: 1px solid var(--line); }
.m-item:last-child { border-bottom: none; }
.m-ico { width: 32px; height: 32px; border-radius: 10px; display: flex; align-items: center; justify-content: center; font-size: 16px; flex: none; }
.m-t { font-size: 14px; font-weight: 700; }
.m-sub { flex: 1; text-align: right; font-size: 11.5px; color: var(--ink3); }
.unread-pill { background: #e0564a; color: #fff; font-size: 10px; border-radius: 10px; padding: 0 6px; line-height: 16px; font-weight: 700; margin-left: 4px; }
.m-arr { color: #b7c5be; font-size: 16px; }
.logout-btn { width: calc(100% - 28px); margin: 18px 14px 0; height: 46px; border-radius: 23px; border: 1px solid #f0c9c4; background: #fff; color: #c0392b; font-size: 14.5px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.ver { display: block; text-align: center; font-size: 11px; color: #a9b8b1; margin: 14px 0 8px; }
.fav-item { display: flex; align-items: center; gap: 11px; padding: 10px 0; border-bottom: 1px solid var(--line); }
.fav-item:last-child { border-bottom: none; }
.fav-img { width: 60px; height: 60px; border-radius: 12px; overflow: hidden; background: #e9f1ec; flex: none; }
.fav-name { display: block; font-weight: 700; font-size: 14px; }
.fav-latin { display: block; margin-top: 3px; font-style: italic; }
.fav-tags { display: flex; align-items: center; margin-top: 6px; }
.about { text-align: center; }
.ab-logo { width: 60px; height: 60px; margin: 0 auto 10px; border-radius: 18px; background: var(--g-soft); display: flex; align-items: center; justify-content: center; font-size: 32px; }
.ab-desc { display: block; font-size: 13px; line-height: 1.8; color: var(--ink2); text-align: left; margin-bottom: 12px; }
.ab-row { display: flex; justify-content: space-between; gap: 14px; padding: 9px 0; border-top: 1px solid var(--line); font-size: 12.5px; text-align: left; }
.ab-row .k { color: var(--ink3); flex: none; }
.ab-row .v { font-weight: 600; text-align: right; }
.ab-foot { display: block; font-size: 11.5px; color: var(--ink3); margin-top: 14px; }
</style>
