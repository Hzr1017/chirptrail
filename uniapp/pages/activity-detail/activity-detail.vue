<template>
  <view class="page-plain act-detail" v-if="a">
    <view class="cover">
      <image class="img" :src="imgUrl(a.cover)" mode="aspectFill" />
      <view class="cover-mask"></view>
      <view class="back" @click="goBack"><text>‹</text></view>
      <text class="status" :class="a.status">{{ statusCn(a.status) }}</text>
    </view>

    <view class="body">
      <view class="card">
        <text class="act-h1">{{ a.title }}</text>
        <view class="tags">
          <text class="chip gold">完成签到 +{{ a.points || 0 }} 积分</text>
          <text class="chip" :class="{ red: full }">{{ a.signedCount ?? a.signupCount ?? 0 }} / {{ a.quota || 0 }} 人已报名</text>
          <text v-if="a.mySignup === 2" class="chip">✓ 已签到</text>
          <text v-else-if="a.mySignup === 1" class="chip gold">已报名</text>
        </view>
        <view class="quota-bar"><view class="quota-in" :style="{ width: Math.min(100, Math.round((a.signedCount ?? a.signupCount ?? 0) * 100 / Math.max(1, a.quota || 1))) + '%' }"></view></view>
        <view class="info-list">
          <view class="info"><text class="k">🕘 活动时间</text><text class="v">{{ fmt(a.startTime) }} ~ {{ fmt(a.endTime).slice(5) }}</text></view>
          <view class="info"><text class="k">⏰ 报名截止</text><text class="v">{{ fmt(a.signupDeadline) }}</text></view>
          <view class="info"><text class="k">📍 活动地点</text><text class="v">{{ a.regionName || '校园集合' }}</text></view>
          <view class="info"><text class="k">👥 主办方</text><text class="v">{{ a.organizer || '学生会' }}</text></view>
        </view>
      </view>

      <view class="card">
        <text class="h3">活动介绍</text>
        <text class="desc">{{ a.description }}</text>
      </view>

      <view class="card tip-card">
        <text class="h3">报名须知</text>
        <view class="tip-li">· 请在报名截止前完成报名，名额有限先到先得。</view>
        <view class="tip-li">· 活动进行中到达现场后点击「签到」，签到成功即可获得积分奖励。</view>
        <view class="tip-li">· 如无法参加请及时取消报名，把名额留给其他同学。</view>
        <view class="tip-li">· 活动期间请遵守观察公约：{{ (config && config.observeRules) || '不采摘、不捕捉、不投喂、不打扰。' }}</view>
      </view>

      <view class="actions">
        <template v-if="a.mySignup === 0">
          <view class="btn-grad" :class="{ disabled: !canSignup || busy }" @click="openSignup">{{ signupBtnText }}</view>
        </template>
        <template v-else>
          <view v-if="a.mySignup === 1 && a.status === 'ONGOING'" class="btn-grad btn-gold" :class="{ disabled: busy }" @click="checkin">📍 到场签到</view>
          <view v-if="a.mySignup === 1" class="btn-grad btn-plain" :class="{ disabled: busy }" @click="cancel">取消报名</view>
          <view v-if="a.mySignup === 2" class="done-box">🎉 你已签到完成，积分奖励已发放到账户</view>
        </template>
      </view>
    </view>

    <!-- 报名弹层 -->
    <view class="mask" v-if="showSignup" @click="showSignup = false">
      <view class="sheet" @click.stop>
        <view class="sheet-title">报名参加「{{ a.title }}」</view>
        <view class="f-label">报名备注（选填）</view>
        <textarea class="field-area" v-model="remark" maxlength="100" placeholder="例如：自带相机，想重点学习观鸟" placeholder-style="color:#9fb0a8" />
        <view class="btn-grad" style="margin-top:16px" :class="{ disabled: busy }" @click="signup">{{ busy ? '提交中…' : '确认报名' }}</view>
      </view>
    </view>
  </view>
  <view v-else class="page-plain" style="padding-top:80px"><view class="empty-box">加载中…</view></view>
</template>

