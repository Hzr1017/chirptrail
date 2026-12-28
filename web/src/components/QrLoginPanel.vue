<template>
  <div class="qr-panel">
    <div class="qr-frame" :class="{ expired: state === 'expired' }" @click="state === 'expired' && create()">
      <img v-if="qrImg" :src="qrImg" alt="登录二维码" />
      <div v-else class="qr-loading">{{ loadingText }}</div>
      <div v-if="state === 'expired' || state === 'scanned'" class="qr-mask">
        <div class="qr-mask-title">{{ state === 'expired' ? '二维码已过期' : '手机已扫码' }}</div>
        <div class="qr-mask-sub">{{ state === 'expired' ? '点击二维码刷新' : '请在手机 App 上点击确认登录' }}</div>
      </div>
    </div>
    <div class="qr-status">{{ statusText }}</div>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import QRCode from 'qrcode'
import { authApi } from '@/api'

const emit = defineEmits(['success'])

const ticket = ref('')
const qrImg = ref('')
const state = ref('loading') // loading | pending | scanned | expired | done
const loadingText = ref('二维码生成中…')
let timer = null

const statusText = computed(() => {
  if (state.value === 'expired') return '二维码超过 120 秒未确认，点击上方图片刷新'
  if (state.value === 'scanned') return '已扫描，等待手机确认…'
  return '使用已登录的虫鸣鸟迹 App 扫一扫登录'
})

async function create() {
  clearTimer()
  state.value = 'loading'
  qrImg.value = ''
  loadingText.value = '二维码生成中…'
  try {
    const r = await authApi.qrTicket()
    ticket.value = r.data.ticket
    qrImg.value = await QRCode.toDataURL(r.data.qrContent, { width: 240, margin: 1, color: { dark: '#15513d', light: '#ffffff' } })
    state.value = 'pending'
    timer = setInterval(poll, 1500)
  } catch (e) {
    loadingText.value = '生成失败，点击重试'
    state.value = 'expired'
  }
}

async function poll() {
  if (!ticket.value || state.value === 'done') return
  try {
    const r = await authApi.qrStatus(ticket.value)
    const s = r.data?.status
    if (s === 'SCANNED') {
      state.value = 'scanned'
    } else if (s === 'CONFIRMED' && r.data.auth) {
      state.value = 'done'
      clearTimer()
      emit('success', r.data.auth)
    } else if (s === 'EXPIRED' || s === 'CONSUMED') {
      state.value = 'expired'
      clearTimer()
    }
  } catch (e) { /* 网络抖动忽略，下轮继续 */ }
}

function clearTimer() { if (timer) { clearInterval(timer); timer = null } }

onMounted(create)
onBeforeUnmount(clearTimer)
</script>

<style scoped>
.qr-panel { display: flex; flex-direction: column; align-items: center; padding: 6px 0; }
.qr-frame { position: relative; width: 212px; height: 212px; border: 1px solid var(--ct-line); border-radius: 14px; background: #fff; display: flex; align-items: center; justify-content: center; overflow: hidden; cursor: pointer; }
.qr-frame img { width: 100%; height: 100%; display: block; }
.qr-loading { font-size: 13px; color: var(--ct-ink-3); padding: 12px; text-align: center; }
.qr-mask { position: absolute; inset: 0; background: rgba(255, 255, 255, .94); display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; }
.qr-mask-title { font-size: 15px; font-weight: 700; color: #1f7a5a; }
.qr-mask-sub { font-size: 12px; color: #666; }
.qr-status { margin-top: 12px; font-size: 12px; color: var(--ct-ink-3); text-align: center; line-height: 1.5; }
</style>
