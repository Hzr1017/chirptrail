<template>
  <view class="login">
    <view class="lg-top">
      <view class="lg-logo">🦋</view>
      <text class="lg-title">虫鸣鸟迹</text>
      <text class="lg-sub">记录校园里的每一声虫鸣与每一次振翅</text>
    </view>

    <view class="lg-card">
      <view class="lg-tabs">
        <text :class="{ on: mode === 'login' }" @click="mode = 'login'">账号登录</text>
        <text :class="{ on: mode === 'reg' }" @click="mode = 'reg'">注册账号</text>
      </view>

      <!-- 登录 -->
      <template v-if="mode === 'login'">
        <view class="lg-group">
          <view class="lg-row">
            <text class="lg-ico">👤</text>
            <input class="lg-input" v-model="form.username" placeholder="请输入账号" placeholder-style="color:#9fb0a8" />
          </view>
          <view class="lg-row">
            <text class="lg-ico">🔒</text>
            <input class="lg-input" v-model="form.password" :password="!showPwd" placeholder="请输入密码" placeholder-style="color:#9fb0a8" />
            <text class="lg-eye" @click="showPwd = !showPwd">{{ showPwd ? '🙈' : '👁' }}</text>
          </view>
          <view class="lg-row" v-if="captchaEnabled">
            <text class="lg-ico">🛡</text>
            <input class="lg-input" v-model="form.captchaCode" maxlength="4" placeholder="算式结果" placeholder-style="color:#9fb0a8" />
            <image v-if="captcha.image" :src="captcha.image" class="cap" mode="aspectFit" @click="loadCaptcha" />
            <text v-else class="cap cap-holder" @click="loadCaptcha">加载中</text>
          </view>
        </view>
        <view class="btn-grad lg-btn" :class="{ disabled: loading }" @click="login">{{ loading ? '登录中…' : '登 录' }}</view>

        <template v-if="demoMode">
          <view class="lg-or"><text>演示环境 · 一键体验</text></view>
          <view class="demo-row">
            <view class="demo admin" @click="demo('ADMIN')">管理员</view>
            <view class="demo expert" @click="demo('EXPERT')">审核专家</view>
            <view class="demo user" @click="demo('USER')">观测员</view>
          </view>
          <text class="hint">演示账号默认密码 123456，一键体验仅用于课程答辩演示</text>
        </template>
      </template>

      <!-- 注册 -->
      <template v-else>
        <view class="lg-group">
          <view class="lg-row">
            <text class="lg-ico">👤</text>
            <input class="lg-input" v-model="reg.username" placeholder="账号（4~20 位，字母开头）" placeholder-style="color:#9fb0a8" />
          </view>
          <view class="lg-row">
            <text class="lg-ico">😊</text>
            <input class="lg-input" v-model="reg.nickname" placeholder="昵称（2~16 个字符）" placeholder-style="color:#9fb0a8" />
          </view>
          <view class="lg-row">
            <text class="lg-ico">✉️</text>
            <input class="lg-input" v-model="reg.email" placeholder="邮箱（选填）" placeholder-style="color:#9fb0a8" />
          </view>
          <view class="lg-row">
            <text class="lg-ico">🔒</text>
            <input class="lg-input" v-model="reg.password" password placeholder="密码（6~20 位，含字母和数字）" placeholder-style="color:#9fb0a8" />
          </view>
          <view class="lg-row">
            <text class="lg-ico">🔒</text>
            <input class="lg-input" v-model="reg.confirm" password placeholder="再次输入密码" placeholder-style="color:#9fb0a8" />
          </view>
        </view>
        <view class="btn-grad lg-btn" :class="{ disabled: loading }" @click="register">{{ loading ? '提交中…' : '注册并登录' }}</view>
        <text class="hint">注册即成为「观测员」，可上报观测、参与活动、向 AI 助手提问</text>
      </template>
    </view>

    <view class="mode-box">
      <text class="mode-line" @click="toggleMode">当前：{{ localMode ? '离线单机模式（内置数据 + 规则兜底 AI）' : '联网模式（' + base + '）' }} · 点击切换</text>
      <text v-if="!localMode" class="mode-line" @click="editBase">服务器地址：{{ base }}（点击修改，真机请填电脑局域网 IP）</text>
      <text class="scan-line" @click="scanOrConnect">扫一扫连接电脑 / 授权电脑登录（支持扫码或手动输入）</text>
    </view>

    <view class="lg-foot">
      <text>校园生物多样性公民观测与智能识别平台</text>
      <text>uni-app 版 · 数字化系统开发课程设计</text>
    </view>
  </view>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { onLoad, onUnload } from '@dcloudio/uni-app'
