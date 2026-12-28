<template>
  <el-dialog :model-value="modelValue" title="手机互联 · 连接与扫码登录" width="500px" destroy-on-close @update:model-value="$emit('update:modelValue', $event)">
    <el-tabs v-model="tab">
      <el-tab-pane label="扫码连接电脑（配对服务器）" name="connect">
        <div class="link-box" v-loading="loadingLan">
          <template v-if="lan">
            <div class="qr-wrap"><img :src="connectQrImg" alt="服务器连接二维码" /></div>
            <div class="addr-row">
              <span class="addr-label">服务器地址：</span>
              <el-select v-model="selectedUrl" size="small" style="width: 280px" filterable allow-create default-first-option @change="renderQr">
                <el-option label="http://127.0.0.1:8080（USB 数据线直连）" value="http://127.0.0.1:8080" />
                <el-option v-for="c in (lan.candidates || [])" :key="c.url" :label="c.url + '（Wi-Fi 局域网）'" :value="c.url" />
              </el-select>
              <el-button size="small" link type="primary" @click="copyUrl">复制</el-button>
            </div>
            <ol class="steps">
              <li>确保手机与电脑连接<strong>同一个 Wi-Fi</strong>，且后端服务正在运行；</li>
              <li>打开「虫鸣鸟迹」手机 App，在<strong>登录页底部</strong>或<strong>「我的」页</strong>点击「扫一扫 / 扫码连接」；</li>
              <li>对准上方二维码扫描，App 将自动填入地址、切换到<strong>联网模式</strong>并测试连通。</li>
            </ol>
            <div class="usb-tip">
              提示：当前若校园网隔离导致手机连不上 Wi-Fi（已实测拦截局域网互访），用数据线连接电脑并执行
              <code>adb reverse tcp:8080 tcp:8080</code> 后，在上方下拉框选择 <code>http://127.0.0.1:8080（USB 数据线直连）</code>
              生成直连二维码给手机扫描即可；也可以直接在输入框输入手机热点等其他自定义地址回车生成。
            </div>
          </template>
          <div v-else class="empty">正在读取服务器局域网地址…</div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="扫码登录 / 切换本电脑账号" name="login">
        <div class="login-tab">
          <QrLoginPanel @success="onQrLogin" />
          <p class="login-tip">手机 App 内扫一扫该二维码并确认后，电脑端将以免密方式登录为该手机账号身份。</p>
        </div>
      </el-tab-pane>
    </el-tabs>
  </el-dialog>
</template>

<script setup>
import { ref, watch } from 'vue'
import QRCode from 'qrcode'
import { ElMessage } from 'element-plus'
import { publicApi } from '@/api'
import { useUserStore } from '@/stores/user'
import QrLoginPanel from './QrLoginPanel.vue'

const props = defineProps({ modelValue: Boolean })
const emit = defineEmits(['update:modelValue'])
const store = useUserStore()

const tab = ref('connect')
const lan = ref(null)
const selectedUrl = ref('')
const connectQrImg = ref('')
const loadingLan = ref(false)

watch(() => props.modelValue, (v) => { if (v) loadLan() })

async function loadLan() {
  loadingLan.value = true
  try {
    const r = await publicApi.lanInfo()
    lan.value = r.data
    selectedUrl.value = r.data.url
    await renderQr()
  } catch (e) {
    ElMessage.error('获取局域网地址失败，请确认后端已启动')
  } finally {
    loadingLan.value = false
  }
}

async function renderQr() {
  const content = JSON.stringify({ t: 'connect', url: selectedUrl.value })
  connectQrImg.value = await QRCode.toDataURL(content, { width: 240, margin: 1, color: { dark: '#15513d', light: '#ffffff' } })
}

function copyUrl() {
  navigator.clipboard?.writeText(selectedUrl.value).then(() => ElMessage.success('地址已复制'))
}

async function onQrLogin(auth) {
  store.setAuth(auth)
  await store.refreshMe().catch(() => {})
  ElMessage.success(`已通过扫码登录为「${store.name}」`)
  emit('update:modelValue', false)
}
</script>

<style scoped>
.link-box { display: flex; flex-direction: column; align-items: center; }
.qr-wrap { width: 216px; height: 216px; border: 1px solid var(--ct-line); border-radius: 14px; overflow: hidden; background: #fff; }
.qr-wrap img { width: 100%; height: 100%; display: block; }
.addr-row { display: flex; align-items: center; gap: 6px; margin: 12px 0 8px; font-size: 13px; }
.addr-label { color: var(--ct-ink-3); }
.addr { color: #1f7a5a; font-family: monospace; font-size: 14px; }
.steps { margin: 8px 0 10px; padding-left: 20px; font-size: 13px; line-height: 1.9; color: var(--ct-ink-2); }
.steps strong { color: #1f7a5a; }
.usb-tip { width: 100%; background: #f4f8f6; border-radius: 10px; padding: 10px 12px; font-size: 12px; color: #666; line-height: 1.7; }
.usb-tip code { background: #e6f0eb; padding: 1px 5px; border-radius: 4px; color: #15513d; font-size: 11px; }
.login-tab { display: flex; flex-direction: column; align-items: center; padding-bottom: 6px; }
.login-tip { font-size: 12px; color: var(--ct-ink-3); margin: 4px 0 0; text-align: center; }
.empty { padding: 40px 0; color: var(--ct-ink-3); }
</style>
