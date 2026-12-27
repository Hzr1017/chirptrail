<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>日志审计</h2>
        <p>写操作接口自动记录操作日志，登录行为记录登录日志（含浏览器与操作系统识别）</p>
      </div>
      <div class="log-sum">
        <div><b>{{ sum.operToday ?? 0 }}</b><span>今日操作</span></div>
        <div><b>{{ sum.loginToday ?? 0 }}</b><span>今日登录</span></div>
        <div><b>{{ num(sum.operTotal) }}</b><span>操作日志总数</span></div>
        <div><b>{{ num(sum.loginTotal) }}</b><span>登录日志总数</span></div>
      </div>
    </div>

    <div class="card">
      <el-tabs v-model="tab" @tab-change="reload">
        <el-tab-pane label="操作日志" name="oper" />
        <el-tab-pane label="登录日志" name="login" />
      </el-tabs>

      <div class="toolbar">
        <el-input v-model="query.keyword" :placeholder="tab === 'oper' ? '账号 / 动作 / URL' : '账号 / IP'" clearable style="width: 240px" @keyup.enter="reload">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-if="tab === 'oper'" v-model="query.module" placeholder="业务模块" clearable style="width: 140px" @change="reload">
          <el-option v-for="mod in modules" :key="mod" :label="mod" :value="mod" />
        </el-select>
        <el-select v-model="query.status" placeholder="执行结果" clearable style="width: 130px" @change="reload">
          <el-option label="成功" :value="1" /><el-option label="失败" :value="0" />
        </el-select>
        <el-button type="primary" @click="reload">查询</el-button>
        <span class="grow"></span>
        <span class="muted small">共 {{ total }} 条</span>
      </div>

      <!-- 操作日志 -->
      <el-table v-if="tab === 'oper'" :data="records" v-loading="loading" stripe size="default">
        <el-table-column label="时间" width="160"><template #default="{ row }"><span class="small">{{ fmtDateTime(row.createTime) }}</span></template></el-table-column>
        <el-table-column label="操作人" width="130">
          <template #default="{ row }"><b>{{ row.username || '匿名' }}</b><span v-if="row.userId" class="muted small"> #{{ row.userId }}</span></template>
        </el-table-column>
        <el-table-column label="模块 · 动作" width="190">
          <template #default="{ row }"><span class="tag-soft">{{ row.module }}</span><span class="act">{{ row.action }}</span></template>
        </el-table-column>
        <el-table-column label="请求" min-width="280">
          <template #default="{ row }"><span class="mono">{{ row.method }} {{ row.url }}</span></template>
        </el-table-column>
        <el-table-column prop="costMs" label="耗时" width="86" align="right"><template #default="{ row }">{{ row.costMs }} ms</template></el-table-column>
        <el-table-column prop="ip" label="IP" width="130" />
        <el-table-column label="结果" width="86" align="center">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'" effect="light" round>{{ row.status === 1 ? '成功' : '失败' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="errorMsg" label="错误信息" min-width="160" show-overflow-tooltip><template #default="{ row }">{{ row.errorMsg || '—' }}</template></el-table-column>
      </el-table>

      <!-- 登录日志 -->
      <el-table v-else :data="records" v-loading="loading" stripe>
        <el-table-column label="时间" width="160"><template #default="{ row }"><span class="small">{{ fmtDateTime(row.createTime) }}</span></template></el-table-column>
        <el-table-column label="账号" width="150"><template #default="{ row }"><b>{{ row.username }}</b></template></el-table-column>
        <el-table-column prop="ip" label="IP 地址" width="140" />
        <el-table-column prop="browser" label="浏览器" width="140" />
        <el-table-column prop="os" label="操作系统" width="140" />
        <el-table-column label="结果" width="90" align="center">
          <template #default="{ row }"><el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'" effect="light" round>{{ row.status === 1 ? '成功' : '失败' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="msg" label="说明" min-width="200" />
      </el-table>

      <div class="pager">
        <el-pagination background layout="total, sizes, prev, pager, next" :total="total" :page-size="query.size" :page-sizes="[10, 20, 50]" :current-page="query.page"
          @current-change="(p) => { query.page = p; load() }" @size-change="(s) => { query.size = s; reload() }" />
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { logApi } from '@/api'
import { fmtDateTime, numberWithCommas } from '@/utils/format'

const tab = ref('oper')
const loading = ref(false)
const records = ref([])
const total = ref(0)
const sum = ref({})
const query = reactive({ keyword: '', module: '', status: '', page: 1, size: 10 })
const modules = ['认证', '个人中心', '观测记录', '审核', 'AI能力', '物种图鉴', '用户管理', '公告管理', '观测活动', '评价反馈', '区域管理', '系统配置', '文件']
const num = (n) => numberWithCommas(n ?? 0)

async function load() {
  loading.value = true
  try {
    const params = { keyword: query.keyword, status: query.status === '' ? undefined : query.status, page: query.page, size: query.size }
    const r = tab.value === 'oper'
      ? await logApi.oper({ ...params, module: query.module })
      : await logApi.login(params)
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }
async function loadSum() { try { const r = await logApi.summary(); sum.value = r.data || {} } catch (e) { /* ignore */ } }

onMounted(() => { load(); loadSum() })
</script>

<style scoped>
.log-sum { display: flex; gap: 10px; }
.log-sum > div { background: #fff; border-radius: 12px; padding: 8px 16px; text-align: center; box-shadow: var(--ct-shadow); min-width: 92px; }
.log-sum b { display: block; font-size: 19px; font-weight: 800; line-height: 1.2; }
.log-sum span { font-size: 11.5px; color: var(--ct-ink-3); }
.act { margin-left: 8px; font-size: 13px; }
</style>
