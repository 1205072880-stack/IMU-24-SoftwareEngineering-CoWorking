<script setup>
import { computed, nextTick, onBeforeUnmount, ref } from "vue";
import CouponCatalog from "./CouponCatalog.vue";
import CouponEditor from "./CouponEditor.vue";
import CouponCampaignDetail from "./CouponCampaignDetail.vue";
import CouponCharts from "./CouponCharts.vue";
import { date, issuers, states, types, yuan } from "./format";
import { useForumList } from "../forum/useForumList";
import "./coupons.css";

const props = defineProps({ role: { type: String, required: true }, request: { type: Function, required: true }, engine: Object });
const staff = computed(() => props.role === "admin");
const url = "/marketing/coupons";
const stats = ref(null);
const analysis = ref(false);
const statsError = ref("");
const keyword = ref("");
const selected = ref("");
const filter = ref({ issuer: "", state: "", method: "", merchant: "" });
const dialog = ref(null);
const mode = ref("");
const closing = ref(false);
let closeTimer;
let previousFocus;
const current = ref(null);
const action = ref(null);
const reason = ref("");
const busy = ref(false);
const errorAction = ref("");
const notice = ref("");
const stateKeys = ["draft","upcoming","active","paused","sold_out","ended","offline","void"];
const labels = { pause: "暂停发放", resume: "恢复发放", publish: "发布活动", offline: "下架", void: "作废优惠券" };
const { items, load, error, loading, hasMore } = useForumList((page) => {
  const params = new URLSearchParams({ q: selected.value, page });
  Object.entries(filter.value).forEach(([key, value]) => { if (value) params.set(key, value); });
  return props.request(url + "?" + params);
});

async function metrics() {
  try {
    stats.value = await props.request(url + "/stats");
    statsError.value = "";
  } catch (error) {
    statsError.value = error.message;
  }
}

const percentage = (amount, base) => Number(base) ? (Number(amount)/Number(base)*100).toFixed(1) + "%" : "0.0%";
const metricsTiles = computed(() => {
  if (!stats.value) return [];
  const s = stats.value;
  return [
    ["活动总数", s.campaigns, staff.value ? "平台 " + s.platformCampaigns + " · 商家 " + s.merchantCampaigns : "本店创建"],
    ["正在发放", s.active, "领取窗口开放且有库存"],
    ["累计领取", s.issued, "领取率 " + percentage(s.issued,s.capacity)],
    ["累计核销券", s.usedTickets, "核销率 " + percentage(s.usedTickets,s.issued)],
    ["累计优惠", "¥" + yuan(Number(s.platformCents)+Number(s.merchantCents)), staff.value ? "平台 ¥"+yuan(s.platformCents)+" · 商家 ¥"+yuan(s.merchantCents) : "商家承担净额"],
    ["用券订单净额", "¥"+yuan(s.orderCents), "扣除已退款金额"],
  ];
});

function changeFilters() {
  selected.value = keyword.value.trim();
  load();
}

async function show(next, item) {
  if (closing.value) return;
  previousFocus = document.activeElement;
  mode.value = next;
  current.value = item || null;
  reason.value = errorAction.value = "";
  dialog.value.showModal();
  await nextTick();
  const firstField = next === "detail" ? null : dialog.value?.querySelector("input, textarea");
  (firstField || dialog.value?.querySelector(".coupon-dialog-close"))?.focus();
  if (next === "detail") await reloadDetail();
}

function close() {
  if (busy.value || closing.value) return;
  const finish = () => {
    dialog.value?.close();
    mode.value = "";
    closing.value = false;
    previousFocus?.focus({ preventScroll: true });
  };
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) finish();
  else {
    closing.value = true;
    closeTimer = setTimeout(finish, 180);
  }
}
onBeforeUnmount(() => clearTimeout(closeTimer));

async function reloadDetail() {
  const id = current.value?.id;
  if (!id) return;
  try {
    const latest = await props.request(url+"/"+id);
    if (mode.value === "detail" && current.value?.id === id) current.value = latest;
  } catch (problem) {
    errorAction.value = problem.message;
  }
}

function saved() {
  close();
  notice.value = "优惠券活动已保存。";
  load();
  metrics();
}

function canEdit(row) { return staff.value ? row.issuer === "platform" : row.issuer === "merchant"; }

function ask(row, key) {
  action.value = key;
  show("action",row);
}

