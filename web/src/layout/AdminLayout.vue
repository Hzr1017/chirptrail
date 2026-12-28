<template>
  <div class="admin" :class="{ collapsed }">
    <!-- 左侧导航 -->
    <aside class="side">
      <div class="brand" @click="router.push('/dashboard')">
        <div class="brand-logo">
          <svg viewBox="0 0 64 64" width="30" height="30"><rect width="64" height="64" rx="16" fill="rgba(255,255,255,.14)"/><path d="M12 40c8-1 13-9 20-21 6 9 10 15 20 17-7 7-14 10-21 10-8 0-14-2-19-6z" fill="#d9f2c4"/><circle cx="45" cy="19" r="4" fill="#f4c95d"/></svg>
        </div>
        <div v-show="!collapsed" class="brand-text">
          <b>虫鸣鸟迹</b>
          <span>公民观测 · 智能识别平台</span>
        </div>
      </div>

      <el-scrollbar class="menu-scroll">
        <template v-for="g in menuGroups" :key="g.name">
          <div v-show="!collapsed" class="group-label">{{ g.name }}</div>
          <el-menu :default-active="activePath" router :collapse="collapsed" :collapse-transition="false" class="side-menu" @select="onSelect">
            <el-menu-item v-for="m in g.items" :key="m.path" :index="m.path">
              <el-icon><component :is="m.icon" /></el-icon>
              <template #title>{{ m.title }}</template>
              <span v-if="m.path === '/audit' && pendingCount > 0" class="menu-badge">{{ pendingCount > 99 ? '99+' : pendingCount }}</span>
            </el-menu-item>
          </el-menu>
        </template>
      </el-scrollbar>

      <div class="side-foot" v-show="!collapsed">
        <div class="foot-card">
          <div class="foot-title">数据大屏</div>
          <div class="foot-sub">实时呈现观测动态与 AI 统计</div>
          <el-button size="small" round class="foot-btn" @click="openScreen">进入大屏 →</el-button>
        </div>
      </div>
    </aside>

    <!-- 右侧主体 -->
    <section class="main">
      <header class="topbar">
        <div class="left">
          <el-button text class="collapse-btn" @click="collapsed = !collapsed">
            <el-icon :size="18"><Expand v-if="collapsed" /><Fold v-else /></el-icon>
          </el-button>
          <div class="crumb">
            <span class="crumb-group">{{ route.meta.group || '虫鸣鸟迹' }}</span>
            <span class="crumb-sep">/</span>
            <span class="crumb-now">{{ route.meta.title }}</span>
          </div>
        </div>
        <div class="right">
          <el-button round class="link-btn" @click="linkDialog = true">
            <el-icon style="margin-right: 4px"><Iphone /></el-icon>手机互联
          </el-button>
          <el-popover placement="bottom-end" :width="340" trigger="click" @show="markAllRead">
            <template #reference>
              <el-badge :value="pushState.unread" :hidden="!pushState.unread" :max="99" class="bell-badge">
                <el-button circle title="实时互联消息">
                  <el-icon><Bell /></el-icon>
                </el-button>
              </el-badge>
            </template>
            <div class="push-head">
              <b>实时互联消息</b>
              <span class="ws-dot" :class="{ on: pushState.connected }">{{ pushState.connected ? '● 实时通道已连接' : '○ 连接中…' }}</span>
            </div>
            <el-scrollbar max-height="300px">
              <div v-if="!pushState.items.length" class="push-empty">暂无推送消息</div>
              <div v-for="it in pushState.items" :key="it.key" class="push-item" @click="onPushItemClick(it)">
                <div class="push-item-top"><b>{{ it.title }}</b><span>{{ (it.time || '').slice(11, 16) }}</span></div>
                <div class="push-item-desc">{{ it.desc }}</div>
              </div>
            </el-scrollbar>
          </el-popover>
          <div class="today">
            <el-icon><Calendar /></el-icon><span>{{ todayText }}</span>
          </div>
          <el-tooltip content="打开数据可视化大屏" placement="bottom">
            <el-button class="screen-btn" round @click="openScreen">
              <el-icon style="margin-right: 4px"><DataBoard /></el-icon>数据大屏
            </el-button>
          </el-tooltip>
          <el-dropdown trigger="click" @command="onUserCmd">
            <div class="user-chip">
              <UserAvatar :user="store.user" :size="32" />
              <div class="user-meta">
                <b>{{ store.name }}</b>
                <span>{{ roleMap[store.role]?.text || store.role }}</span>
              </div>
              <el-icon><ArrowDown /></el-icon>
            </div>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile"><el-icon><User /></el-icon>个人中心</el-dropdown-item>
                <el-dropdown-item command="mine"><el-icon><Notebook /></el-icon>我的观测</el-dropdown-item>
                <el-dropdown-item divided command="logout"><el-icon><SwitchButton /></el-icon>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <el-scrollbar class="content-scroll">
        <router-view v-slot="{ Component }">
          <transition name="fade-slide" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </el-scrollbar>
    </section>
    <MobileLinkDialog v-model="linkDialog" />
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { auditApi } from '@/api'
import UserAvatar from '@/components/UserAvatar.vue'
import MobileLinkDialog from '@/components/MobileLinkDialog.vue'
import { ROLE_MAP as roleMap } from '@/utils/format'
import { pushState, startPush, stopPush, markAllRead } from '@/utils/push'

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const collapsed = ref(false)
const pendingCount = ref(0)
const linkDialog = ref(false)