import http from '../../common/http'
import { store } from '../../common/store'
import { apiBase, isLocal, setApiBase, setLocal } from '../../common/config'
import { scanOrConnect } from '../../common/scan'
import { startPush } from '../../common/push'

const mode = ref('login')
const loading = ref(false)
const showPwd = ref(false)
const captchaEnabled = ref(true)
const demoMode = ref(false)
const localMode = ref(isLocal())
const base = ref(apiBase())
const captcha = reactive({ captchaId: '', image: '' })
const form = reactive({ username: '', password: '', captchaCode: '', captchaId: '' })
const reg = reactive({ username: '', nickname: '', email: '', password: '', confirm: '' })
let redirect = ''

function toast(t) { uni.showToast({ title: String(t || ''), icon: 'none', duration: 1800 }) }

async function loadCaptcha() {
  try {
    const r = await http.get('/api/auth/captcha', { silent: true })
    captcha.captchaId = r.data.captchaId
    captcha.image = r.data.image
  } catch (e) { /* ignore */ }
}
function go() {
  startPush()
  const url = redirect && redirect.indexOf('/pages/') === 0 ? redirect : '/pages/home/home'
  uni.reLaunch({ url })
}
async function login() {
  if (loading.value) return
  if (!form.username || !form.password) { toast('请输入账号和密码'); return }
  if (captchaEnabled.value && !form.captchaCode) { toast('请输入算式结果'); return }
  loading.value = true
  try {
    const r = await http.post('/api/auth/login', { ...form, captchaId: captcha.captchaId }, { silent: true })
    store.setAuth(r.data)
    toast('欢迎回来，' + (r.data.user.nickname || r.data.user.username))
    go()
  } catch (e) {
    toast((e && e.msg) || '登录失败')
    form.captchaCode = ''
    if (captchaEnabled.value) loadCaptcha()
  } finally { loading.value = false }
}
async function demo(role) {
  if (loading.value) return
  loading.value = true
  try {
    const r = await http.post('/api/auth/demo-login', { role }, { silent: true })
    store.setAuth(r.data)
    toast('已以「' + r.data.user.nickname + '」身份体验')
    go()
  } catch (e) { toast((e && e.msg) || '演示账号不可用') } finally { loading.value = false }
}
async function register() {
  if (loading.value) return
  if (!reg.username || !reg.nickname || !reg.password) { toast('请填写必填项'); return }
  if (!/^(?=.*[A-Za-z])(?=.*\d).{6,20}$/.test(reg.password)) { toast('密码需 6~20 位且同时包含字母和数字'); return }
  if (reg.password !== reg.confirm) { toast('两次输入的密码不一致'); return }
  loading.value = true
  try {
    const r = await http.post('/api/auth/register', { username: reg.username, nickname: reg.nickname, email: reg.email, password: reg.password }, { silent: true })
    store.setAuth(r.data)
    toast('注册成功')
    go()
  } catch (e) { toast((e && e.msg) || '注册失败') } finally { loading.value = false }
}
function toggleMode() {
  setLocal(!localMode.value)
  // 切换后重新加载页面，让接口层重新选择模式
  // #ifdef H5
  location.reload()
  // #endif
  // #ifndef H5
  uni.reLaunch({ url: '/pages/login/login' })
  // #endif
}
function editBase() {
  uni.showModal({
    title: '后端服务器地址',
    editable: true,
    placeholderText: '例如 http://192.168.1.10:8080',
    content: base.value,
    confirmColor: '#1f7a5a',
    success: (res) => {
      if (res.confirm && res.content) {
        setApiBase(res.content)
        base.value = apiBase()
        toast('已保存，重新登录生效')
      }
    }
  })
}

function refreshOnlineMeta() {
  localMode.value = isLocal()
  base.value = apiBase()
  if (!localMode.value) {
    http.get('/api/public/config', { silent: true }).then((r) => {
      captchaEnabled.value = r.data.captchaEnabled !== false
      demoMode.value = r.data.demoMode === true
      store.config = r.data
      if (captchaEnabled.value) loadCaptcha()
    }).catch(() => {})
  }
}

