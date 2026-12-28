<template>
  <view class="tabbar">
    <view v-for="(t, i) in tabs" :key="i" class="tb-item" :class="{ on: active === i }" @click="tap(i)">
      <text class="tb-ico">{{ t.ico }}</text>
      <text>{{ t.text }}</text>
    </view>
  </view>
</template>

<script setup>
const props = defineProps({ active: { type: Number, default: 0 } })
const tabs = [
  { ico: '🏠', text: '首页', url: '/pages/home/home' },
  { ico: '🔍', text: '识物', url: '/pages/identify/identify' },
  { ico: '💬', text: '问答', url: '/pages/chat/chat' },
  { ico: '🚩', text: '活动', url: '/pages/activities/activities' },
  { ico: '👤', text: '我的', url: '/pages/mine/mine' }
]
function tap(i) {
  if (i === props.active) return
  uni.reLaunch({ url: tabs[i].url })
}
</script>
