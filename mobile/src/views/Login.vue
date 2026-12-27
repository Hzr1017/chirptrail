<template>
  <div class="login">
    <div class="lg-top">
      <div class="lg-logo">🦋</div>
      <h1>虫鸣鸟迹</h1>
      <p>记录校园里的每一声虫鸣与每一次振翅</p>
    </div>

    <div class="lg-card">
      <div class="lg-tabs">
        <span :class="{ on: mode === 'login' }" @click="mode = 'login'">账号登录</span>
        <span :class="{ on: mode === 'reg' }" @click="mode = 'reg'">注册账号</span>
      </div>

      <!-- 登录 -->
      <template v-if="mode === 'login'">
        <van-cell-group inset class="lg-group">
          <van-field v-model.trim="form.username" placeholder="请输入账号" left-icon="user-o" clearable />
          <van-field v-model="form.password" type="password" placeholder="请输入密码" left-icon="lock" right-icon="eye-o" @click-right-icon="showPwd = !showPwd" :right-icon="showPwd ? 'eye-o' : 'closed-eye'" />
          <van-field v-if="captchaEnabled" v-model.trim="form.captchaCode" placeholder="算式结果" left-icon="shield-o" maxlength="4">
            <template #button><img v-if="captcha.image" :src="captcha.image" class="cap" @click="loadCaptcha" alt="" /><span v-else class="cap cap-holder" @click="loadCaptcha">加载中</span></template>
          </van-field>
        </van-cell-group>
        <button class="btn-grad lg-btn" :disabled="loading" @click="login">{{ loading ? '登录中…' : '登 录' }}</button>

        <template v-if="demoMode">
          <div class="lg-or"><span>演示环境 · 一键体验</span></div>
          <div class="demo-row">
            <button class="demo admin" @click="demo('ADMIN')">管理员</button>
            <button class="demo expert" @click="demo('EXPERT')">审核专家</button>
            <button class="demo user" @click="demo('USER')">观测员</button>
          </div>
          <p class="hint">演示账号默认密码 123456，一键体验仅用于课程答辩演示</p>
        </template>
      </template>

      <!-- 注册 -->
      <template v-else>
        <van-cell-group inset class="lg-group">
          <van-field v-model.trim="reg.username" placeholder="账号（4~20 位，字母开头）" left-icon="user-o" clearable />
          <van-field v-model.trim="reg.nickname" placeholder="昵称（2~16 个字符）" left-icon="smile-o" clearable />
          <van-field v-model.trim="reg.email" placeholder="邮箱（选填）" left-icon="envelop-o" clearable />
          <van-field v-model="reg.password" type="password" placeholder="密码（6~20 位，含字母和数字）" left-icon="lock" />
          <van-field v-model="reg.confirm" type="password" placeholder="再次输入密码" left-icon="lock" />
        </van-cell-group>
        <button class="btn-grad lg-btn" :disabled="loading" @click="register">{{ loading ? '提交中…' : '注册并登录' }}</button>
        <p class="hint">注册即成为「观测员」，可上报观测、参与活动、向 AI 助手提问</p>
      </template>
    </div>

    <div class="lg-foot">
      <p>校园生物多样性公民观测与智能识别平台</p>
      <p>数字化系统开发课程设计 · 24 人工智能创新 3B 班</p>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import http from '../api'
import { store } from '../store'

const router = useRouter()
const route = useRoute()
const mode = ref('login')
const loading = ref(false)
const showPwd = ref(false)
const captchaEnabled = ref(true)
const demoMode = ref(false)
const captcha = reactive({ captchaId: '', image: '' })
const form = reactive({ username: '', password: '', captchaCode: '', captchaId: '' })
const reg = reactive({ username: '', nickname: '', email: '', password: '', confirm: '' })