const activePath = computed(() => '/' + (route.path.split('/')[1] || 'dashboard'))

const menuGroups = computed(() => {
  const base = router.options.routes.find((r) => r.path === '/').children
  const groups = []
  for (const r of base) {
    if (r.meta?.hidden) continue
    if (r.meta?.roles && !r.meta.roles.includes(store.role)) continue
    const g = r.meta?.group || '其他'
    let item = groups.find((x) => x.name === g)
    if (!item) { item = { name: g, items: [] }; groups.push(item) }
    item.items.push({ path: '/' + r.path, title: r.meta.title, icon: r.meta.icon || 'Menu' })
  }
  return groups
})

const todayText = computed(() => {
  const d = new Date()
  const weeks = ['日', '一', '二', '三', '四', '五', '六']
  return `${d.getFullYear()} 年 ${d.getMonth() + 1} 月 ${d.getDate()} 日 星期${weeks[d.getDay()]}`
})

function openScreen() {
  const url = router.resolve('/screen').href
  window.open(url, '_blank')
}
function onSelect() { /* 路由跳转由 el-menu router 模式完成 */ }
async function onUserCmd(cmd) {
  if (cmd === 'logout') {
    await ElMessageBox.confirm('确定要退出登录吗？', '提示', { type: 'warning', confirmButtonText: '退出', cancelButtonText: '取消' })
    stopPush()
    store.logout()
    router.push('/login')
    return
  }
  router.push('/' + cmd)
}

async function refreshPending() {
  if (!store.isExpert) return
  try { const r = await auditApi.queue({ page: 1, size: 1 }); pendingCount.value = r.data?.total || 0 } catch (e) { /* ignore */ }
}
function onCtPush(e) {
  const t = e.detail?.type
  if (t === 'observation.created' || t === 'observation.audit-changed') refreshPending()
}
function onPushItemClick(it) {
  if (it.route) router.push(it.route)
}

watch(() => store.token, (tk) => { if (tk) startPush(tk); else stopPush() })

onMounted(async () => {
  startPush(store.token)
  window.addEventListener('ct-push', onCtPush)
  store.refreshMe().catch(() => {})
  refreshPending()
})
onBeforeUnmount(() => {
  window.removeEventListener('ct-push', onCtPush)
})
</script>

