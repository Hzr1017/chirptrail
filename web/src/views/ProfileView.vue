<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>个人中心</h2>
        <p>维护个人资料、修改登录密码、查看收藏的物种与提交过的反馈</p>
      </div>
    </div>

    <div class="pf-grid">
      <!-- 左：名片 -->
      <div class="card pf-card">
        <div class="pf-banner">
          <div class="pf-ava-wrap" @click="chooseAvatar" title="点击更换头像">
            <UserAvatar :user="me" :size="84" />
            <div class="pf-ava-mask"><el-icon :size="20"><Camera /></el-icon></div>
          </div>
          <input ref="avaInput" type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onAvatar" />
        </div>
        <div class="pf-name">{{ me.nickname }}</div>
        <div class="pf-sub muted">@{{ me.username }} · {{ ROLE_MAP[me.role]?.text }}</div>
        <p class="pf-bio">{{ me.bio || '这位观测员还没有填写个人简介～' }}</p>
        <div class="pf-stats">
          <div><b>{{ me.points ?? 0 }}</b><span>积分</span></div>
          <div><b>{{ favs.length }}</b><span>收藏物种</span></div>
          <div><b>{{ myStats.total ?? 0 }}</b><span>观测记录</span></div>
        </div>
        <div class="pf-info">
          <div><span class="muted"><el-icon><Message /></el-icon> 邮箱</span><b>{{ me.email || '未填写' }}</b></div>
          <div><span class="muted"><el-icon><Iphone /></el-icon> 手机</span><b>{{ me.phone || '未填写' }}</b></div>
          <div><span class="muted"><el-icon><Calendar /></el-icon> 加入时间</span><b>{{ fmtDate(me.createTime) }}</b></div>
          <div><span class="muted"><el-icon><Clock /></el-icon> 最近登录</span><b>{{ me.lastLoginTime ? fmtDateTime(me.lastLoginTime) : '—' }}</b></div>
        </div>
      </div>

      <!-- 右：内容 -->
      <div class="card pf-main">
        <el-tabs v-model="tab">
          <el-tab-pane label="基本资料" name="profile">
            <el-form ref="pfRef" :model="pf" :rules="pfRules" label-width="86px" style="max-width: 560px; margin-top: 8px">
              <el-form-item label="账号"><el-input :model-value="me.username" disabled /></el-form-item>
              <el-form-item label="昵称" prop="nickname"><el-input v-model.trim="pf.nickname" maxlength="16" show-word-limit /></el-form-item>
              <el-form-item label="邮箱" prop="email"><el-input v-model.trim="pf.email" placeholder="用于接收审核通知" /></el-form-item>
              <el-form-item label="手机" prop="phone"><el-input v-model.trim="pf.phone" placeholder="11 位手机号" /></el-form-item>
              <el-form-item label="个人简介"><el-input v-model="pf.bio" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="介绍一下你的观察兴趣吧" /></el-form-item>
              <el-form-item><el-button type="primary" :loading="saving" @click="saveProfile">保存资料</el-button></el-form-item>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="修改密码" name="password">
            <el-form ref="pwdRef" :model="pwd" :rules="pwdRules" label-width="92px" style="max-width: 480px; margin-top: 8px">
              <el-form-item label="原密码" prop="oldPassword"><el-input v-model="pwd.oldPassword" type="password" show-password placeholder="请输入当前密码" /></el-form-item>
              <el-form-item label="新密码" prop="newPassword"><el-input v-model="pwd.newPassword" type="password" show-password placeholder="6~20 位，需同时包含字母和数字" /></el-form-item>
              <el-form-item label="确认新密码" prop="confirm"><el-input v-model="pwd.confirm" type="password" show-password placeholder="请再次输入新密码" /></el-form-item>
              <el-form-item><el-button type="primary" :loading="saving" @click="savePwd">修改密码</el-button><span class="muted small" style="margin-left: 12px">修改成功后需重新登录</span></el-form-item>
            </el-form>
          </el-tab-pane>

          <el-tab-pane :label="`我的收藏（${favs.length}）`" name="fav">
            <div v-if="favs.length" class="fav-grid">
              <div class="fav-card" v-for="s in favs" :key="s.id" @click="router.push('/species')">
                <div class="fav-cover cover-box"><img class="thumb" :src="imgUrl(s.coverImage)" alt="" @error="onImgErr" /></div>
                <b>{{ s.nameCn }}</b><span class="muted small">{{ s.category }} · {{ s.family || '—' }}</span>
              </div>
            </div>
            <el-empty v-else description="还没有收藏物种，去物种图鉴看看吧" :image-size="88" />
          </el-tab-pane>

          <el-tab-pane :label="`我的反馈（${feedbacks.length}）`" name="fb">
            <div class="fb-form">
              <h4>提交新反馈</h4>
              <div class="fb-row">
                <el-select v-model="fb.type" style="width: 130px"><el-option v-for="(v, k) in FEEDBACK_TYPES" :key="k" :label="v" :value="k" /></el-select>
                <div class="rate"><span class="muted small">评分</span><el-rate v-model="fb.rating" /></div>
              </div>
              <el-input v-model="fb.content" type="textarea" :rows="3" maxlength="500" show-word-limit placeholder="说说你的使用感受、功能建议或遇到的问题（5~500 字）" />
              <el-button type="primary" :loading="fbSending" @click="submitFb">提交反馈</el-button>
            </div>
            <div class="fb-mine">
              <div class="fb-item" v-for="f in feedbacks" :key="f.id">
                <div class="fb-top"><el-tag size="small" effect="plain" round>{{ FEEDBACK_TYPES[f.type] || f.type }}</el-tag><el-rate :model-value="f.rating" disabled size="small" /><span class="grow"></span><el-tag size="small" :type="f.status === 1 ? 'success' : 'warning'" effect="light" round>{{ f.status === 1 ? '已回复' : '待处理' }}</el-tag><span class="muted small">{{ fmtDateTime(f.createTime) }}</span></div>
                <p class="fb-c">{{ f.content }}</p>
                <div v-if="f.reply" class="fb-reply"><b>官方回复：</b>{{ f.reply }}</div>
              </div>
              <el-empty v-if="!feedbacks.length" description="还没有提交过反馈" :image-size="72" />
            </div>
          </el-tab-pane>
        </el-tabs>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import UserAvatar from '@/components/UserAvatar.vue'
