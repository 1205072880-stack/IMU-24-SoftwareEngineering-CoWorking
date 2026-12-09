<script setup>
import { computed, ref, watch } from "vue";
import CouponTicket from "./CouponTicket.vue";
import CouponCatalog from "./CouponCatalog.vue";

const props = defineProps({ campaign: Object, copy: Boolean, role: String, request: Function });
const emit = defineEmits(["save", "cancel"]);
const old = props.campaign;
function localTime(value) {
  const local = new Date(value.getTime() - value.getTimezoneOffset() * 60000);
  return local.toISOString().slice(0, 16);
}
const now = new Date();
const draft = ref({
  name: props.copy ? (old.name + "（副本）").slice(0,60) : old?.name || "",
  description: old?.description || "",
  method: old?.method || "threshold",
  value: old ? old.method === "rate" ? Number(old.value) / 10 : Number(old.value) / 100 : 5,
  min: old ? Number(old.minCents) / 100 : 30,
  cap: old?.capCents ? Number(old.capCents) / 100 : "",
  totalCount: old?.totalCount || 100,
  perUser: old?.perUser || 1,
  claimStart: !props.copy && old ? old.claimStart.replace(" ", "T").slice(0,16) : localTime(now),
  claimEnd: !props.copy && old ? old.claimEnd.replace(" ", "T").slice(0,16) : localTime(new Date(now.getTime() + 7*86400000)),
  useUntil: !props.copy && old?.useUntil ? old.useUntil.replace(" ", "T").slice(0,16) : "",
  validDays: old?.validDays || 7,
  audience: old?.audience || "all",
  stackable: old?.stackable || false,
  scopes: Object.fromEntries(["canteen","merchant","dish","setmeal","student"].map(kind => [kind, [...(old?.scopes?.[kind] || [])]])),
});
const busy = ref(false);
const error = ref("");
const staff = computed(() => props.role === "admin");
const dateTime = (value) => value ? value.replace("T"," ") + ":00" : null;
const cents = (value) => Math.round(Number(value) * 100);
const value = computed(() => draft.value.method === "rate" ? Math.round(Number(draft.value.value) * 10) : cents(draft.value.value));
const sameRules = computed(() => JSON.stringify(draft.value.scopes) === JSON.stringify(
  Object.fromEntries(["canteen","merchant","dish","setmeal","student"].map(kind => [kind, old?.scopes?.[kind] || []]))
));
const preview = computed(() => ({
  ...draft.value,
  issuer: staff.value ? "platform" : "merchant",
  value: value.value,
  minCents: draft.value.method === "fixed" ? 0 : cents(draft.value.min),
  capCents: draft.value.cap ? cents(draft.value.cap) : null,
  useUntil: dateTime(draft.value.useUntil),
  scopeLabels: sameRules.value ? old?.scopeLabels : ["按表单所选范围"],
}));
watch(() => draft.value.method, (method) => {
  draft.value.value = method === "rate" ? 8 : 5;
  draft.value.min = method === "threshold" ? 30 : 0;
});

