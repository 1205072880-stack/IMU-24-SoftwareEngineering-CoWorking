<template>
  <el-dialog
    v-model="visible"
    title="学生钱包管理"
    width="min(960px, 95vw)"
    :close-on-click-modal="false"
    :before-close="close"
  >
    <div v-loading="loading" v-if="student">
      <el-descriptions :column="3" border>
        <el-descriptions-item label="学生">{{
          student.name || "未命名"
        }}</el-descriptions-item>
        <el-descriptions-item label="手机号">{{
          student.phone
        }}</el-descriptions-item>
        <el-descriptions-item label="当前余额"
          ><strong data-testid="wallet-balance"
            >¥{{ money(student.balance) }}</strong
          ></el-descriptions-item
        >
      </el-descriptions>
      <p class="hint">
        金额单位均为元。填写的是调整后的总余额，不是充值金额；每次调整都会生成流水。
      </p>
      <el-alert
        v-if="pending"
        type="warning"
        :closable="false"
        title="本次请求尚待确认，请重试同一请求。请求编号已保留，重试不会重复调整余额。"
      />
      <el-form label-width="150px" @submit.prevent="submit" class="adjust-form">
        <el-form-item label="调整后余额（元）"
          ><el-input
            v-model="target"
            aria-label="调整后余额（元）"
            :disabled="!!pending || loading || saving"
            inputmode="decimal"
            placeholder="例如 100.00"
            style="width: 220px"
          /><span class="difference"
            >本次变动：{{ difference }}</span
          ></el-form-item
        >
        <el-form-item label="调整原因"
          ><el-input
            v-model="reason"
            aria-label="调整原因"
            :disabled="!!pending || loading || saving"
            type="textarea"
            :rows="2"
            maxlength="150"
            show-word-limit
            placeholder="例如：答辩演示钱包初始化"
        /></el-form-item>
        <el-form-item
          ><el-button
            type="primary"
            :loading="saving"
            :disabled="loading"
            @click="submit"
            >{{ pending ? "重试本次调整" : "确认调整余额" }}</el-button
          ><el-button :disabled="saving || loading" @click="refresh"
            >刷新钱包与流水</el-button
          ></el-form-item
        >
      </el-form>
      <h3>钱包流水</h3>
      <el-table :data="records" empty-text="暂无钱包流水" max-height="330">
        <el-table-column prop="create_time" label="时间" min-width="180" />
        <el-table-column label="类型" width="110"
          ><template #default="{ row }">{{
            types[row.type] || "其他"
          }}</template></el-table-column
        >
        <el-table-column label="变动（元）" width="110"
          ><template #default="{ row }"
            >{{ Number(row.amount) > 0 ? "+" : ""
            }}{{ money(row.amount) }}</template
          ></el-table-column
        >
        <el-table-column label="调整前" width="100"
          ><template #default="{ row }">{{
            money(row.balance_before)
          }}</template></el-table-column
        >
        <el-table-column label="调整后" width="100"
          ><template #default="{ row }">{{
            money(row.balance_after)
          }}</template></el-table-column
        >
        <el-table-column
          prop="description"
          label="原因 / 说明"
          min-width="180"
        />
        <el-table-column prop="order_id" label="关联订单" min-width="190" />
      </el-table>
      <div class="paging">
        <el-button
          :disabled="page === 1 || loading || saving"
          @click="
            page--;
            refresh();
          "
          >上一页</el-button
        ><span>第 {{ page }} 页（每页 50 条）</span
        ><el-button
          :disabled="records.length < 50 || loading || saving"
          @click="
            page++;
            refresh();
          "
          >下一页</el-button
        >
      </div>
    </div>
    <template #footer
      ><el-button :disabled="saving" @click="visible = false"
        >关闭</el-button
      ></template
    >
  </el-dialog>
</template>

<script setup>
import { ref, computed } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { getUserById } from "@/api/user";
import { getWalletRecords, adjustWallet } from "@/api/wallet";
const emit = defineEmits(["changed"]);
const visible = ref(false),
  loading = ref(false),
  saving = ref(false),
  student = ref(null),
  records = ref([]);
