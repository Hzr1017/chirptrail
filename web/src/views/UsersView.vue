<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>用户管理</h2>
        <p>平台账号维护：管理员（ADMIN）、审核专家（EXPERT）、观测员（USER）三种角色</p>
      </div>
      <el-button type="primary" size="large" @click="openEdit(null)"><el-icon style="margin-right:4px"><Plus /></el-icon>新增用户</el-button>
    </div>

    <div class="role-row">
      <div class="role-card" v-for="r in roleCards" :key="r.role" :class="{ active: query.role === r.role }" @click="pickRole(r.role)">
        <div class="rc-ico" :style="{ background: r.bg, color: r.color }"><el-icon :size="20"><component :is="r.icon" /></el-icon></div>
        <div><b>{{ r.name }}</b><span>{{ r.desc }}</span></div>
      </div>
    </div>

    <div class="card">
      <div class="toolbar">
        <el-input v-model="query.keyword" placeholder="账号 / 昵称 / 邮箱" clearable style="width: 240px" @keyup.enter="reload">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="query.role" placeholder="全部角色" clearable style="width: 130px" @change="reload">
          <el-option label="管理员" value="ADMIN" /><el-option label="审核专家" value="EXPERT" /><el-option label="观测员" value="USER" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 120px" @change="reload">
          <el-option label="正常" :value="1" /><el-option label="已停用" :value="0" />
        </el-select>
        <el-button type="primary" @click="reload">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
        <span class="grow"></span>
        <span class="muted small">共 {{ total }} 个账号</span>
      </div>

      <el-table :data="records" v-loading="loading" stripe>
        <el-table-column label="用户" min-width="190">
          <template #default="{ row }">
            <div class="u-cell">
              <UserAvatar :user="row" :size="36" />
              <div><b>{{ row.nickname }}</b><div class="muted small">@{{ row.username }}</div></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="110">
          <template #default="{ row }"><el-tag :type="ROLE_MAP[row.role]?.type" effect="light" round size="small">{{ ROLE_MAP[row.role]?.text }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="email" label="邮箱" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.email || '—' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机" width="120"><template #default="{ row }">{{ row.phone || '—' }}</template></el-table-column>
        <el-table-column label="积分" width="90" align="center"><template #default="{ row }"><b style="color:#c07a12">{{ row.points }}</b></template></el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-switch :model-value="row.status === 1" :disabled="row.id === 1" @change="(v) => toggleStatus(row, v)" />
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="160">
          <template #default="{ row }"><span class="small muted">{{ row.lastLoginTime ? fmtDateTime(row.lastLoginTime) : '从未登录' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" link type="warning" @click="resetPwd(row)">重置密码</el-button>
            <el-button size="small" link type="danger" :disabled="row.id === 1" @click="removeUser(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <el-pagination background layout="total, sizes, prev, pager, next" :total="total" :page-size="query.size" :page-sizes="[10, 20, 50]" :current-page="query.page"
          @current-change="(p) => { query.page = p; load() }" @size-change="(s) => { query.size = s; reload() }" />
      </div>
    </div>

    <el-dialog v-model="editVisible" :title="form.id ? '编辑用户' : '新增用户'" width="560px" :close-on-click-modal="false">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="84px">
        <el-form-item label="账号" prop="username">
          <el-input v-model.trim="form.username" :disabled="!!form.id" placeholder="4~20 位，字母开头，可含数字下划线" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname"><el-input v-model.trim="form.nickname" placeholder="2~16 个字符" /></el-form-item>
        <el-form-item label="角色" prop="role">
          <el-radio-group v-model="form.role" :disabled="form.id === 1">
            <el-radio-button label="USER">观测员</el-radio-button>
            <el-radio-button label="EXPERT">审核专家</el-radio-button>
            <el-radio-button label="ADMIN">管理员</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="邮箱" prop="email"><el-input v-model.trim="form.email" placeholder="选填" /></el-form-item>
        <el-form-item label="手机" prop="phone"><el-input v-model.trim="form.phone" placeholder="选填，11 位手机号" /></el-form-item>
        <el-form-item v-if="!form.id" label="初始密码">
          <el-input v-model="form.password" placeholder="默认 123456abc，需包含字母与数字" />
        </el-form-item>
        <el-form-item v-else label="个人简介"><el-input v-model="form.bio" type="textarea" :rows="2" maxlength="200" placeholder="选填" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveUser">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import UserAvatar from '@/components/UserAvatar.vue'
import { userApi } from '@/api'
import { fmtDateTime, ROLE_MAP } from '@/utils/format'

