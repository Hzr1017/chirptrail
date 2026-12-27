<template>
  <div class="page-plain act-detail" v-if="a">
    <div class="cover">
      <img class="img" :src="imgUrl(a.cover)" alt="" @error="coverErr" />
      <div class="cover-mask"></div>
      <button class="back" @click="goBack">‹</button>
      <span class="status" :class="a.status">{{ statusCn(a.status) }}</span>
    </div>

    <div class="body">
      <section class="card">
        <h1>{{ a.title }}</h1>
        <div class="tags">
          <span class="chip gold">完成签到 +{{ a.points || 0 }} 积分</span>
          <span class="chip" :class="{ red: full }">{{ a.signedCount ?? a.signupCount ?? 0 }} / {{ a.quota || 0 }} 人已报名</span>
          <span v-if="a.mySignup === 2" class="chip">✓ 已签到</span>
          <span v-else-if="a.mySignup === 1" class="chip gold">已报名</span>
        </div>
        <div class="quota-bar"><i :style="{ width: Math.min(100, Math.round((a.signedCount ?? a.signupCount ?? 0) * 100 / Math.max(1, a.quota || 1))) + '%' }"></i></div>
        <div class="info-list">
          <div class="info"><span>🕘 活动时间</span><b>{{ fmt(a.startTime) }} ~ {{ fmt(a.endTime).slice(5) }}</b></div>
          <div class="info"><span>⏰ 报名截止</span><b>{{ fmt(a.signupDeadline) }}</b></div>
          <div class="info"><span>📍 活动地点</span><b>{{ a.regionName || '校园集合' }}</b></div>
          <div class="info"><span>👥 主办方</span><b>{{ a.organizer || '学生会' }}</b></div>
        </div>
      </section>

      <section class="card">
        <h3>活动介绍</h3>
        <p class="desc">{{ a.description }}</p>
      </section>

      <section class="card tip-card">
        <h3>报名须知</h3>
        <ul>
          <li>请在报名截止前完成报名，名额有限先到先得。</li>
          <li>活动进行中到达现场后点击「签到」，签到成功即可获得积分奖励。</li>
          <li>如无法参加请及时取消报名，把名额留给其他同学。</li>
          <li>活动期间请遵守观察公约：{{ config?.observeRules || '不采摘、不捕捉、不投喂、不打扰。' }}</li>
        </ul>
      </section>

      <div class="actions">
        <template v-if="a.mySignup === 0">
          <button class="btn-grad" :disabled="!canSignup || busy" @click="openSignup">{{ signupBtnText }}</button>
        </template>
        <template v-else>
          <button v-if="a.mySignup === 1 && a.status === 'ONGOING'" class="btn-grad btn-gold" :disabled="busy" @click="checkin">📍 到场签到</button>
          <button v-if="a.mySignup === 1" class="btn-grad btn-plain" :disabled="busy" @click="cancel">取消报名</button>
          <div v-if="a.mySignup === 2" class="done-box">🎉 你已签到完成，积分奖励已发放到账户</div>
        </template>
      </div>
    </div>

    <!-- 报名弹层 -->
    <van-popup v-model:show="showSignup" position="bottom" round>
      <div class="sheet">
        <div class="sheet-title">报名参加「{{ a.title }}」</div>
        <div class="f-label">报名备注（选填）</div>
        <van-field v-model="remark" type="textarea" rows="3" maxlength="100" show-word-limit placeholder="例如：自带相机，想重点学习观鸟" />
        <button class="btn-grad" style="margin-top:16px" :disabled="busy" @click="signup">{{ busy ? '提交中…' : '确认报名' }}</button>
      </div>
    </van-popup>
  </div>
  <div v-else class="page-plain" style="padding-top:80px"><div class="empty-box"><van-loading size="22" /></div></div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showSuccessToast, showToast } from 'vant'
import http from '../api'
import { imgUrl, fmt } from '../store'

const route = useRoute()
const router = useRouter()
const a = ref(null)
const config = ref(null)
const showSignup = ref(false)
const remark = ref('')
const busy = ref(false)

const statusCn = (s) => ({ DRAFT: '草稿', SIGNUP: '报名中', ONGOING: '进行中', FINISHED: '已结束' }[s] || s)
const full = computed(() => a.value && Number(a.value.signedCount ?? a.value.signupCount ?? 0) >= Number(a.value.quota || 0))
const canSignup = computed(() => a.value && a.value.status === 'SIGNUP' && !full.value)
const signupBtnText = computed(() => {
  if (!a.value) return '报名'
  if (a.value.status === 'DRAFT') return '活动尚未发布'
  if (a.value.status === 'ONGOING') return '活动进行中，报名已结束'
  if (a.value.status === 'FINISHED') return '活动已结束'
  if (full.value) return '名额已满'
  return '立即报名'
})