const page = ref(1),
  target = ref(""),
  reason = ref(""),
  pending = ref(null);
const types = { 1: "充值", 2: "钱包支付", 3: "退款", 4: "管理员调整", 5: "部分退款" };
const money = (value) => Number(value || 0).toFixed(2);
const validAmount = (value) =>
  /^(0|[1-9]\d{0,7})(\.\d{1,2})?$/.test(String(value));
const difference = computed(() => {
  if (!validAmount(target.value) || !student.value) return "—";
  const delta =
    Math.round(Number(target.value) * 100) -
    Math.round(Number(student.value.balance) * 100);
  return (delta > 0 ? "+" : "") + (delta / 100).toFixed(2) + " 元";
});
function key() {
  const admin = JSON.parse(localStorage.getItem("userInfo") || "{}");
  return "campus.admin.wallet.pending." + admin.id + "." + student.value.id;
}
function clearPending() {
  sessionStorage.removeItem(key());
  pending.value = null;
}
// 第一步：每次打开重新查询真实余额，避免使用用户列表的旧余额。
async function open(row) {
  student.value = { ...row };
  records.value = [];
  page.value = 1;
  reason.value = "";
  visible.value = true;
  try {
    pending.value = JSON.parse(sessionStorage.getItem(key()) || "null");
  } catch {
    pending.value = null;
  }
  await refresh();
  if (pending.value) {
    target.value = pending.value.balance;
    reason.value = pending.value.reason;
  }
}
async function refresh() {
  loading.value = true;
  try {
    const [user, ledger] = await Promise.all([
      getUserById(student.value.id),
      getWalletRecords(student.value.id, page.value),
    ]);
    if (user.code !== 1 || ledger.code !== 1)
      throw new Error(user.msg || ledger.msg || "查询失败");
    student.value = user.data;
    records.value = ledger.data;
    if (!pending.value) target.value = money(user.data.balance);
  } catch (e) {
    ElMessage.error(e.message || "钱包查询失败");
  } finally {
    loading.value = false;
  }
}
// 第二步：先校验，再明确确认学生、目标余额和变动；金额由后端事务服务落账。
async function submit() {
  if (saving.value || loading.value) return;
  if (!pending.value && (!validAmount(target.value) || !reason.value.trim())) {
    ElMessage.warning("请输入非负金额（最多两位小数）和调整原因");
    return;
  }
  saving.value = true;
  try {
    if (!pending.value) {
      await ElMessageBox.confirm(
        `学生：${student.value.name}（${student.value.phone}）\n当前余额：${money(student.value.balance)} 元\n调整后：${money(target.value)} 元\n本次变动：${difference.value}\n原因：${reason.value.trim()}`,
        "确认钱包调整",
        {
          confirmButtonText: "确认执行调整",
          cancelButtonText: "返回修改",
          type: "warning",
        },
      );
      pending.value = {
        userId: student.value.id,
        balance: money(target.value),
        expectedBalance: money(student.value.balance),
        reason: reason.value.trim(),
        requestId: crypto.randomUUID(),
      };
      sessionStorage.setItem(key(), JSON.stringify(pending.value));
    }
    // 第三步：网络错误保留原请求，刷新或重开弹窗后仍使用原编号重试。
    const res = await adjustWallet(pending.value);
    if (res.code !== 1) {
      clearPending();
      throw new Error(res.msg || "调整失败");
    }
    clearPending();
    reason.value = "";
    page.value = 1;
    ElMessage.success("余额调整已入账");
    await refresh();
    emit("changed");
  } catch (e) {
    if (e !== "cancel" && e !== "close")
      ElMessage.error(e.message || "请求未确认，请重试本次调整");
  } finally {
    saving.value = false;
  }
}
function close(done) {
  if (!saving.value) done();
}
defineExpose({ open });
</script>

<style scoped>
.hint {
  color: #667369;
  line-height: 1.8;
}
.adjust-form {
  margin-top: 24px;
}
.difference {
  margin-left: 18px;
  font-weight: 600;
}
.paging {
  display: flex;
  gap: 18px;
  align-items: center;
  justify-content: flex-end;
  margin-top: 18px;
}
</style>