async function loadCaptcha() {
  try {
    const r = await http.get('/api/auth/captcha', { silent: true })
    captcha.captchaId = r.data.captchaId
    captcha.image = r.data.image
  } catch (e) { /* ignore */ }
}
async function go() {
  const redirect = route.query.redirect
  router.replace(typeof redirect === 'string' && redirect.startsWith('/') ? redirect : '/home')
}
async function login() {
  if (!form.username || !form.password) { showToast('请输入账号和密码'); return }
  if (captchaEnabled.value && !form.captchaCode) { showToast('请输入算式结果'); return }
  loading.value = true
  try {
    const r = await http.post('/api/auth/login', { ...form, captchaId: captcha.captchaId }, { silent: true })
    store.setAuth(r.data)
    showToast('欢迎回来，' + (r.data.user.nickname || r.data.user.username))
    go()
  } catch (e) {
    showToast(e?.msg || '登录失败')
    form.captchaCode = ''
    if (captchaEnabled.value) loadCaptcha()
  } finally { loading.value = false }
}
async function demo(role) {
  loading.value = true
  try {
    const r = await http.post('/api/auth/demo-login', { role }, { silent: true })
    store.setAuth(r.data)
    showToast('已以「' + r.data.user.nickname + '」身份体验')
    go()
  } catch (e) { showToast(e?.msg || '演示账号不可用') } finally { loading.value = false }
}
async function register() {
  if (!reg.username || !reg.nickname || !reg.password) { showToast('请填写必填项'); return }
  if (!/^(?=.*[A-Za-z])(?=.*\d).{6,20}$/.test(reg.password)) { showToast('密码需 6~20 位且同时包含字母和数字'); return }
  if (reg.password !== reg.confirm) { showToast('两次输入的密码不一致'); return }
  loading.value = true
  try {
    const r = await http.post('/api/auth/register', { username: reg.username, nickname: reg.nickname, email: reg.email, password: reg.password }, { silent: true })
    store.setAuth(r.data)
    showToast('注册成功')
    go()
  } catch (e) { showToast(e?.msg || '注册失败') } finally { loading.value = false }
}

onMounted(async () => {
  if (store.token) { go(); return }
  try {
    const r = await http.get('/api/public/config', { silent: true })
    captchaEnabled.value = r.data.captchaEnabled !== false
    demoMode.value = r.data.demoMode === true
    store.config = r.data
  } catch (e) { /* ignore */ }
  if (captchaEnabled.value) loadCaptcha()
  if (demoMode.value) { form.username = 'xianghz'; form.password = '123456' }
})
</script>

<style scoped>
.login { min-height: 100vh; background: linear-gradient(170deg, #0f3b2d 0%, #1b6b50 38%, #eef7f2 38.2%, #f3f7f5 100%); padding: 54px 20px 26px; display: flex; flex-direction: column; }
.lg-top { color: #fff; text-align: center; margin-bottom: 26px; }
.lg-logo { width: 64px; height: 64px; margin: 0 auto 10px; border-radius: 20px; background: rgba(255, 255, 255, .14); display: flex; align-items: center; justify-content: center; font-size: 34px; border: 1px solid rgba(255, 255, 255, .18); }
.lg-top h1 { margin: 0; font-size: 28px; letter-spacing: 6px; font-weight: 800; }
.lg-top p { margin: 8px 0 0; font-size: 12.5px; color: #bfe0d0; letter-spacing: .5px; }
.lg-card { background: #fff; border-radius: 22px; padding: 18px 6px 22px; box-shadow: 0 18px 44px rgba(15, 60, 45, .16); }
.lg-tabs { display: flex; justify-content: center; gap: 34px; margin-bottom: 8px; font-size: 15px; color: var(--ink3); }
.lg-tabs span { padding: 6px 2px; position: relative; font-weight: 600; }
.lg-tabs span.on { color: var(--ink); }
.lg-tabs span.on::after { content: ''; position: absolute; left: 50%; transform: translateX(-50%); bottom: 0; width: 22px; height: 3px; border-radius: 3px; background: var(--g2); }
.lg-group { background: transparent; --van-cell-background: transparent; }
.lg-group :deep(.van-field) { padding: 12px 10px; border-bottom: 1px solid var(--line); }
.lg-group :deep(.van-cell-group--inset) { margin: 0; }
.lg-btn { width: calc(100% - 32px); margin: 20px 16px 0; }
.cap { width: 92px; height: 34px; border-radius: 8px; border: 1px solid var(--line); display: block; }
.cap-holder { display: flex; align-items: center; justify-content: center; font-size: 12px; color: var(--ink3); background: #f3f8f5; }
.lg-or { display: flex; align-items: center; gap: 10px; margin: 22px 22px 12px; color: var(--ink3); font-size: 12px; }
.lg-or::before, .lg-or::after { content: ''; flex: 1; height: 1px; background: var(--line); }
.demo-row { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; padding: 0 16px; }
.demo { height: 40px; border-radius: 12px; border: 1px solid var(--line); background: #fff; font-family: inherit; font-size: 13.5px; font-weight: 700; }
.demo.admin { color: #c0392b; } .demo.expert { color: #c07a12; } .demo.user { color: #1f7a5a; }
.demo:active { background: #f3f8f5; }
.hint { margin: 12px 22px 0; font-size: 11.5px; color: var(--ink3); line-height: 1.6; text-align: center; }
.lg-foot { margin-top: auto; text-align: center; color: #9fb7ac; font-size: 11.5px; line-height: 1.7; padding-top: 26px; }
.lg-foot p { margin: 0; }
</style>
