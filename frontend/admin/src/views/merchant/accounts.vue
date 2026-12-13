<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/api/request'

const canteens = ref([])
const rows = ref([])
const total = ref(0)
const filters = reactive({ query: '', canteenId: '', state: '', page: 1 })
const mode = ref('')
const titles = { create: '新增商家', bind: '开通账号', edit: '编辑商家', password: '重置密码' }
const form = ref({})
const saving = ref(false)
const loading = ref(false)
let sequence = 0

async function fetchList(page = 1) {
  filters.page = page
  const current = ++sequence
  loading.value = true
  try {
    const result = await request.get('/merchant-accounts', { params: { ...filters } })
    if (current !== sequence) return
    if (result.code !== 1) return ElMessage.error(result.msg)
    rows.value = result.data.records
    total.value = Number(result.data.total)
  } catch { /* 网络错误由 request 统一提示 */ }
  finally { if (current === sequence) loading.value = false }
}

onMounted(async () => {
  fetchList()
  try {
    const result = await request.get('/canteen/page', {params: {page: 1, pageSize: 500}})
    if (result.code === 1) canteens.value = result.data.records
    else ElMessage.error(result.msg)
  } catch { /* request 统一提示 */ }
})

function open(action, row = {}) {
  const { merchantId, canteenId, name, windowNumber, contact, phone, username } = row
  form.value = { merchantId, canteenId, name, windowNumber, contact, phone, username, password: '' }
  mode.value = action
}

async function save() {
  if (saving.value) return
  const f = form.value
  if (!f.canteenId) return ElMessage.warning('请先选择食堂')
  if (mode.value !== 'password' && (!f.contact || !f.name || !f.windowNumber || !/^1[0-9]{10}$/.test(f.phone)))
    return ElMessage.warning('请填写窗口、联系人和 11 位手机号')
  if (mode.value !== 'edit' && f.password.trim().length < 8) return ElMessage.warning('请设置至少 8 位密码')
  saving.value = true
  try {
    const url = '/merchant-accounts/' + f.merchantId
    const result = mode.value === 'password'
      ? await request.put(url + '/password', { password: f.password })
      : mode.value === 'edit' ? await request.put(url, f) : await request.post('/merchant-accounts', f)
    if (result.code !== 1) return ElMessage.error(result.msg)
    ElMessage.success(result.data)
    mode.value = ''
    fetchList()
  } catch { /* request 统一提示 */ }
  finally { saving.value = false }
}

async function toggle(row) {
  const enabled = row.accountStatus === 0
  const open = enabled && row.shopStatus !== 2
  const action = enabled ? '启用账号' : '停用账号'
  const effect = enabled ? (open ? '同时恢复窗口营业' : '窗口仍待审核') : '同时停止营业，商家将无法登录'
  try {
    await ElMessageBox.confirm(row.name + ' · ' + effect, action, {confirmButtonText: action, cancelButtonText: '返回'})
    const result = await request.put('/merchant-accounts/' + row.merchantId + '/status', { enabled, open })
    if (result.code !== 1) return ElMessage.error(result.msg)
    ElMessage.success(result.data)
    fetchList(filters.page)
  } catch { /* 用户取消或请求已提示 */ }
}
</script>

