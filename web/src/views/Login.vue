<template>
  <div class="login-wrap">
    <div class="login-card">
      <!-- 左侧品牌区 -->
      <div class="login-brand">
        <div class="brand-top">
          <div class="logo-badge">
            <svg viewBox="0 0 64 64" width="34" height="34"><rect width="64" height="64" rx="16" fill="rgba(255,255,255,.16)"/><path d="M12 40c8-1 13-9 20-21 6 9 10 15 20 17-7 7-14 10-21 10-8 0-14-2-19-6z" fill="#d9f2c4"/><circle cx="45" cy="19" r="4" fill="#f4c95d"/></svg>
          </div>
          <div>
            <div class="logo-name">虫鸣鸟迹</div>
            <div class="logo-sub">ChirpTrail · 校园生物多样性公民观测与智能识别平台</div>
          </div>
        </div>

        <h1>记录校园里的<br />每一声虫鸣与每一次振翅</h1>
        <p class="desc">面向高校校园的公民科学平台：同学拍照上报，AI 识别候选物种并给出置信度，专家复核后汇入校园生物多样性本底数据，让每一次观察都有据可查。</p>

        <div class="feature-list">
          <div class="feat" v-for="f in feats" :key="f.t">
            <div class="feat-ico">{{ f.i }}</div>
            <div>
              <b>{{ f.t }}</b>
              <span>{{ f.d }}</span>
            </div>
          </div>
        </div>

        <div class="brand-foot">
          <span>已收录物种 <b>47</b> 种</span><span class="dot"></span>
          <span>观测记录 <b>1,860</b> 条</span><span class="dot"></span>
          <span>AI 辅助识别 <b>Top-3</b></span>
        </div>
        <div class="leaf leaf-1"></div>
        <div class="leaf leaf-2"></div>
      </div>

      <!-- 右侧表单区 -->
      <div class="login-form">
        <div class="form-head">
          <h2>欢迎回来</h2>
          <p>登录后即可上报观测、参与审核与体验 AI 能力</p>
        </div>

        <div class="mode-switch">
          <button type="button" :class="{ on: loginMode === 'pwd' }" @click="loginMode = 'pwd'">账号密码登录</button>
          <button type="button" :class="{ on: loginMode === 'qr' }" @click="loginMode = 'qr'">手机扫码登录</button>
        </div>

        <div v-if="loginMode === 'qr'" class="qr-box">
          <QrLoginPanel @success="onQrAuth" />
          <p class="hint muted small" style="margin-top: 8px; text-align:center">打开已登录的虫鸣鸟迹手机 App「扫一扫」，确认后免账号密码登录电脑端</p>
        </div>

        <el-form v-show="loginMode === 'pwd'" ref="formRef" :model="form" :rules="rules" label-position="top" size="large" @keyup.enter="submit">
          <el-form-item label="账号" prop="username">
            <el-input v-model.trim="form.username" placeholder="请输入账号" :prefix-icon="User" clearable autocomplete="username" />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input v-model="form.password" type="password" placeholder="请输入密码" :prefix-icon="Lock" show-password autocomplete="current-password" />
          </el-form-item>
          <el-form-item v-if="captchaEnabled" label="验证码" prop="captchaCode">
            <div class="cap-row">
              <el-input v-model.trim="form.captchaCode" placeholder="请输入算式结果" :prefix-icon="Key" maxlength="4" />
              <div class="cap-img" title="点击刷新验证码" @click="loadCaptcha">
                <img v-if="captcha.image" :src="captcha.image" alt="验证码" />
                <span v-else class="muted small">加载中…</span>
              </div>
            </div>
          </el-form-item>

          <el-button type="primary" class="submit-btn" :loading="loading" @click="submit">登 录</el-button>
        </el-form>

        <div class="form-links">
          <span class="muted small">还没有账号？</span>
          <el-link type="primary" :underline="false" @click="regVisible = true">注册观测员账号</el-link>
        </div>

        <template v-if="demoMode">
          <div class="divider"><span>演示环境 · 一键体验不同角色</span></div>
          <div class="demo-row">
            <button class="demo-btn admin" :disabled="loading" @click="demo('ADMIN')">
              <b>管理员</b><span>黄志锐 · 全平台管理</span>
            </button>
            <button class="demo-btn expert" :disabled="loading" @click="demo('EXPERT')">
              <b>审核专家</b><span>魏东篱 · 审核工作台</span>
            </button>
            <button class="demo-btn user" :disabled="loading" @click="demo('USER')">
              <b>观测员</b><span>项泓泽 · 上报与问答</span>
            </button>
          </div>
          <p class="hint muted small">演示账号默认密码 123456；一键体验通过 /api/auth/demo-login 获取令牌，仅演示环境开启。</p>
        </template>
      </div>
    </div>

    <!-- 注册弹窗 -->
    <el-dialog v-model="regVisible" title="注册观测员账号" width="440px" :close-on-click-modal="false">
      <el-form ref="regRef" :model="reg" :rules="regRules" label-width="80px">
        <el-form-item label="账号" prop="username"><el-input v-model.trim="reg.username" placeholder="4~20 位，字母开头，可含数字下划线" /></el-form-item>
        <el-form-item label="昵称" prop="nickname"><el-input v-model.trim="reg.nickname" placeholder="2~16 个字符，将展示在观测记录中" /></el-form-item>
        <el-form-item label="邮箱" prop="email"><el-input v-model.trim="reg.email" placeholder="选填，用于接收审核结果通知" /></el-form-item>
        <el-form-item label="密码" prop="password"><el-input v-model="reg.password" type="password" show-password placeholder="6~20 位，需同时包含字母和数字" /></el-form-item>
        <el-form-item label="确认密码" prop="confirm"><el-input v-model="reg.confirm" type="password" show-password placeholder="请再次输入密码" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="regVisible = false">取消</el-button>
        <el-button type="primary" :loading="regLoading" @click="submitReg">注册并登录</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Key } from '@element-plus/icons-vue'
