<script setup>
import { computed, ref } from "vue";
import { requestKey } from "../forum/forum-api";
import { yuan } from "./format";
import "./coupons.css";

const props = defineProps({ order: { type: Object, required: true }, request: { type: Function, required: true } });
const emit = defineEmits(["saved"]);
const opened = ref(false);
const busy = ref(false);
const error = ref("");
const reason = ref("");
const quantities = ref({});
let pending;

const lines = computed(() => (props.order.orderDetails || []).map((line) => {
  const discount = props.order.couponSummary?.lines?.find((item) => item.line_id === line.id);
  return { ...line, remaining: Number(line.number) - Number(discount?.refunded_quantity || 0) };
}).filter((line) => line.remaining > 0));
const canRefund = computed(() => {
  const validOrder = [2,3,4,5].includes(props.order.status) && props.order.refundStatus !== 2;
  return validOrder && props.order.couponSummary?.lines?.length && lines.value.reduce((sum,line) => sum + line.remaining,0) > 1;
});
async function submit() {
  if (busy.value) return;
  const selected = Object.fromEntries(Object.entries(quantities.value).filter(([,qty]) => Number(qty)>0));
  const count = Object.values(selected).reduce((sum,qty) => sum + Number(qty),0);
  if (!count || count >= lines.value.reduce((sum,line) => sum + line.remaining,0)) {
    error.value = !count ? "请填写至少一项退款数量。" : "退回全部剩余餐品，请使用整单退款。";
    return;
  }
  error.value = "";
  busy.value = true;
  const change = JSON.stringify([reason.value,selected]);
  if (pending?.change !== change) pending = { change, key: requestKey() };
  try {
    const result = await props.request("/payment/refund/" + props.order.id + "/items","POST",{
      requestKey: pending.key, reason: reason.value, quantities: selected,
    });
    pending = undefined;
    opened.value = false;
    quantities.value = {};
    reason.value = "";
    emit("saved", "部分退款 ¥" + yuan(result.refundCents) + " 已退回学生钱包。");
  } catch (problem) {
    error.value = problem.message;
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <div v-if="order.couponSummary?.lines?.length" class="coupon-marketing coupon-refund">
    <p v-if="Number(order.couponSummary.partialRefundCents)">部分退款累计 ¥{{ yuan(order.couponSummary.partialRefundCents) }}</p>
    <button v-if="canRefund && !opened" type="button" class="coupon-button" @click="opened=true">部分退款</button>
    <form v-if="canRefund && opened" class="coupon-action-form" @submit.prevent="submit">
      <h3>按餐品退回实付金额</h3>
      <p class="coupon-muted">后端按原订单的优惠分摊计算。部分退款后，优惠券仍已核销。</p>
      <label v-for="line in lines" :key="line.id" class="coupon-refund-line">
        <span>{{ line.name }}（可退 {{ line.remaining }} 份）</span>
        <input v-model.number="quantities[line.id]" type="number" class="coupon-field" :aria-label="line.name+'退款数量'" min="0" :max="line.remaining" step="1" placeholder="0" :disabled="busy" />
      </label>
      <label class="coupon-label">退款原因<textarea v-model.trim="reason" class="coupon-field" rows="2" maxlength="150" required :disabled="busy"></textarea></label>
      <p v-if="error" class="coupon-error" role="alert">{{ error }}</p>
      <div class="coupon-form-actions">
        <button type="button" class="coupon-button" :disabled="busy" @click="opened=false">取消</button>
        <button type="submit" class="coupon-button coupon-primary" :disabled="busy">{{ busy ? "正在退款…" : "确认部分退款" }}</button>
      </div>
    </form>
  </div>
</template>
