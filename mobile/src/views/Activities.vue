<template>
  <div class="page acts">
    <header class="hero-head acts-head">
      <h1>自然观察活动</h1>
      <p>跟着志同道合的人一起，把校园走成一本自然笔记</p>
    </header>

    <div class="filter-bar">
      <span v-for="t in tabs" :key="t.value" class="ftab" :class="{ on: status === t.value }" @click="switchTab(t.value)">{{ t.text }}</span>
    </div>

    <div v-if="loading && !list.length" class="empty-box"><van-loading size="22" /> 加载中…</div>
    <template v-else>
      <div class="card act-item" v-for="a in list" :key="a.id" @click="router.push('/activity/' + a.id)">
        <div class="ai-cover">
          <img class="img" :src="imgUrl(a.cover)" alt="" @error="hide" />
          <span class="status-tag" :class="a.status">{{ statusCn(a.status) }}</span>
          <span v-if="a.mySignup" class="signed-tag">{{ a.mySignup === 2 ? '已签到' : '已报名' }}</span>
        </div>
        <div class="ai-body">
          <b class="ell2">{{ a.title }}</b>
          <div class="meta-row"><span>🕘</span>{{ fmt(a.startTime) }} 开始</div>
          <div class="meta-row"><span>📍</span>{{ a.regionName || '校园集合' }} · 主办 {{ a.organizer || '学生会' }}</div>
          <div class="ai-foot">
            <span class="chip gold">+{{ a.points || 0 }} 积分</span>
            <span class="chip">{{ a.signedCount ?? a.signupCount ?? 0 }} / {{ a.quota || 0 }} 人</span>
            <span class="grow"></span>
            <span class="go">查看详情 ›</span>
          </div>
        </div>
      </div>
      <div v-if="!loading && !list.length" class="empty-box"><div class="e-ico">🍃</div>暂时没有符合条件的活动</div>
    </template>

    <TabBar :active="3" />
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import http from '../api'
import { imgUrl, fmt } from '../store'
import TabBar from '../components/TabBar.vue'

const router = useRouter()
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
function hide(e) { e.target.style.visibility = 'hidden' }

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
onMounted(load)
</script>

<style scoped>
.acts-head { padding-bottom: 40px; }
.acts-head h1 { margin: 0; font-size: 22px; letter-spacing: 1px; position: relative; z-index: 1; }
.acts-head p { margin: 6px 0 0; font-size: 12.5px; color: #bfe0d0; position: relative; z-index: 1; }
.filter-bar { display: flex; gap: 8px; padding: 0 14px; margin-top: -22px; position: relative; z-index: 2; overflow-x: auto; }
.ftab { flex: none; height: 34px; padding: 0 16px; border-radius: 17px; background: #fff; color: var(--ink2); font-size: 13px; display: flex; align-items: center; box-shadow: 0 4px 14px rgba(20, 60, 45, .08); }
.ftab.on { background: linear-gradient(135deg, #1f7a5a, #2f9e6e); color: #fff; font-weight: 700; }
.acts > .act-item { margin: 14px 14px 0; padding: 0; overflow: hidden; }
.ai-cover { position: relative; height: 132px; background: #e6efe9; }
.ai-cover .img { width: 100%; height: 100%; object-fit: cover; display: block; }
.status-tag { position: absolute; left: 12px; top: 12px; font-size: 11.5px; padding: 3px 10px; border-radius: 10px; color: #fff; font-weight: 700; background: #7d8f87; }
.status-tag.SIGNUP { background: #2f9e6e; }
.status-tag.ONGOING { background: #e8a93a; color: #3c2b00; }
.status-tag.FINISHED { background: #8a9a93; }
.signed-tag { position: absolute; right: 12px; top: 12px; font-size: 11.5px; padding: 3px 10px; border-radius: 10px; background: rgba(255, 255, 255, .92); color: var(--g); font-weight: 700; }
.ai-body { padding: 12px 14px 14px; }
.ai-body > b { font-size: 15.5px; line-height: 1.45; }
.meta-row { display: flex; gap: 6px; font-size: 12.5px; color: var(--ink2); margin-top: 7px; }
.meta-row span { font-size: 13px; }
.ai-foot { display: flex; align-items: center; gap: 7px; margin-top: 11px; }
.go { font-size: 12px; color: var(--ink3); }
.empty-box :deep(.van-loading) { display: inline-flex; vertical-align: middle; margin-right: 6px; }
</style>