onLoad((q) => {
  uni.$on('ct_server_changed', refreshOnlineMeta)
  redirect = (q && q.redirect) || ''
  if (store.token) { go(); return }
  http.get('/api/public/config', { silent: true }).then((r) => {
    captchaEnabled.value = r.data.captchaEnabled !== false
    demoMode.value = r.data.demoMode === true
    store.config = r.data
    if (captchaEnabled.value) loadCaptcha()
    if (demoMode.value) { form.username = 'xianghz'; form.password = '123456' }
    }).catch(() => { if (localMode.value) loadCaptcha() })
})
onUnload(() => { uni.$off('ct_server_changed', refreshOnlineMeta) })
</script>

<style scoped>
.login { min-height: 100vh; background: linear-gradient(170deg, #0f3b2d 0%, #1b6b50 38%, #eef7f2 38.2%, #f3f7f5 100%); padding: 54px 20px 26px; display: flex; flex-direction: column; }
.lg-top { color: #fff; text-align: center; margin-bottom: 26px; display: flex; flex-direction: column; align-items: center; }
.lg-logo { width: 64px; height: 64px; margin: 0 auto 10px; border-radius: 20px; background: rgba(255, 255, 255, .14); display: flex; align-items: center; justify-content: center; font-size: 34px; border: 1px solid rgba(255, 255, 255, .18); }
.lg-title { font-size: 28px; letter-spacing: 6px; font-weight: 800; }
.lg-sub { margin-top: 8px; font-size: 12.5px; color: #bfe0d0; letter-spacing: .5px; }
.lg-card { background: #fff; border-radius: 22px; padding: 18px 6px 22px; box-shadow: 0 18px 44px rgba(15, 60, 45, .16); }
.lg-tabs { display: flex; justify-content: center; gap: 34px; margin-bottom: 8px; font-size: 15px; color: var(--ink3); }
.lg-tabs text { padding: 6px 2px; position: relative; font-weight: 600; }
.lg-tabs text.on { color: var(--ink); }
.lg-tabs text.on::after { content: ''; position: absolute; left: 50%; transform: translateX(-50%); bottom: 0; width: 22px; height: 3px; border-radius: 3px; background: var(--g2); }
.lg-group { background: transparent; padding: 0 10px; }
.lg-row { display: flex; align-items: center; padding: 6px 10px; border-bottom: 1px solid var(--line); min-height: 48px; }
.lg-ico { font-size: 15px; width: 26px; flex: none; color: var(--ink3); }
.lg-input { flex: 1; height: 36px; font-size: 14.5px; color: var(--ink); background: transparent; }
.lg-eye { font-size: 16px; padding: 4px 2px 4px 8px; color: var(--ink3); }
.lg-btn { width: calc(100% - 32px); margin: 20px 16px 0; }
.cap { width: 92px; height: 34px; border-radius: 8px; border: 1px solid var(--line); }
.cap-holder { display: flex; align-items: center; justify-content: center; font-size: 12px; color: var(--ink3); background: #f3f8f5; line-height: 34px; text-align: center; }
.lg-or { display: flex; align-items: center; gap: 10px; margin: 22px 22px 12px; color: var(--ink3); font-size: 12px; }
.lg-or::before, .lg-or::after { content: ''; flex: 1; height: 1px; background: var(--line); }
.demo-row { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; padding: 0 16px; }
.demo { height: 40px; border-radius: 12px; border: 1px solid var(--line); background: #fff; font-size: 13.5px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.demo.admin { color: #c0392b; } .demo.expert { color: #c07a12; } .demo.user { color: #1f7a5a; }
.hint { display: block; margin: 12px 22px 0; font-size: 11.5px; color: var(--ink3); line-height: 1.6; text-align: center; }
.mode-box { margin-top: 14px; display: flex; flex-direction: column; align-items: center; gap: 4px; }
.mode-line { font-size: 11px; color: #6f8f82; text-align: center; padding: 2px 6px; }
.scan-line { margin-top: 6px; font-size: 12px; color: #1f7a5a; font-weight: 600; background: #eaf6ef; border-radius: 16px; padding: 7px 14px; }
.lg-foot { margin-top: auto; text-align: center; color: #9fb7ac; font-size: 11.5px; line-height: 1.7; padding-top: 26px; display: flex; flex-direction: column; align-items: center; }
</style>
