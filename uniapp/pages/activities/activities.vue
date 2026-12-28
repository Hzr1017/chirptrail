<template>
  <view class="page acts">
    <view class="hero-head acts-head">
      <text class="acts-title">自然观察活动</text>
      <text class="acts-sub">跟着志同道合的人一起，把校园走成一本自然笔记</text>
    </view>

    <view class="filter-bar">
      <text v-for="t in tabs" :key="t.value" class="ftab" :class="{ on: status === t.value }" @click="switchTab(t.value)">{{ t.text }}</text>
    </view>

    <view v-if="loading && !list.length" class="empty-box">加载中…</view>
    <template v-else>
      <view class="card act-item" v-for="a in list" :key="a.id" @click="openAct(a)">
        <view class="ai-cover">
          <image class="img" :src="imgUrl(a.cover)" mode="aspectFill" />
          <text class="status-tag" :class="a.status">{{ statusCn(a.status) }}</text>
          <text v-if="a.mySignup" class="signed-tag">{{ a.mySignup === 2 ? '已签到' : '已报名' }}</text>
        </view>
        <view class="ai-body">
          <text class="act-title">{{ a.title }}</text>
          <view class="meta-row"><text>🕘</text><text>{{ fmt(a.startTime) }} 开始</text></view>
          <view class="meta-row"><text>📍</text><text>{{ a.regionName || '校园集合' }} · 主办 {{ a.organizer || '学生会' }}</text></view>
          <view class="ai-foot">
            <text class="chip gold">+{{ a.points || 0 }} 积分</text>
            <text class="chip">{{ a.signedCount ?? a.signupCount ?? 0 }} / {{ a.quota || 0 }} 人</text>
            <view class="grow"></view>
            <text class="go">查看详情 ›</text>
          </view>
        </view>
      </view>
      <view v-if="!loading && !list.length" class="empty-box"><view class="e-ico">🍃</view>暂时没有符合条件的活动</view>
    </template>

    <TabBar :active="3" />
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onLoad, onShow } from '@dcloudio/uni-app'
import http from '../../common/http'
import { imgUrl, fmt } from '../../common/store'
import { go } from '../../common/nav'
import TabBar from '../../components/TabBar.vue'

const tabs = [
  { text: '全部', value: '' },
  { text: '报名中', value: 'SIGNUP' },
  { text: '进行中', value: 'ONGOING' },
  { text: '已结束', value: 'FINISHED' }
]
const status = ref('')
const list = ref([])
const loading = ref(false)

function statusCn(s) { return { DRAFT: '草稿', SIGNUP: '报名中', ONGOING: '进行中', FINISHED: '已结束' }[s] || s }
function openAct(a) { go('/pages/activity-detail/activity-detail?id=' + a.id) }

async function load() {
  loading.value = true
  try {
    const r = await http.get('/api/activity/list', { params: status.value ? { status: status.value } : {}, silent: true })
    list.value = r.data || []
  } catch (e) { list.value = [] } finally { loading.value = false }
}
function switchTab(v) {
  if (status.value === v) return
  status.value = v
  load()
}
onLoad(() => { if (!uni.getStorageSync('ct_m_token')) uni.reLaunch({ url: '/pages/login/login' }) })
onShow(load)
</script>

<style scoped>
.acts-head { padding-bottom: 40px; }
.acts-title { display: block; font-size: 22px; font-weight: 700; letter-spacing: 1px; position: relative; z-index: 1; }
.acts-sub { display: block; margin-top: 6px; font-size: 12.5px; color: #bfe0d0; position: relative; z-index: 1; }
.filter-bar { display: flex; gap: 8px; padding: 0 14px; margin-top: -22px; position: relative; z-index: 2; overflow-x: auto; }
.ftab { flex: none; height: 34px; padding: 0 16px; border-radius: 17px; background: #fff; color: var(--ink2); font-size: 13px; display: flex; align-items: center; box-shadow: 0 4px 14px rgba(20, 60, 45, .08); }
.ftab.on { background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-weight: 700; }
.acts > .act-item { margin: 14px 14px 0; padding: 0; overflow: hidden; }
.ai-cover { position: relative; height: 132px; background: #e6efe9; }
.status-tag { position: absolute; left: 12px; top: 12px; font-size: 11.5px; padding: 3px 10px; border-radius: 10px; color: #fff; font-weight: 700; background: #7d8f87; }
.status-tag.SIGNUP { background: #2f9e6e; }
.status-tag.ONGOING { background: #e8a93a; color: #3c2b00; }
.status-tag.FINISHED { background: #8a9a93; }
.signed-tag { position: absolute; right: 12px; top: 12px; font-size: 11.5px; padding: 3px 10px; border-radius: 10px; background: rgba(255, 255, 255, .92); color: var(--g); font-weight: 700; }
.ai-body { padding: 12px 14px 14px; }
.act-title { display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; font-size: 15.5px; line-height: 1.45; font-weight: 700; }
.meta-row { display: flex; gap: 6px; font-size: 12.5px; color: var(--ink2); margin-top: 7px; }
.ai-foot { display: flex; align-items: center; gap: 7px; margin-top: 11px; }
.go { font-size: 12px; color: var(--ink3); }
</style>