async function save() {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  const form = draft.value;
  const body = {
    name: form.name, description: form.description, method: form.method, value: value.value,
    minCents: form.method === "fixed" ? 0 : cents(form.min), capCents: form.cap ? cents(form.cap) : null,
    totalCount: form.totalCount, perUser: form.perUser, validDays: form.validDays, stackable: form.stackable,
    audience: form.audience, scopes: { ...form.scopes, student: form.audience === "targeted" ? form.scopes.student : [] },
    claimStart: dateTime(form.claimStart), claimEnd: dateTime(form.claimEnd), useUntil: dateTime(form.useUntil),
    version: old?.version,
  };
  try {
    const id = old && !props.copy ? "/" + old.id : "";
    const result = await props.request("/marketing/coupons" + id, id ? "PUT" : "POST", body);
    emit("save", result);
  } catch (problem) {
    error.value = problem.message;
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <div class="coupon-editor">
    <form class="coupon-editor-form" @submit.prevent="save">
      <fieldset :disabled="busy">
        <legend>优惠规则</legend>
        <label class="coupon-label">活动名称<input v-model.trim="draft.name" class="coupon-field" maxlength="60" required /></label>
        <label class="coupon-label">使用说明<textarea v-model.trim="draft.description" class="coupon-field" maxlength="500" rows="3" required></textarea></label>
        <div class="coupon-form-grid">
          <label class="coupon-label">优惠方式<select v-model="draft.method" class="coupon-field">
            <option value="threshold">满减</option><option value="fixed">无门槛</option><option value="rate">折扣</option>
          </select></label>
          <label class="coupon-label">{{ draft.method === "rate" ? "折扣（折）" : "优惠金额（元）" }}
            <input v-model.number="draft.value" class="coupon-field" type="number" :min="draft.method==='rate' ? '.1' : '.01'"
                   :step="draft.method==='rate' ? '.1' : '.01'" :max="draft.method==='rate' ? 9.9 : 999999.99" required />
          </label>
          <label v-if="draft.method !== 'fixed'" class="coupon-label">最低消费（元）<input v-model.number="draft.min" type="number" class="coupon-field" step=".01" :min="draft.method==='threshold' ? '0.01' : '0'" required /></label>
          <label class="coupon-label">最高优惠（元，可选）<input v-model.number="draft.cap" type="number" class="coupon-field" min=".01" step=".01" placeholder="不限制" /></label>
        </div>
        <label class="coupon-check"><input v-model="draft.stackable" type="checkbox" />允许与另一主体的可叠加券合用</label>
      </fieldset>
      <fieldset :disabled="busy">
        <legend>发放时间与库存</legend>
        <div class="coupon-form-grid">
          <label class="coupon-label">总发放量<input v-model.number="draft.totalCount" class="coupon-field" type="number" min="1" max="1000000" required /></label>
          <label class="coupon-label">每人限领<input v-model.number="draft.perUser" class="coupon-field" type="number" min="1" max="20" required /></label>
          <label class="coupon-label">领取开始<input v-model="draft.claimStart" class="coupon-field" type="datetime-local" required /></label>
          <label class="coupon-label">领取结束<input v-model="draft.claimEnd" class="coupon-field" type="datetime-local" required /></label>
          <label class="coupon-label">领取后有效天数<input v-model.number="draft.validDays" class="coupon-field" type="number" min="1" max="365" required /></label>
          <label class="coupon-label">最晚用券时间（可选）<input v-model="draft.useUntil" class="coupon-field" type="datetime-local" /></label>
        </div>
      </fieldset>
      <fieldset :disabled="busy">
        <legend>适用范围</legend>
        <label class="coupon-label">适用学生<select v-model="draft.audience" class="coupon-field">
          <option value="all">全部学生</option><option value="new">首单专享</option><option v-if="staff" value="targeted">指定学生群体</option>
        </select></label>
        <CouponCatalog v-if="draft.audience==='targeted'" v-model="draft.scopes.student" :request="request" type="student" label="指定学生" :disabled="busy" multiple />
        <div class="coupon-form-grid">
          <CouponCatalog v-if="staff" v-model="draft.scopes.canteen" :request="request" type="canteen" label="食堂（可选）" :disabled="busy" multiple />
          <CouponCatalog v-if="staff" v-model="draft.scopes.merchant" :request="request" type="merchant" label="窗口（可选）" :disabled="busy" multiple />
          <CouponCatalog v-model="draft.scopes.dish" :request="request" type="dish" label="菜品（可选）" :disabled="busy" multiple />
          <CouponCatalog v-model="draft.scopes.setmeal" :request="request" type="setmeal" label="套餐（可选）" :disabled="busy" multiple />
        </div>
        <p class="coupon-muted">留空表示适用全部。选择多个范围时，食堂和窗口条件同时满足，菜品或套餐匹配其中一项。</p>
      </fieldset>
      <p v-if="error" role="alert" class="coupon-feedback coupon-error">{{ error }}</p>
      <div class="coupon-form-actions"><button type="button" class="coupon-button" :disabled="busy" @click="emit('cancel')">取消</button>
        <button type="submit" class="coupon-button coupon-primary" :disabled="busy">{{ busy ? "保存中…" : campaign && !copy ? "保存修改" : "保存草稿" }}</button></div>
    </form>
    <aside class="coupon-preview"><h3>学生端票券预览</h3><CouponTicket :campaign="preview" preview /></aside>
  </div>
</template>
