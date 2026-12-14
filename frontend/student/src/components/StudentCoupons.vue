<script setup>
import { computed, nextTick, ref, watch, onMounted } from "vue";
import CouponTicket from "../../../shared/coupons/CouponTicket.vue";
import { date, campaignScope, states, yuan } from "../../../shared/coupons/format";
import { requestKey } from "../../../shared/forum/forum-api";
import { useForumList } from "../../../shared/forum/useForumList";
import { api } from "../api";
import StudentGlassPanel from "./StudentGlassPanel.vue";
import AppIcon from "./AppIcon.vue";
import "../../../shared/coupons/coupons.css";

const props = defineProps({ merchant: Object, startScoped: Boolean, startPack: Boolean });
const emit = defineEmits(["use"]);
const mode = ref(props.startPack ? "pack" : "center");
const group = ref("all");
const own = ref("available");
const scoped = ref(props.startScoped ? String(props.merchant?.id || "") : "");
const windows = ref([]);
onMounted(async () => {
  try { windows.value = await api("/merchant/list?status=1&pageSize=100"); }
  catch (e) { feedback.value = e.message; }
});
const working = ref(null);
const feedback = ref("");
const detail = ref(null);
const detailPanel = ref(null);
let detailTrigger;
const history = ref([]);
const historyError = ref("");
const requestKeys = new Map();
const receivedId = ref(null);
const groups = { all: "全部", platform: "平台券", merchant: "商家券", soon: "即将结束", new: "首单专享" };
const statuses = { available: "可使用", soon: "即将过期", locked: "已锁定", used: "已使用", expired: "已过期", void: "已失效" };
const labels = { active: "立即领取", claimed: "已领取", sold_out: "已抢完", upcoming: "未开始", ended: "已结束", ineligible: "仅限首单" };
const isCenter = computed(() => mode.value === "center");
const { items, loading, error, load, hasMore } = useForumList((page, signal) => {
  const params = new URLSearchParams(isCenter.value ? { tab: group.value, page } : { state: own.value, page });
  if (isCenter.value && scoped.value) params.set("merchant", scoped.value);
  return api("/student/coupons/" + (isCenter.value ? "center?" : "pack?") + params, "GET", undefined, signal);
});
watch([mode,group,own,scoped], () => {
  detail.value = null;
  feedback.value = "";
  load();
}, { immediate: true });

async function claim(campaign) {
  if (working.value) return;
  working.value = campaign.id;
  const id = campaign.id;
  const key = requestKeys.get(id) || requestKey();
  requestKeys.set(id, key);
  feedback.value = "";
  try {
    await api("/student/coupons/" + id + "/claim", "POST", { requestKey: key });
    requestKeys.delete(id);
    receivedId.value = id;
    feedback.value = "领取成功，已放入我的卡包。";
    await load();
  } catch (problem) {
    feedback.value = problem.message;
    await load();
  } finally {
    working.value = null;
  }
}

async function show(item) {
  detailTrigger = document.activeElement;
  detail.value = item;
  history.value = [];
  historyError.value = "";
  await nextTick();
  detailPanel.value?.focus();
  if (isCenter.value) return;
  try {
    const entries = await api("/student/coupons/tickets/" + item.id + "/history");
    if (detail.value === item) history.value = entries;
  } catch (problem) {
    if (detail.value === item) historyError.value = problem.message;
  }
}
function closeDetail() {
  detail.value = null;
  nextTick(() => detailTrigger?.focus({ preventScroll: true }));
}

const chosen = computed(() => isCenter.value ? detail.value : detail.value?.campaign);

</script>