import { authApi, feedbackApi, fileApi, obsApi, speciesApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { imgUrl, fmtDate, fmtDateTime, ROLE_MAP, FEEDBACK_TYPES } from '@/utils/format'

const router = useRouter()
const store = useUserStore()
const me = ref({ ...store.user })
const tab = ref('profile')
const saving = ref(false)
const avaInput = ref()
const favs = ref([])
const feedbacks = ref([])
const myStats = ref({})

const pfRef = ref()
const pf = reactive({ nickname: me.value.nickname || '', email: me.value.email || '', phone: me.value.phone || '', bio: me.value.bio || '' })
const pfRules = {
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }, { min: 2, max: 16, message: '昵称长度 2~16 个字符', trigger: 'blur' }],
  email: [{ pattern: /^[\w.+-]+@[\w-]+(\.[\w-]+)+$/, message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
}
const pwdRef = ref()
const pwd = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [{ required: true, message: '请输入新密码', trigger: 'blur' }, { pattern: /^(?=.*[A-Za-z])(?=.*\d).{6,20}$/, message: '6~20 位，需同时包含字母和数字', trigger: 'blur' }],
  confirm: [{ validator: (r, v, cb) => (v === pwd.newPassword ? cb() : cb(new Error('两次输入的密码不一致'))), trigger: 'blur' }]
}
const fb = reactive({ type: 'EVAL', rating: 5, content: '' })
const fbSending = ref(false)