<script setup>
import { computed, ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import http from '../../common/http'
import { imgUrl, fmt } from '../../common/store'
import { back, confirm, okToast, toast } from '../../common/nav'

const a = ref(null)
const config = ref(null)
const showSignup = ref(false)
const remark = ref('')
const busy = ref(false)
let actId = 0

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

function goBack() { back('/pages/activities/activities') }
async function load() {
  try {
    const r = await http.get(`/api/activity/${actId}`, { silent: true })
    a.value = r.data
  } catch (e) { toast((e && e.msg) || '活动不存在'); setTimeout(goBack, 800) }
}
function openSignup() {
  if (!canSignup.value) { toast(signupBtnText.value); return }
  remark.value = ''
  showSignup.value = true
}
async function signup() {
  if (busy.value) return
  busy.value = true
  try {
    await http.post(`/api/activity/${a.value.id}/signup`, { remark: remark.value.trim() }, { silent: true })
    okToast('报名成功')
    showSignup.value = false
    await load()
  } catch (e) { toast((e && e.msg) || '报名失败') } finally { busy.value = false }
}
async function cancel() {
  const yes = await confirm('取消报名', '确定要取消报名吗？')
  if (!yes) return
  busy.value = true
  try {
    await http.delete(`/api/activity/${a.value.id}/signup`, { silent: true })
    okToast('已取消报名')
    await load()
  } catch (e) { toast((e && e.msg) || '取消失败') } finally { busy.value = false }
}
async function checkin() {
  if (busy.value) return
  busy.value = true
  try {
    await http.put(`/api/activity/${a.value.id}/checkin`, {}, { silent: true })
    okToast('签到成功，积分已到账')
    await load()
  } catch (e) { toast((e && e.msg) || '签到失败') } finally { busy.value = false }
}

onLoad((q) => {
  actId = Number((q && q.id) || 0)
  if (!uni.getStorageSync('ct_m_token')) { uni.reLaunch({ url: '/pages/login/login' }); return }
  load()
  http.get('/api/public/config', { silent: true }).then((r) => { config.value = r.data }).catch(() => {})
})
</script>

<style scoped>
.act-detail { background: var(--bg); min-height: 100vh; padding-bottom: 30px; }
.cover { position: relative; height: 210px; background: linear-gradient(150deg, #103c2e, #2c8c68); overflow: hidden; }
.cover-mask { position: absolute; left: 0; right: 0; top: 0; bottom: 0; background: linear-gradient(180deg, rgba(8, 30, 22, .3), transparent 45%, rgba(8, 30, 22, .35)); }
.back { position: absolute; left: 14px; top: calc(14px + var(--status-bar-height)); width: 36px; height: 36px; border-radius: 50%; background: rgba(0, 0, 0, .35); color: #fff; font-size: 24px; display: flex; align-items: center; justify-content: center; }
.status { position: absolute; right: 14px; top: calc(18px + var(--status-bar-height)); padding: 4px 12px; border-radius: 12px; font-size: 12px; font-weight: 700; color: #fff; background: #7d8f87; }
.status.SIGNUP { background: #2f9e6e; } .status.ONGOING { background: #e8a93a; color: #3c2b00; }
.body { padding: 0 14px; margin-top: -14px; position: relative; z-index: 2; }
.card { margin-bottom: 12px; }
.act-h1 { display: block; margin: 4px 0 10px; font-size: 19px; line-height: 1.4; font-weight: 700; }
.tags { display: flex; flex-wrap: wrap; gap: 6px; }
.quota-bar { height: 7px; border-radius: 4px; background: #edf3ef; overflow: hidden; margin: 12px 0; }
.quota-in { height: 100%; border-radius: 4px; background: linear-gradient(90deg, #9ad6bd, #1f7a5a); }
.info-list { display: flex; flex-direction: column; gap: 9px; }
.info { display: flex; justify-content: space-between; gap: 12px; font-size: 13px; }
.info .k { color: var(--ink3); flex: none; }
.info .v { font-weight: 600; text-align: right; }
.h3 { display: block; margin-bottom: 8px; font-size: 14.5px; font-weight: 700; }
.desc { display: block; font-size: 13.5px; line-height: 1.8; color: var(--ink2); white-space: pre-wrap; }
.tip-card { background: #f8fbf9; }
.tip-li { font-size: 12.5px; color: var(--ink2); line-height: 1.85; }
.actions { margin-top: 16px; display: flex; flex-direction: column; gap: 10px; }
.done-box { text-align: center; padding: 13px; border-radius: 14px; background: #eaf7ef; color: var(--g); font-size: 13.5px; font-weight: 700; }
</style>