<template>
  <main class="student-main coupons-main coupon-theme student-coupons">
    <div class="heading">
      <div>
        <p class="eyebrow">食堂优惠</p>
        <h1>{{ isCenter ? "领券中心" : "我的优惠券" }}</h1>
        <p class="muted">{{ isCenter ? "查看平台和各个窗口正在发放的优惠。" : "查看已领取的券和使用记录。" }}</p>
      </div>
      <div class="coupon-tabs coupon-view-tabs">
        <button type="button" :aria-pressed="isCenter" @click="mode = 'center'"><AppIcon name="coupons" />领券中心</button>
        <button type="button" :aria-pressed="!isCenter" @click="mode = 'pack'"><AppIcon name="wallet" />我的卡包</button>
      </div>
    </div>
    <StudentGlassPanel material="toolbar" class="coupon-toolbar" :tilt="false">
      <nav v-if="isCenter" class="coupon-tabs" aria-label="优惠券类别">
        <button v-for="(label,key) in groups" :key="key" type="button" :aria-pressed="group === key" @click="group=key">{{ label }}</button>
      </nav>
      <nav v-else class="coupon-tabs" aria-label="卡包状态">
        <button v-for="(label,key) in statuses" :key="key" type="button" :aria-pressed="own === key" @click="own=key">{{ label }}</button>
      </nav>
      <label v-if="isCenter" class="window-filter">适用窗口
        <select v-model="scoped" class="coupon-field" aria-label="适用窗口">
          <option value="">全部窗口</option>
          <option v-for="shop in windows" :key="shop.id" :value="String(shop.id)">{{shop.name}}</option>
        </select>
      </label>
    </StudentGlassPanel>
    <p v-if="feedback" class="coupon-feedback" role="status">{{ feedback }}</p>
    <section v-if="detail && chosen" ref="detailPanel" class="coupon-detail" tabindex="-1" aria-label="优惠券详情">
      <div class="coupon-detail-head"><h2>{{ chosen.name }}</h2><button class="coupon-button" type="button" @click="closeDetail">关闭规则</button></div>
      <p>{{ chosen.description }}</p>
      <dl><dt>使用范围</dt><dd>{{ campaignScope(chosen) }}</dd><dt>叠加规则</dt><dd>{{ chosen.stackable ? "可与允许叠加的另一主体优惠券合用" : "单独使用" }}</dd>
        <dt>使用期限</dt><dd>{{ isCenter ? "领取后 " + chosen.validDays + " 天" : "至 " + date(detail.expiresAt) }}</dd>
      </dl>
      <template v-if="!isCenter"><h3>使用记录</h3>
        <p v-if="historyError" role="alert">{{ historyError }}</p>
        <p v-else-if="!history.length">暂无记录。</p>
        <ul v-else><li v-for="entry in history" :key="entry.order_id">订单 {{ entry.number }} · {{ states[entry.state] }} · 优惠 ¥{{ yuan(entry.discount_cents) }}</li></ul>
      </template>
    </section>
    <div v-if="error" class="coupon-feedback coupon-error" role="alert">{{ error }} <button class="coupon-button" type="button" @click="load()">重试</button></div>
    <div v-if="loading && !items.length" class="coupon-grid" role="status" aria-label="正在加载优惠券">
      <div v-for="i in 4" :key="i" class="coupon-skeleton"><i></i><i></i></div>
    </div>
    <div v-else-if="!items.length && !error" class="coupon-empty"><AppIcon name="coupons" /><h2>{{ isCenter ? "这个分类暂无活动" : "这里还没有优惠券" }}</h2><p>{{ isCenter ? "可切换到其他分类查看。" : "去领券中心看看正在发放的优惠。" }}</p></div>
    <div v-else class="coupon-grid">
      <CouponTicket v-for="(item,i) in items" :key="item.id" :campaign="isCenter ? item : item.campaign"
                    :ticket="isCenter ? undefined : item" :received="isCenter && receivedId === item.id" :style="{ '--coupon-delay': Math.min(i,5)*35+'ms' }">
        <template #actions>
          <button class="coupon-button" type="button" @click="show(item)">详情</button>
          <button v-if="isCenter" class="coupon-button coupon-primary" type="button" :disabled="item.claimState !== 'active' || working !== null" @click="claim(item)">
            {{ working === item.id ? '领取中…' : labels[item.claimState] || states[item.claimState] }}
          </button>
          <button v-else-if="item.state === 'available'" class="coupon-button coupon-primary" type="button" @click="emit('use',item)">立即使用</button>
        </template>
      </CouponTicket>
    </div>
    <button v-if="hasMore" class="coupon-button coupon-more" :disabled="loading" type="button" @click="load(true)">加载更多</button>
  </main>
</template>