<style scoped>
.admin { height: 100vh; display: flex; background: var(--ct-bg); overflow: hidden; }
.side {
  width: 236px; flex-shrink: 0; display: flex; flex-direction: column; color: #e8f2ec;
  background: linear-gradient(180deg, #0f3b2d 0%, #15513d 45%, #1a5f48 100%);
  transition: width .2s ease;
}
.collapsed .side { width: 68px; }
.brand { display: flex; align-items: center; gap: 10px; padding: 18px 16px 14px; cursor: pointer; }
.brand-logo { width: 36px; height: 36px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.brand-text { display: flex; flex-direction: column; line-height: 1.25; overflow: hidden; white-space: nowrap; }
.brand-text b { font-size: 18px; letter-spacing: 2px; color: #fff; }
.brand-text span { font-size: 11px; color: #a7cfbc; letter-spacing: .5px; }

.menu-scroll { flex: 1; }
.group-label { padding: 14px 20px 6px; font-size: 11px; letter-spacing: 1.5px; color: #86b8a2; }
.side-menu { border-right: none; background: transparent; --el-menu-bg-color: transparent; --el-menu-text-color: #d5e8df; --el-menu-hover-bg-color: rgba(255, 255, 255, .08); --el-menu-active-color: #ffffff; }
.side-menu:not(.el-menu--collapse) { width: 100%; }
.side-menu :deep(.el-menu-item) { height: 42px; line-height: 42px; margin: 2px 10px; border-radius: 10px; position: relative; }
.side-menu :deep(.el-menu-item:hover) { color: #fff; }
.side-menu :deep(.el-menu-item.is-active) { background: linear-gradient(90deg, rgba(93, 196, 150, .34), rgba(93, 196, 150, .10)); color: #fff; font-weight: 600; box-shadow: inset 0 0 0 1px rgba(255, 255, 255, .08); }
.side-menu :deep(.el-menu-item.is-active)::before { content: ''; position: absolute; left: 0; top: 11px; bottom: 11px; width: 3px; border-radius: 3px; background: #8fe0b8; }
.side-menu :deep(.el-menu-item .el-icon) { font-size: 17px; }
.menu-badge { margin-left: auto; background: #e8a93a; color: #402c00; font-size: 11px; font-weight: 700; border-radius: 10px; padding: 0 6px; line-height: 18px; height: 18px; }

.side-foot { padding: 12px; }
.foot-card { border-radius: 14px; padding: 14px; background: linear-gradient(150deg, rgba(244, 201, 93, .22), rgba(255, 255, 255, .06)); border: 1px solid rgba(255, 255, 255, .10); }
.foot-title { font-weight: 700; font-size: 14px; color: #fff; }
.foot-sub { font-size: 11px; color: #b9d8ca; margin: 4px 0 10px; line-height: 1.5; }
.foot-btn { width: 100%; background: #f4c95d; border: none; color: #3c2b00; font-weight: 700; }
.foot-btn:hover { background: #ffd97a; color: #3c2b00; }

.main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.topbar { height: 60px; flex-shrink: 0; display: flex; align-items: center; justify-content: space-between; padding: 0 20px 0 8px; background: rgba(255, 255, 255, .88); backdrop-filter: blur(8px); border-bottom: 1px solid var(--ct-line); }
.topbar .left { display: flex; align-items: center; gap: 6px; }
.collapse-btn { color: var(--ct-ink-2); }
.crumb { display: flex; align-items: center; gap: 8px; font-size: 14px; }
.crumb-group { color: var(--ct-ink-3); }
.crumb-sep { color: #c7d5ce; }
.crumb-now { font-weight: 700; color: var(--ct-ink); }
.topbar .right { display: flex; align-items: center; gap: 14px; }
.today { display: flex; align-items: center; gap: 6px; color: var(--ct-ink-2); font-size: 13px; }
.screen-btn { background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; border: none; font-weight: 600; padding: 0 16px; height: 34px; }
.screen-btn:hover { color: #fff; opacity: .92; }
.link-btn { height: 34px; font-weight: 600; color: #1f7a5a; border-color: #b7dccb; background: #f2f9f5; }
.bell-badge { display: inline-flex; }
.push-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px; padding-bottom: 8px; border-bottom: 1px solid var(--ct-line); font-size: 13px; }
.ws-dot { font-size: 11px; color: #999; }
.ws-dot.on { color: #2f9e6e; }
.push-empty { text-align: center; color: var(--ct-ink-3); font-size: 12px; padding: 24px 0; }
.push-item { padding: 8px 6px; border-bottom: 1px dashed #eef2ef; cursor: pointer; border-radius: 6px; }
.push-item:hover { background: #f3f9f5; }
.push-item-top { display: flex; justify-content: space-between; font-size: 12px; }
.push-item-top span { color: #aaa; font-size: 11px; }
.push-item-desc { font-size: 12px; color: #555; margin-top: 3px; line-height: 1.5; }
.user-chip { display: flex; align-items: center; gap: 8px; padding: 4px 8px 4px 4px; border-radius: 30px; cursor: pointer; transition: background .15s; }
.user-chip:hover { background: var(--ct-green-soft); }
.user-meta { display: flex; flex-direction: column; line-height: 1.2; }
.user-meta b { font-size: 13px; }
.user-meta span { font-size: 11px; color: var(--ct-ink-3); }
.content-scroll { flex: 1; }
.content-scroll :deep(.el-scrollbar__view) { min-height: 100%; }

@media (max-width: 1280px) { .today { display: none; } }
</style>