const loading = ref(false)
const saving = ref(false)
const records = ref([])
const total = ref(0)
const query = reactive({ keyword: '', role: '', status: null, page: 1, size: 10 })
const roleCards = [
  { role: '', name: '全部账号', desc: '查看平台所有用户', icon: 'UserFilled', bg: '#e8f4ee', color: '#1f7a5a' },
  { role: 'ADMIN', name: '管理员', desc: '系统配置、用户与内容管理', icon: 'Setting', bg: '#fdecea', color: '#c0392b' },
  { role: 'EXPERT', name: '审核专家', desc: '审核观测、维护物种图鉴', icon: 'Finished', bg: '#fdf3e1', color: '#c07a12' },
  { role: 'USER', name: '观测员', desc: '上报观测、参与活动与问答', icon: 'User', bg: '#e8f1fb', color: '#3b82c4' }
]

const editVisible = ref(false)
const formRef = ref()
const form = reactive(emptyForm())
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }, { pattern: /^[a-zA-Z][a-zA-Z0-9_]{3,19}$/, message: '4~20 位，字母开头，可含数字下划线', trigger: 'blur' }],
  nickname: [{ required: true, message: '请输入昵称', trigger: 'blur' }, { min: 2, max: 16, message: '长度 2~16 个字符', trigger: 'blur' }],
  role: [{ required: true, message: '请选择角色', trigger: 'change' }],
  email: [{ pattern: /^[\w.+-]+@[\w-]+(\.[\w-]+)+$/, message: '邮箱格式不正确', trigger: 'blur' }],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }]
}
function emptyForm() { return { id: null, username: '', nickname: '', role: 'USER', email: '', phone: '', password: '', bio: '' } }

async function load() {
  loading.value = true
  try {
    const r = await userApi.page({ ...query, status: query.status === null || query.status === '' ? undefined : query.status })
    records.value = r.data.records || []
    total.value = r.data.total || 0
  } catch (e) { /* ignore */ } finally { loading.value = false }
}
function reload() { query.page = 1; load() }
function resetQuery() { Object.assign(query, { keyword: '', role: '', status: null, page: 1 }); load() }
function pickRole(role) { query.role = role; reload() }

function openEdit(row) {
  Object.assign(form, emptyForm())
  if (row) Object.assign(form, { id: row.id, username: row.username, nickname: row.nickname, role: row.role, email: row.email || '', phone: row.phone || '', bio: row.bio || '' })
  editVisible.value = true
}
async function saveUser() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (form.id) {
      await userApi.update(form.id, { nickname: form.nickname, role: form.role, email: form.email, phone: form.phone, bio: form.bio })
      ElMessage.success('保存成功')
    } else {
      await userApi.create({ username: form.username, nickname: form.nickname, role: form.role, email: form.email, phone: form.phone, password: form.password || '123456abc' })
      ElMessage.success('新增成功，初始密码 123456abc')
    }
    editVisible.value = false
    load()
  } catch (e) { /* ignore */ } finally { saving.value = false }
}
async function toggleStatus(row, v) {
  try {
    await userApi.updateStatus(row.id, v ? 1 : 0)
    row.status = v ? 1 : 0
    ElMessage.success(v ? '账号已启用' : '账号已停用')
  } catch (e) { /* ignore */ }
}
async function resetPwd(row) {
  await ElMessageBox.confirm(`将「${row.nickname}」的密码重置为默认密码 123456abc？`, '重置密码', { type: 'warning' })
  try {
    const r = await userApi.resetPassword(row.id)
    ElMessage.success(`密码已重置为：${r.data}`)
  } catch (e) { /* ignore */ }
}
async function removeUser(row) {
  await ElMessageBox.confirm(`确定删除用户「${row.nickname}」（@${row.username}）吗？若该用户已有观测记录将无法删除。`, '删除用户', { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' })
  try {
    await userApi.remove(row.id)
    ElMessage.success('删除成功')
    load()
  } catch (e) { /* ignore */ }
}

onMounted(load)
</script>

<style scoped>
.role-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; margin-bottom: 16px; }
.role-card { background: #fff; border-radius: 14px; padding: 14px 16px; display: flex; align-items: center; gap: 12px; cursor: pointer; border: 1.5px solid transparent; box-shadow: var(--ct-shadow); transition: all .15s; }
.role-card:hover { transform: translateY(-2px); }
.role-card.active { border-color: var(--ct-green); background: var(--ct-green-soft); }
.rc-ico { width: 40px; height: 40px; border-radius: 12px; display: flex; align-items: center; justify-content: center; flex-shrink: 0; }
.role-card b { display: block; font-size: 14px; }
.role-card span { font-size: 12px; color: var(--ct-ink-3); }
.u-cell { display: flex; align-items: center; gap: 10px; }
.u-cell b { font-size: 13.5px; }
@media (max-width: 1200px) { .role-row { grid-template-columns: repeat(2, 1fr); } }
</style>