function coverErr(e) { e.target.style.opacity = 0 }
function goBack() {
  if (window.history.length > 1) router.back()
  else router.replace('/activities')
}
async function load() {
  try {
    const r = await http.get(`/api/activity/${route.params.id}`, { silent: true })
    a.value = r.data
  } catch (e) { showToast(e?.msg || '活动不存在'); setTimeout(goBack, 800) }
}
function openSignup() {
  if (!canSignup.value) { showToast(signupBtnText.value); return }
  remark.value = ''
  showSignup.value = true
}
async function signup() {
  busy.value = true
  try {
    await http.post(`/api/activity/${a.value.id}/signup`, { remark: remark.value.trim() }, { silent: true })
    showSuccessToast('报名成功')
    showSignup.value = false
    await load()
  } catch (e) { showToast(e?.msg || '报名失败') } finally { busy.value = false }
}
async function cancel() {
  try {
    await showConfirmDialog({ title: '取消报名', message: '确定要取消报名吗？' })
  } catch (e) { return }
  busy.value = true
  try {
    await http.delete(`/api/activity/${a.value.id}/signup`, { silent: true })
    showSuccessToast('已取消报名')
    await load()
  } catch (e) { showToast(e?.msg || '取消失败') } finally { busy.value = false }
}
async function checkin() {
  busy.value = true
  try {
    await http.put(`/api/activity/${a.value.id}/checkin`, {}, { silent: true })
    showSuccessToast('签到成功，积分已到账')
    await load()
  } catch (e) { showToast(e?.msg || '签到失败') } finally { busy.value = false }
}

onMounted(() => {
  load()
  http.get('/api/public/config', { silent: true }).then((r) => { config.value = r.data }).catch(() => {})
})
</script>

<style scoped>
.act-detail { background: var(--bg); min-height: 100vh; padding-bottom: 30px; }
.cover { position: relative; height: 210px; background: linear-gradient(150deg, #103c2e, #2c8c68); overflow: hidden; }
.cover .img { width: 100%; height: 100%; object-fit: cover; }
.cover-mask { position: absolute; inset: 0; background: linear-gradient(180deg, rgba(8, 30, 22, .3), transparent 45%, rgba(8, 30, 22, .35)); }
.back { position: absolute; left: 14px; top: 14px; width: 36px; height: 36px; border-radius: 50%; border: none; background: rgba(0, 0, 0, .35); color: #fff; font-size: 24px; line-height: 32px; backdrop-filter: blur(6px); }
.status { position: absolute; right: 14px; top: 18px; padding: 4px 12px; border-radius: 12px; font-size: 12px; font-weight: 700; color: #fff; background: #7d8f87; }
.status.SIGNUP { background: #2f9e6e; } .status.ONGOING { background: #e8a93a; color: #3c2b00; }
.body { padding: 0 14px; margin-top: -14px; position: relative; z-index: 2; }
.card { margin-bottom: 12px; }
h1 { margin: 4px 0 10px; font-size: 19px; line-height: 1.4; }
.tags { display: flex; flex-wrap: wrap; gap: 6px; }
.quota-bar { height: 7px; border-radius: 4px; background: #edf3ef; overflow: hidden; margin: 12px 0 12px; }
.quota-bar i { display: block; height: 100%; border-radius: 4px; background: linear-gradient(90deg, #9ad6bd, #1f7a5a); }
.info-list { display: flex; flex-direction: column; gap: 9px; }
.info { display: flex; justify-content: space-between; gap: 12px; font-size: 13px; }
.info span { color: var(--ink3); flex: none; }
.info b { font-weight: 600; text-align: right; }
h3 { margin: 0 0 8px; font-size: 14.5px; }
.desc { margin: 0; font-size: 13.5px; line-height: 1.8; color: var(--ink2); white-space: pre-wrap; }
.tip-card { background: #f8fbf9; }
.tip-card ul { margin: 0; padding-left: 18px; }
.tip-card li { font-size: 12.5px; color: var(--ink2); line-height: 1.85; }
.actions { margin-top: 16px; display: flex; flex-direction: column; gap: 10px; }
.btn-grad:disabled { opacity: .5; }
.done-box { text-align: center; padding: 13px; border-radius: 14px; background: #eaf7ef; color: var(--g); font-size: 13.5px; font-weight: 700; }
</style>