<template>
  <section class="merchant-accounts">
    <form class="account-filters" @submit.prevent="fetchList()">
      <el-input size="large" v-model.trim="filters.query" clearable maxlength="60" prefix-icon="Search"
        placeholder="窗口、登录名、联系人或手机号" aria-label="搜索商家" @clear="fetchList()" />
      <el-select size="large" v-model="filters.canteenId" placeholder="全部食堂" clearable @change="fetchList()">
        <el-option v-for="c in canteens" :key="c.id" :value="c.id" :label="c.name" />
      </el-select>
      <el-select size="large" v-model="filters.state" placeholder="全部账号" clearable @change="fetchList()">
        <el-option value="enabled" label="已启用" /><el-option value="disabled" label="已停用" /><el-option value="unbound" label="未开通" />
      </el-select>
      <el-button size="large" native-type="submit">查询</el-button>
      <el-button size="large" type="primary" icon="Plus" @click="open('create')">新增商家</el-button>
    </form>
    <el-table v-loading="loading" :data="rows" max-height="calc(100dvh - 405px)" empty-text="没有符合条件的商家">
      <el-table-column label="商家窗口" min-width="174">
        <template #default="{ row }"><strong>{{ row.name }}</strong><div class="secondary">{{ row.canteenName }}<span v-if="row.windowNumber"> · {{ row.windowNumber }}</span></div></template>
      </el-table-column>
      <el-table-column prop="username" label="登录名" min-width="145" show-overflow-tooltip />
      <el-table-column label="联系人" min-width="135"><template #default="{ row }">
        {{ row.contact }}<div class="secondary">{{ row.phone }}</div>
      </template></el-table-column>
      <el-table-column label="营业状态" width="95"><template #default="{ row }">{{ ['停业','营业中','待审核'][row.shopStatus] }}</template></el-table-column>
      <el-table-column label="账号状态" width="95"><template #default="{ row }">
        <el-tag :type="!row.username ? 'info' : row.accountStatus ? 'success' : 'danger'">{{ !row.username ? '未开通' : row.accountStatus ? '已启用' : '已停用' }}</el-tag>
      </template></el-table-column>
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <el-button v-if="!row.username" type="primary" link @click="open('bind', row)">开通账号</el-button>
          <template v-else>
            <el-button type="primary" link @click="open('edit', row)">编辑</el-button>
            <el-button type="primary" link @click="open('password', row)">重置密码</el-button>
            <el-button :type="row.accountStatus ? 'danger' : 'success'" link @click="toggle(row)">{{ row.accountStatus ? '停用' : '启用' }}</el-button>
          </template>
        </template>
      </el-table-column>
    </el-table>
    <el-pagination layout="total, prev, pager, next" :current-page="filters.page" :page-size="10" :total="total" @current-change="fetchList" />
    <el-dialog :model-value="!!mode" :title="titles[mode]" width="480px" :close-on-click-modal="false" destroy-on-close
      @close="mode=''" @closed="form={}">
      <el-form label-width="90px" @submit.prevent="save">
        <template v-if="mode !== 'password'">
          <el-form-item label="所属食堂" required>
            <el-select v-model="form.canteenId" filterable :disabled="mode!=='create'" placeholder="选择食堂">
              <el-option v-for="c in canteens" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="窗口名称" required><el-input v-model.trim="form.name" maxlength="50" /></el-form-item>
          <el-form-item label="窗口号" required><el-input v-model.trim="form.windowNumber" maxlength="20" /></el-form-item>
          <el-form-item label="联系人" required><el-input v-model.trim="form.contact" maxlength="32" /></el-form-item>
          <el-form-item label="手机号" required><el-input v-model.trim="form.phone" maxlength="11" /></el-form-item>
        </template>
        <el-form-item label="登录名" required><el-input v-model.trim="form.username" maxlength="32" :disabled="['edit','password'].includes(mode)" placeholder="3 至 32 位英文、数字、点、横线或下划线" /></el-form-item>
        <el-form-item v-if="mode!=='edit'" label="新密码" required><el-input v-model="form.password" show-password type="password" autocomplete="new-password" maxlength="128" placeholder="至少 8 位" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="mode=''">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.merchant-accounts { max-width: 1440px; margin: auto; background: white; border: 1px solid #dce5f0; border-radius: 16px; padding: 20px; }
.account-filters { display: grid; align-items: center; grid-template-columns: minmax(180px, 1fr) minmax(135px, 20%) minmax(115px, 15%) auto auto; gap: 12px; margin-bottom: 18px; }
.account-filters .el-button { margin: 0; }
.secondary { color: #5a6c83; font-size: 12px; }
.el-pagination { margin-top: 18px; justify-content: end; }
.el-form .el-select { width: 100%; }
@media(max-width:1050px) { .account-filters { grid-template-columns: 1fr 1fr; } }
</style>