import { authApi, publicApi } from '@/api'
import { useUserStore } from '@/stores/user'
import QrLoginPanel from '@/components/QrLoginPanel.vue'

const router = useRouter()
const route = useRoute()
const store = useUserStore()
const loginMode = ref('pwd')

const feats = [
  { i: '📷', t: '拍照即上报', d: '手机或电脑上传照片，自动带入时间、区域与 AI 候选' },
  { i: '🤖', t: '端侧图像识别', d: 'ONNX Runtime + MobileNetV2，本地推理给出 Top-3 候选' },
  { i: '🧠', t: '大模型助手', d: '物种科普、描述润色、审核建议与生态周报，全部本地部署' },
  { i: '📊', t: '数据大屏', d: '观测趋势、类群结构、区域分布与 AI 准确率一屏总览' }
]

const formRef = ref()
const loading = ref(false)
const captchaEnabled = ref(true)
const demoMode = ref(false)
const captcha = reactive({ captchaId: '', image: '', tip: '' })
const form = reactive({ username: '', password: '', captchaCode: '', captchaId: '' })

const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
  captchaCode: [{ required: true, message: '请输入验证码', trigger: 'blur' }]
}

async function loadCaptcha() {
  try {
    const r = await authApi.captcha()
    captcha.captchaId = r.data.captchaId
    captcha.image = r.data.image
    captcha.tip = r.data.tip
  } catch (e) { /* 验证码加载失败时保持旧图 */ }
}

async function onQrAuth(auth) {
  store.setAuth(auth)
  await afterLogin()
}

async function afterLogin() {
  ElMessage.success(`欢迎回来，${store.name}`)
  const redirect = route.query.redirect
  router.replace(typeof redirect === 'string' && redirect.startsWith('/') ? redirect : '/dashboard')
}

async function submit() {
  await formRef.value.validate()
  if (captchaEnabled.value && !form.captchaCode) { ElMessage.warning('请输入验证码'); return }
  loading.value = true
  try {
    await store.login({ username: form.username, password: form.password, captchaId: captcha.captchaId, captchaCode: form.captchaCode })
    await afterLogin()
  } catch (e) {
    form.captchaCode = ''
    if (captchaEnabled.value) loadCaptcha()
  } finally {
    loading.value = false
  }
}

async function demo(role) {
  loading.value = true
  try {
    await store.demoLogin(role)
    await afterLogin()
  } catch (e) {
    ElMessage.error(e?.msg || '演示登录失败')
  } finally {
    loading.value = false
  }
}

// -------- 注册
const regVisible = ref(false)
const regLoading = ref(false)
const regRef = ref()
const reg = reactive({ username: '', nickname: '', email: '', password: '', confirm: '' })
const regRules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }, { pattern: /^[a-zA-Z][a-zA-Z0-9_]{3,19}$/, message: '4~20 位，字母开头，可含数字下划线', trigger: 'blur' }],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }, { min: 2, max: 16, message: '昵称长度 2~16 个字符', trigger: 'blur' }],
  email: [{ pattern: /^[\w.+-]+@[\w-]+(\.[\w-]+)+$/, message: '邮箱格式不正确', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }, { pattern: /^(?=.*[A-Za-z])(?=.*\d).{6,20}$/, message: '6~20 位，需同时包含字母和数字', trigger: 'blur' }],
  confirm: [{ validator: (r, v, cb) => (v === reg.password ? cb() : cb(new Error('两次输入的密码不一致'))), trigger: 'blur' }]
}
async function submitReg() {
  await regRef.value.validate()
  regLoading.value = true
  try {
    const r = await authApi.register({ username: reg.username, nickname: reg.nickname, email: reg.email, password: reg.password })
    store.setAuth(r.data)
    regVisible.value = false
    await afterLogin()
  } catch (e) { /* 错误提示已由拦截器弹出 */ } finally {
    regLoading.value = false
  }
}