function onImgErr(e) { e.target.style.visibility = 'hidden' }
function chooseAvatar() { avaInput.value?.click() }
async function onAvatar(e) {
  const f = e.target.files?.[0]
  e.target.value = ''
  if (!f) return
  try {
    const up = await fileApi.upload(f)
    await authApi.updateAvatar(up.data.path)
    ElMessage.success('头像已更新')
    await store.refreshMe()
    me.value = { ...store.user }
  } catch (err) { /* ignore */ }
}
async function saveProfile() {
  await pfRef.value.validate()
  saving.value = true
  try {
    await authApi.updateProfile({ ...pf })
    await store.refreshMe()
    me.value = { ...store.user }
    ElMessage.success('资料已保存')
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function savePwd() {
  await pwdRef.value.validate()
  saving.value = true
  try {
    await authApi.changePassword({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码修改成功，请重新登录')
    setTimeout(() => { store.logout(); router.push('/login') }, 800)
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function submitFb() {
  if (fb.content.trim().length < 5) { ElMessage.warning('请至少输入 5 个字的反馈内容'); return }
  fbSending.value = true
  try {
    await feedbackApi.submit({ ...fb, content: fb.content.trim() })
    ElMessage.success('感谢您的反馈')
    fb.content = ''
    loadMy()
  } catch (e) { /* ignore */ } finally { fbSending.value = false }
}
async function loadMy() {
  try { const r = await feedbackApi.my(); feedbacks.value = r.data || [] } catch (e) { /* ignore */ }
  try { const r = await speciesApi.favorites(); favs.value = r.data || [] } catch (e) { /* ignore */ }
  try { const r = await obsApi.myStats(); myStats.value = r.data || {} } catch (e) { /* ignore */ }
}

onMounted(loadMy)
</script>

<style scoped>
.pf-grid { display: grid; grid-template-columns: 330px 1fr; gap: 16px; align-items: start; }
.pf-card { text-align: center; padding: 0 0 18px; overflow: hidden; }
.pf-banner { height: 92px; background: linear-gradient(120deg, #0f3b2d, #1b6b50 55%, #2c8c68); margin-bottom: 48px; position: relative; }
.pf-ava-wrap { position: absolute; left: 50%; bottom: -42px; transform: translateX(-50%); width: 86px; height: 86px; border-radius: 50%; border: 3px solid #fff; overflow: hidden; cursor: pointer; box-shadow: 0 6px 16px rgba(15, 60, 45, .22); }
.pf-ava-mask { position: absolute; inset: 0; background: rgba(0, 0, 0, .42); color: #fff; display: flex; align-items: center; justify-content: center; opacity: 0; transition: opacity .15s; border-radius: 50%; }
.pf-ava-wrap:hover .pf-ava-mask { opacity: 1; }
.pf-name { font-size: 19px; font-weight: 800; }
.pf-sub { font-size: 12.5px; margin-top: 2px; }
.pf-bio { margin: 10px 22px 14px; font-size: 12.5px; color: var(--ct-ink-2); line-height: 1.7; }
.pf-stats { display: grid; grid-template-columns: repeat(3, 1fr); margin: 0 16px 14px; background: var(--ct-green-soft); border-radius: 12px; padding: 10px 0; }
.pf-stats b { display: block; font-size: 19px; font-weight: 800; color: var(--ct-green-dark); }
.pf-stats span { font-size: 11.5px; color: var(--ct-ink-3); }
.pf-info { padding: 0 20px; display: flex; flex-direction: column; gap: 9px; text-align: left; }
.pf-info > div { display: flex; justify-content: space-between; gap: 10px; font-size: 12.5px; }
.pf-info span { display: inline-flex; align-items: center; gap: 4px; }
.pf-info b { font-weight: 600; text-align: right; word-break: break-all; }

.pf-main { min-height: 520px; }
.fav-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.fav-card { border: 1px solid var(--ct-line); border-radius: 12px; overflow: hidden; cursor: pointer; padding-bottom: 8px; text-align: center; transition: all .15s; }
.fav-card:hover { box-shadow: 0 8px 18px rgba(20, 80, 60, .10); transform: translateY(-2px); }
.fav-cover { height: 100px; margin-bottom: 6px; }
.fav-card b { display: block; font-size: 13.5px; }
.fav-card span { display: block; }
.fb-form { background: var(--ct-green-soft); border-radius: 14px; padding: 14px 16px; display: flex; flex-direction: column; gap: 10px; margin-bottom: 16px; max-width: 680px; }
.fb-form h4 { margin: 0; font-size: 14px; }
.fb-row { display: flex; align-items: center; gap: 14px; }
.rate { display: flex; align-items: center; gap: 6px; }
.fb-mine { display: flex; flex-direction: column; gap: 10px; }
.fb-item { border: 1px solid var(--ct-line); border-radius: 12px; padding: 10px 12px; }
.fb-top { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.fb-top .grow { flex: 1; }
.fb-c { margin: 6px 0 0; font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.fb-reply { margin-top: 6px; background: var(--ct-green-soft); border-radius: 8px; padding: 6px 10px; font-size: 12.5px; line-height: 1.7; color: #2c463c; }
@media (max-width: 1100px) { .pf-grid { grid-template-columns: 1fr; } .fav-grid { grid-template-columns: repeat(3, 1fr); } }
</style>
