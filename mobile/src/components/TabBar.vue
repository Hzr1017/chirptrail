<template>
  <nav class="tabbar">
    <van-tabbar :model-value="active" @change="onChange">
      <van-tabbar-item icon="home-o">首页</van-tabbar-item>
      <van-tabbar-item icon="photograph">识物</van-tabbar-item>
      <van-tabbar-item icon="chat-o">问答</van-tabbar-item>
      <van-tabbar-item icon="flag-o">活动</van-tabbar-item>
      <van-tabbar-item icon="user-o">我的</van-tabbar-item>
    </van-tabbar>
  </nav>
</template>

<script setup>
import { useRouter } from 'vue-router'
const props = defineProps({ active: { type: Number, default: 0 } })
const router = useRouter()
const paths = ['/home', '/identify', '/chat', '/activities', '/mine']
function onChange(i) { if (i !== props.active) router.replace(paths[i]) }
</script>