onMounted(async () => {
  try {
    const r = await publicApi.config()
    captchaEnabled.value = r.data.captchaEnabled !== false
    demoMode.value = r.data.demoMode === true
  } catch (e) { /* ignore */ }
  if (captchaEnabled.value) loadCaptcha()
  // 演示环境默认填入管理员账号，便于快速演示（密码仍由用户输入）
  if (demoMode.value) { form.username = 'admin'; form.password = '123456' }
})
</script>

<style scoped>
.login-brand { position: relative; display: flex; flex-direction: column; }
.brand-top { display: flex; align-items: center; gap: 12px; margin-bottom: 34px; }
.logo-badge { width: 44px; height: 44px; display: flex; align-items: center; justify-content: center; border-radius: 12px; background: rgba(255, 255, 255, .10); }
.logo-name { font-size: 22px; font-weight: 800; letter-spacing: 4px; }
.logo-sub { font-size: 11px; color: #a9d3c0; margin-top: 2px; letter-spacing: .3px; }
.login-brand h1 { font-size: 30px; line-height: 1.36; margin: 0 0 16px; font-weight: 800; letter-spacing: 1px; }
.desc { font-size: 13.5px; line-height: 1.85; color: #cfe7db; margin: 0 0 26px; }
.feature-list { display: grid; gap: 14px; }
.feat { display: flex; gap: 12px; align-items: flex-start; }
.feat-ico { width: 36px; height: 36px; border-radius: 10px; background: rgba(255, 255, 255, .10); display: flex; align-items: center; justify-content: center; font-size: 17px; flex-shrink: 0; }
.feat b { display: block; font-size: 14px; margin-bottom: 2px; }
.feat span { font-size: 12px; color: #b9d8ca; line-height: 1.6; }
.brand-foot { margin-top: auto; padding-top: 26px; display: flex; align-items: center; gap: 10px; font-size: 12px; color: #b9d8ca; position: relative; z-index: 2; }
.brand-foot b { color: #fff; font-size: 14px; }
.brand-foot .dot { width: 4px; height: 4px; border-radius: 50%; background: #7fc7a6; }
.leaf { position: absolute; border-radius: 0 100% 0 100%; background: linear-gradient(135deg, rgba(217, 242, 196, .20), rgba(217, 242, 196, 0)); }
.leaf-1 { width: 190px; height: 190px; right: -40px; top: -30px; transform: rotate(18deg); }
.leaf-2 { width: 130px; height: 130px; right: 70px; bottom: 40px; transform: rotate(-24deg); background: linear-gradient(135deg, rgba(244, 201, 93, .18), rgba(244, 201, 93, 0)); }

.form-head h2 { margin: 0 0 6px; font-size: 24px; font-weight: 800; }
.form-head p { margin: 0 0 16px; color: var(--ct-ink-3); font-size: 13px; }
.mode-switch { display: flex; background: #f1f6f3; border-radius: 10px; padding: 4px; margin-bottom: 16px; }
.mode-switch button { flex: 1; border: none; background: transparent; padding: 8px 0; border-radius: 8px; cursor: pointer; font-size: 13px; color: #5c6f65; font-family: inherit; transition: all .15s; }
.mode-switch button.on { background: #fff; color: #1f7a5a; font-weight: 700; box-shadow: 0 2px 8px rgba(20,80,60,.08); }
.qr-box { padding: 2px 0 6px; }
.cap-row { display: flex; gap: 10px; width: 100%; }
.cap-row .el-input { flex: 1; }
.cap-img { width: 116px; height: 40px; border-radius: 8px; overflow: hidden; border: 1px solid var(--ct-line); cursor: pointer; display: flex; align-items: center; justify-content: center; background: #f0f8f4; flex-shrink: 0; }
.cap-img img { width: 100%; height: 100%; display: block; }
.submit-btn { width: 100%; height: 44px; font-size: 15px; font-weight: 700; letter-spacing: 4px; margin-top: 4px; background: linear-gradient(135deg, #1f7a5a, #2f9e6e); border: none; }
.form-links { display: flex; justify-content: center; gap: 6px; margin-top: 14px; align-items: center; }
.divider { display: flex; align-items: center; gap: 10px; margin: 22px 0 12px; color: var(--ct-ink-3); font-size: 12px; }
.divider::before, .divider::after { content: ''; flex: 1; height: 1px; background: var(--ct-line); }
.demo-row { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.demo-btn { border: 1px solid var(--ct-line); background: #fff; border-radius: 12px; padding: 10px 6px; cursor: pointer; text-align: center; transition: all .15s; font-family: inherit; }
.demo-btn b { display: block; font-size: 13px; margin-bottom: 2px; }
.demo-btn span { font-size: 11px; color: var(--ct-ink-3); }
.demo-btn:hover { transform: translateY(-1px); box-shadow: 0 6px 16px rgba(20, 80, 60, .10); border-color: #9fd3bd; }
.demo-btn.admin b { color: #c0392b; }
.demo-btn.expert b { color: #c07a12; }
.demo-btn.user b { color: #1f7a5a; }
.demo-btn:disabled { opacity: .6; cursor: not-allowed; }
.hint { margin: 10px 0 0; line-height: 1.6; }
</style>
