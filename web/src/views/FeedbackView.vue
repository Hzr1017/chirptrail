<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>评价反馈</h2>
        <p>收集观测员对平台的使用评价、功能建议与问题反馈，回复后将展示给用户</p>
      </div>
      <div class="fb-sum">
        <div><b>{{ stats.total ?? 0 }}</b><span>反馈总数</span></div>
        <div><b style="color:#c07a12">{{ stats.pending ?? 0 }}</b><span>待处理</span></div>
        <div><b style="color:#2f9e6e">{{ stats.avgRating ?? 0 }}</b><span>平均评分</span></div>
        <div><b>{{ stats.replied ?? 0 }}</b><span>已回复</span></div>
      </div>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-radio-group v-model="query.status" @change="reload">
          <el-radio-button :label="''">全部</el-radio-button>
          <el-radio-button :label="0">待处理</el-radio-button>
          <el-radio-button :label="1">已回复</el-radio-button>
        </el-radio-group>
        <el-select v-model="query.type" placeholder="反馈类型" clearable style="width: 140px" @change="reload">
          <el-option v-for="(v, k) in FEEDBACK_TYPES" :key="k" :label="v" :value="k" />
        </el-select>
        <span class="grow"></span>
        <el-button circle @click="load"><el-icon><Refresh /></el-icon></el-button>
      </div>

      <div v-loading="loading" class="fb-list">
        <div class="fb-item" v-for="f in records" :key="f.id">
          <UserAvatar :user="{ nickname: f.userNickname, avatar: f.userAvatar }" :size="38" />
          <div class="fb-main">
            <div class="fb-top">
              <b>{{ f.userNickname }}</b>
              <el-tag size="small" effect="plain" round>{{ FEEDBACK_TYPES[f.type] || f.type }}</el-tag>
              <el-rate :model-value="f.rating" disabled size="small" style="margin-left: 4px" />
              <span class="grow"></span>
              <el-tag size="small" :type="f.status === 1 ? 'success' : 'warning'" effect="light" round>{{ f.status === 1 ? '已回复' : '待处理' }}</el-tag>
              <span class="muted small">{{ fmtDateTime(f.createTime) }}</span>
            </div>
            <p class="fb-content">{{ f.content }}</p>
            <div v-if="f.reply" class="fb-reply">
              <div class="fb-reply-head"><b>{{ f.replyUserName || '管理员' }}</b><span class="muted small">{{ fmtDateTime(f.replyTime) }} 回复</span></div>
              <p>{{ f.reply }}</p>
            </div>
            <div class="fb-actions">
              <el-button size="small" type="primary" plain @click="openReply(f)">{{ f.reply ? '修改回复' : '回复' }}</el-button>
              <el-button v-if="store.isAdmin" size="small" link type="danger" @click="removeFb(f)">删除</el-button>
            </div>
          </div>
        </div>
        <el-empty v-if="!loading && !records.length" description="暂无反馈" />
      </div>

      <div class="pager">
        <el-pagination background layout="total, prev, pager, next" :total="total" :page-size="query.size" :current-page="query.page" @current-change="(p) => { query.page = p; load() }" />
      </div>
    </div>

    <el-dialog v-model="replyVisible" :title="`回复 ${cur?.userNickname || ''} 的反馈`" width="520px">
      <div class="quote">{{ cur?.content }}</div>
      <el-input v-model="replyText" type="textarea" :rows="4" maxlength="500" show-word-limit placeholder="请输入回复内容，用户可在「我的反馈」中查看" />
      <template #footer>
        <el-button @click="replyVisible = false">取消</el-button>
        <el-button type="primary" :loading="replying" @click="doReply">提交回复</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import UserAvatar from '@/components/UserAvatar.vue'
import { feedbackApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { fmtDateTime, FEEDBACK_TYPES } from '@/utils/format'

const store = useUserStore()
const loading = ref(false)
const records = ref([])
const total = ref(0)
const stats = ref({})
const query = reactive({ status: '', type: '', page: 1, size: 8 })
const replyVisible = ref(false)
const replying = ref(false)
const replyText = ref('')
const cur = ref(null)

async function load() {
  loading.value = true
  try {
    const r = await feedbackApi.page({ status: query.status === '' ? undefined : query.status, type: query.type, page: query.page, size: query.size })
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }
async function loadStats() { try { const r = await feedbackApi.stats(); stats.value = r.data || {} } catch (e) { /* ignore */ } }
function openReply(f) { cur.value = f; replyText.value = f.reply || ''; replyVisible.value = true }
async function doReply() {
  if (replyText.value.trim().length < 2) { ElMessage.warning('请填写回复内容'); return }
  replying.value = true
  try {
    await feedbackApi.reply(cur.value.id, replyText.value.trim())
    ElMessage.success('回复成功')
    replyVisible.value = false
    load(); loadStats()
  } catch (e) { /* ignore */ } finally { replying.value = false }
}
async function removeFb(f) {
  await ElMessageBox.confirm('确定删除这条反馈吗？', '删除反馈', { type: 'warning' })
  try { await feedbackApi.remove(f.id); ElMessage.success('已删除'); load(); loadStats() } catch (e) { /* ignore */ }
}
onMounted(() => { load(); loadStats() })
</script>

<style scoped>
.fb-sum { display: flex; gap: 10px; }
.fb-sum > div { background: #fff; border-radius: 12px; padding: 8px 16px; text-align: center; box-shadow: var(--ct-shadow); min-width: 82px; }
.fb-sum b { display: block; font-size: 20px; font-weight: 800; line-height: 1.2; }
.fb-sum span { font-size: 11.5px; color: var(--ct-ink-3); }
.fb-list { display: flex; flex-direction: column; gap: 12px; min-height: 200px; }
.fb-item { display: flex; gap: 12px; padding: 14px; border: 1px solid var(--ct-line); border-radius: 14px; background: #fff; }
.fb-main { flex: 1; min-width: 0; }
.fb-top { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.fb-top .grow { flex: 1; }
.fb-top b { font-size: 14px; }
.fb-content { margin: 8px 0; font-size: 13.5px; line-height: 1.8; white-space: pre-wrap; color: #2c3e37; }
.fb-reply { background: var(--ct-green-soft); border-left: 3px solid var(--ct-green); border-radius: 0 10px 10px 0; padding: 8px 12px; margin-bottom: 8px; }
.fb-reply-head { display: flex; gap: 8px; align-items: baseline; margin-bottom: 2px; }
.fb-reply-head b { font-size: 12.5px; color: var(--ct-green-dark); }
.fb-reply p { margin: 0; font-size: 13px; line-height: 1.75; white-space: pre-wrap; }
.quote { background: #f7faf8; border-radius: 10px; padding: 10px 12px; font-size: 13px; line-height: 1.7; color: var(--ct-ink-2); margin-bottom: 12px; }
</style>
