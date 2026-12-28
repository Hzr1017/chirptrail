<template>
  <view class="page-plain msg-page">
    <view class="nav-bar">
      <view class="nav-inner">
        <view class="nav-back" @click="goBack"><text>‹</text></view>
        <text class="nav-title">实时消息</text>
        <view class="nav-clear" @click="onClear">清空</view>
      </view>
    </view>
    <view class="nav-holder"></view>

    <view class="card ws-card">
      <view class="ws-row">
        <text class="ws-dot" :class="{ on: pushState.connected }"></text>
        <text class="ws-text">{{ isLocalMode ? '当前为离线单机模式' : (pushState.connected ? '实时通道已连接电脑后端' : '正在连接实时通道…') }}</text>
        <view class="grow"></view>
        <text v-if="!isLocalMode && !pushState.connected" class="ws-act" @click="reconnect">重连</text>
      </view>
      <text class="ws-tip">电脑端审核你的观测或发布新公告时，这里会实时收到提醒，即使 App 切到后台重连后也会自动补发。</text>
    </view>

    <view class="list">
      <view class="card m-card" v-for="m in pushState.items" :key="m.key" @click="openItem(m)">
        <view class="m-top">
          <text class="tag" :class="m.type">{{ m.type === 'audit' ? '审核结果' : (m.type === 'notice' ? '新公告' : '上报提醒') }}</text>
          <text class="m-time">{{ m.time }}</text>
        </view>
        <text class="m-title">{{ m.title }}</text>
        <text class="m-desc">{{ m.desc }}</text>
        <view v-if="m.route" class="m-foot">点击查看详情 ›</view>
      </view>
      <view v-if="!pushState.items.length" class="empty-box">
        <view class="e-ico">🔔</view>
        暂无实时消息<br />在电脑上审核观测或发布公告试试
      </view>
    </view>
  </view>
</template>

<script setup>
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { pushState, markMessagesRead, clearMessages, startPush } from '../../common/push'
import { isLocal } from '../../common/config'
import { back } from '../../common/nav'

const isLocalMode = ref(isLocal())

function goBack() { back('/pages/mine/mine') }
function onClear() {
  uni.showModal({
    title: '清空消息',
    content: '确定清空本地消息记录吗？',
    confirmColor: '#1f7a5a',
    success: (r) => { if (r.confirm) clearMessages() }
  })
}
function openItem(m) {
  if (!m.route) return
  if (m.route.indexOf('/pages/my-obs') === 0) uni.navigateTo({ url: m.route })
  else uni.navigateTo({ url: m.route })
}
function reconnect() {
  isLocalMode.value = isLocal()
  startPush()
}

onShow(() => {
  isLocalMode.value = isLocal()
  markMessagesRead()
})
</script>

<style scoped>
.nav-holder { height: calc(46px + var(--status-bar-height)); }
.nav-inner { height: 46px; display: flex; align-items: center; position: relative; padding: 0 12px; }
.nav-back { width: 36px; flex: none; font-size: 24px; color: var(--ink); }
.nav-clear { width: 56px; margin-left: auto; text-align: right; font-size: 13px; color: #1f7a5a; padding: 6px 0; flex: none; }
.ws-card { margin: 12px 14px 0; padding: 14px; }
.ws-row { display: flex; align-items: center; gap: 8px; }
.ws-dot { width: 8px; height: 8px; border-radius: 50%; background: #d1a54b; }
.ws-dot.on { background: #2f9e6e; }
.ws-text { font-size: 13.5px; font-weight: 700; color: var(--ink); }
.ws-act { font-size: 12px; color: #1f7a5a; font-weight: 600; }
.ws-tip { display: block; margin-top: 8px; font-size: 12px; line-height: 1.6; color: var(--ink3); }
.list { padding: 12px 14px 20px; }
.m-card { padding: 14px; margin-bottom: 10px; }
.m-top { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; }
.tag { font-size: 11px; padding: 2px 8px; border-radius: 10px; background: #eef4f0; color: #2f7a58; }
.tag.notice { background: #e8f1fb; color: #2d6bb0; }
.tag.obs { background: #fdf3e1; color: #b06d10; }
.m-time { font-size: 11px; color: #a3b2aa; }
.m-title { display: block; font-size: 15px; font-weight: 700; color: var(--ink); }
.m-desc { display: block; margin-top: 6px; font-size: 13px; line-height: 1.6; color: var(--ink2); }
.m-foot { margin-top: 8px; font-size: 11.5px; color: #1f7a5a; }
</style>