async function confirm() {
  if (busy.value) return;
  busy.value = true;
  errorAction.value = "";
  try {
    await props.request(url+"/"+current.value.id+"/action","POST",{ action: action.value, reason: reason.value });
    notice.value = labels[action.value] + "成功。";
    busy.value = false;
    close();
    await Promise.all([load(),metrics()]);
  } catch (problem) {
    errorAction.value = problem.message;
  } finally {
    busy.value = false;
  }
}

const requireReason = computed(() => ["offline","void"].includes(action.value) ||
  (staff.value && current.value?.issuer==="merchant" && action.value==="pause"));
load();
metrics();
</script>

<template>
  <div class="coupon-marketing">
    <header class="coupon-marketing-head">
      <div><h2>{{ staff ? "优惠券运营" : "营销管理" }}</h2><p>{{ staff ? "管理平台优惠，查看商家活动与实际核销情况。" : "发放店铺优惠，查看领取和核销表现。" }}</p></div>
      <button type="button" class="coupon-button coupon-primary" @click="show('new')">新建优惠券</button>
    </header>
    <div v-if="statsError" class="coupon-feedback coupon-error" role="alert">{{ statsError }} <button type="button" class="coupon-button" @click="metrics">重试统计</button></div>
    <div v-if="stats" class="coupon-metrics">
      <article v-for="[label,value,comment] in metricsTiles" :key="label" class="coupon-metric-panel">
        <span>{{ label }}</span><strong>{{ value }}</strong><small>{{ comment }}</small>
      </article>
    </div>
    <div v-else-if="!statsError" class="coupon-skeleton" role="status" aria-label="正在读取营销统计"><i></i><i></i></div>
    <nav v-if="staff" class="coupon-tabs campaign-switch" aria-label="优惠券视图">
      <button :aria-pressed="!analysis" @click="analysis=false">活动管理</button>
      <button :aria-pressed="analysis" @click="analysis=true">核销分析</button>
    </nav>
    <CouponCharts v-if="(!staff || analysis) && stats && engine" :stats="stats" :engine="engine" />
    <section v-show="!analysis" class="coupon-metric-panel coupon-campaigns">
      <div class="coupon-detail-head"><h3>活动列表</h3><button type="button" class="coupon-button" @click="load();metrics()">刷新</button></div>
      <form class="coupon-admin-filters" aria-label="筛选活动" @submit.prevent="changeFilters">
        <input v-model="keyword" class="coupon-field" type="search" aria-label="搜索优惠券" placeholder="搜索活动名称" maxlength="80" />
        <select v-if="staff" v-model="filter.issuer" class="coupon-field" aria-label="优惠券主体筛选" @change="changeFilters">
          <option value="">全部主体</option><option v-for="(label,key) in issuers" :key="key" :value="key">{{ label }}</option>
        </select>
        <CouponCatalog v-if="staff" v-model="filter.merchant" :request="request" type="merchant" label="筛选窗口" inline @update:model-value="changeFilters" />
        <select v-model="filter.method" class="coupon-field" aria-label="优惠券类型筛选" @change="changeFilters">
          <option value="">全部类型</option><option v-for="(label,key) in types" :key="key" :value="key">{{ label }}</option>
        </select>
        <select v-model="filter.state" class="coupon-field" aria-label="活动状态筛选" @change="changeFilters">
          <option value="">全部状态</option><option v-for="key in stateKeys" :key="key" :value="key">{{ states[key] }}</option>
        </select>
        <button type="submit" class="coupon-button">搜索</button>
      </form>
      <p v-if="notice" class="coupon-feedback" role="status">{{ notice }}</p>
      <p v-if="error" class="coupon-feedback coupon-error" role="alert">{{ error }} <button class="coupon-button" type="button" @click="load()">重试</button></p>
      <el-table :data="items" v-loading="loading && !items.length" empty-text="暂无符合条件的活动">
        <el-table-column label="优惠券" min-width="190"><template #default="{row}">
          <button type="button" class="coupon-link" @click="show('detail',row)">{{ row.name }}</button>
          <small class="coupon-row-meta">{{ issuers[row.issuer] }} · {{ row.merchantName || types[row.method] }}</small>
        </template></el-table-column>
        <el-table-column label="发放状态" min-width="95"><template #default="{row}"><span class="coupon-state" :data-state="row.activity">{{ states[row.activity] }}</span></template></el-table-column>
        <el-table-column label="已领 / 总量" min-width="115"><template #default="{row}">{{ row.issuedCount }} / {{ row.totalCount }}</template></el-table-column>
        <el-table-column label="领取结束" min-width="140"><template #default="{row}">{{ date(row.claimEnd) }}</template></el-table-column>
        <el-table-column label="操作" min-width="265"><template #default="{row}">
          <button v-if="canEdit(row) && (row.state==='draft' || row.activity==='upcoming')" class="coupon-link" type="button" @click="show('edit',row)">编辑</button>
          <button v-if="canEdit(row)" class="coupon-link" type="button" @click="show('copy',row)">复制</button>
          <button v-if="canEdit(row) && row.state==='draft'" class="coupon-link" type="button" @click="ask(row,'publish')">发布</button>
          <button v-if="row.state==='published' || (staff && row.issuer==='merchant' && row.state==='paused' && !row.moderatorHold)" class="coupon-link" type="button" @click="ask(row,'pause')">暂停</button>
          <button v-if="row.state==='paused' && (staff || !row.moderatorHold)" class="coupon-link" type="button" @click="ask(row,'resume')">恢复</button>
          <button v-if="staff && !['draft','offline','void'].includes(row.state)" class="coupon-link" type="button" @click="ask(row,'offline')">下架</button>
          <button v-if="staff && !['draft','void'].includes(row.state)" class="coupon-link coupon-error" type="button" @click="ask(row,'void')">作废</button>
        </template></el-table-column>
      </el-table>
      <button v-if="hasMore" type="button" class="coupon-button coupon-more" :disabled="loading" @click="load(true)">加载更多</button>
    </section>
    <section v-if="staff && analysis && stats?.merchants?.length" class="coupon-metric-panel">
      <h3>窗口用券情况</h3>
      <el-table :data="stats.merchants">
        <el-table-column prop="name" label="窗口" min-width="180" /><el-table-column prop="orders" label="用券订单" width="120" />
        <el-table-column prop="redemptions" label="当前核销" width="120" />
        <el-table-column label="商家优惠净额"><template #default="{row}">¥{{ yuan(row.discount_cents) }}</template></el-table-column>
      </el-table>
    </section>
    <Teleport to="body">
      <dialog ref="dialog" class="coupon-marketing coupon-dialog coupon-staff-dialog" :class="{ 'coupon-closing': closing }" aria-labelledby="coupon-manage-title" @cancel.prevent="close" @click.self="close">
        <div class="coupon-dialog-inner">
          <header><h2 id="coupon-manage-title">{{ mode==="detail" ? current?.name : mode==="action" ? labels[action] : mode==="edit" ? "编辑优惠券" : mode==="copy" ? "复制优惠券" : "新建优惠券" }}</h2>
            <button type="button" class="coupon-button coupon-dialog-close" :disabled="busy" aria-label="关闭活动窗口" @click="close">×</button></header>
          <div class="coupon-dialog-content">
            <CouponCampaignDetail v-if="mode==='detail' && current" :campaign="current" :role="role" :request="request" @update="reloadDetail();load();metrics()" />
            <form v-else-if="mode==='action'" class="coupon-action-form" @submit.prevent="confirm">
              <p>{{ current?.name }}</p>
              <p class="coupon-muted">{{ action==='void' ? '未使用的券将失效，使用该券的待付款订单会取消。历史核销保留。' : ['pause','offline'].includes(action) ? '停止继续领取，已领取且未过期的有效券仍可使用。' : '生效时间与领取结束时间按活动规则执行。' }}</p>
              <label class="coupon-label" v-if="requireReason">处理原因<textarea v-model.trim="reason" class="coupon-field" maxlength="300" rows="3" required :disabled="busy"></textarea></label>
              <div class="coupon-form-actions"><button type="button" class="coupon-button" :disabled="busy" @click="close">取消</button>
                <button type="submit" class="coupon-button" :class="action==='void' ? 'coupon-danger' : 'coupon-primary'" :disabled="busy">确认{{ labels[action] }}</button></div>
            </form>
            <CouponEditor v-else-if="mode" :key="mode" :campaign="current" :copy="mode==='copy'" :role="role" :request="request" @cancel="close" @save="saved" />
            <p v-if="errorAction" class="coupon-feedback coupon-error" role="alert">{{ errorAction }}</p>
          </div>
        </div>
      </dialog>
    </Teleport>
  </div>
</template>
