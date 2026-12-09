<script setup>
import { computed, nextTick, onBeforeUnmount, ref, watch } from "vue";
import { api } from "../api";
import AppIcon from "./AppIcon.vue";
import { campaignScope, date, issuers, yuan } from "../../../shared/coupons/format";
import "../../../shared/coupons/coupons.css";

const props = defineProps({ cart: { type: Array, required: true }, preferred: Object, disabled: Boolean });
const emit = defineEmits(["quote"]);
const data = ref(null);
const loading = ref(false);
const error = ref("");
const selection = ref({ automatic: true, ticketIds: [] });
const draft = ref(null);
const dialog = ref(null);
const trigger = ref(null);
const closing = ref(false);
let request, draftRequest, closeTimer;
const applied = computed(() => data.value?.selected);
const byIssuer = (issuer) => (data.value?.options || []).filter((option) => option.ticket.campaign.issuer === issuer)
  .sort((first, second) => Number(Boolean(first.reason)) - Number(Boolean(second.reason)) ||
    Number(second.discountCents) - Number(first.discountCents));
const selectedIds = computed(() => draft.value?.ticketIds || []);
const draftPlan = ref(null);
const draftError = ref("");
const draftBusy = ref(false);
const hasChoices = computed(() => Boolean(data.value?.options.length));

function loadPath(choice, signal) {
  return api("/student/coupons/quote", "POST", choice, signal);
}

async function refresh() {
  request?.abort();
  if (!props.cart.length) return;
  const active = new AbortController();
  request = active;
  loading.value = true;
  error.value = "";
  emit("quote", null, true);
  try {
    const quote = await loadPath(selection.value, active.signal);
    if (active.signal.aborted) return;
    data.value = quote;
    emit("quote", quote.selected ? {
      // Submit precisely the checked tickets and amount so price or rule changes require confirmation.
      ids: [quote.selected.platformId, quote.selected.merchantId].filter(Boolean),
      amount: quote.selected.payableCents,
    } : null, false);
    if (quote.selectionError) error.value = quote.selectionError;
  } catch (problem) {
    if (active.signal.aborted) return;
    error.value = problem.message;
    emit("quote", null, false);
  } finally {
    if (request === active) loading.value = false;
  }
}

function setPreferred(ticket) {
  if (ticket) selection.value = { automatic: false, ticketIds: [ticket.id] };
  else selection.value = { automatic: true, ticketIds: [] };
  refresh();
}

async function open() {
  if (dialog.value.open) return;
  draft.value = { ...selection.value, ticketIds: [...selection.value.ticketIds] };
  draftPlan.value = data.value?.selected;
  draftError.value = data.value?.selectionError || "";
  dialog.value.showModal();
  await nextTick();
  dialog.value?.querySelector(".coupon-dialog-close")?.focus();
}

function close() {
  if (closing.value) return;
  draftRequest?.abort();
  draftBusy.value = false;
  const finish = () => {
    dialog.value?.close();
    closing.value = false;
    trigger.value?.focus({ preventScroll: true });
  };
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) finish();
  else {
    closing.value = true;
    closeTimer = setTimeout(finish, 190);
  }
}

async function choose(next) {
  draft.value = next;
  draftRequest?.abort();
  const active = new AbortController();
  draftRequest = active;
  draftBusy.value = true;
  draftError.value = "";
  draftPlan.value = null;
  try {
    const quote = await loadPath(next, active.signal);
    if (active.signal.aborted) return;
    draftPlan.value = quote.selected;
    draftError.value = quote.selectionError || "";
  } catch (problem) {
    if (!active.signal.aborted) draftError.value = problem.message;
  } finally {
    if (active === draftRequest) draftBusy.value = false;
  }
}

function pick(option, issuer) {
  const source = draft.value.automatic
    ? [draftPlan.value?.platformId, draftPlan.value?.merchantId].filter(Boolean)
    : selectedIds.value;
  const ids = source.filter((id) => !byIssuer(issuer).some((row) => row.ticket.id === id));
  if (!source.includes(option.ticket.id)) ids.push(option.ticket.id);
  choose({ automatic: false, ticketIds: ids });
}

function apply() {
  selection.value = draft.value;
  close();
  refresh();
}

watch(() => props.preferred, setPreferred, { immediate: true });
watch(() => props.cart, refresh);
onBeforeUnmount(() => {
  request?.abort();
  draftRequest?.abort();
  clearTimeout(closeTimer);
});
</script>

<template>
  <section class="coupon-theme coupon-checkout" aria-label="订单优惠">
    <button ref="trigger" class="coupon-button coupon-checkout-trigger" type="button" :disabled="disabled || loading" @click="open">
      <AppIcon name="coupons" /><span>优惠券</span><strong>{{ loading ? "计算中…" : applied?.platformCents > 0 || applied?.merchantCents > 0 ? "省 ¥" + yuan(Number(applied.platformCents) + Number(applied.merchantCents)) : hasChoices ? "选择优惠券" : "查看优惠" }}</strong><AppIcon name="arrow" />
    </button>
    <p v-if="error" class="coupon-error coupon-pricing-error" role="alert">{{ error }} <button type="button" class="coupon-button" @click="refresh">重新试算</button>
      <button v-if="data?.selectionError" type="button" class="coupon-button" @click="setPreferred(null)">恢复推荐</button></p>
    <dl v-if="applied" class="coupon-totals" aria-live="polite">
      <div><dt>商品金额</dt><dd>¥{{ yuan(data.subtotalCents) }}</dd></div>
      <div v-if="Number(applied.platformCents)"><dt>平台优惠</dt><dd>−¥{{ yuan(applied.platformCents) }}</dd></div>
      <div v-if="Number(applied.merchantCents)"><dt>商家优惠</dt><dd>−¥{{ yuan(applied.merchantCents) }}</dd></div>
      <div class="coupon-payable"><dt>预计实付</dt><dd :key="applied.payableCents">¥{{ yuan(applied.payableCents) }}</dd></div>
    </dl>
    <Teleport to="body">
      <dialog ref="dialog" class="graphite-theme coupon-theme coupon-dialog" :class="{ 'coupon-closing': closing }" aria-labelledby="coupon-select-title"
              @cancel.prevent="close" @click.self="close">
        <div class="coupon-dialog-inner">
          <header><div><h2 id="coupon-select-title">选择订单优惠</h2><p>每单可各选一张平台券和商家券，叠加以两张券的规则为准。</p></div>
            <button class="coupon-button coupon-dialog-close" type="button" aria-label="关闭优惠券选择" @click="close"><AppIcon name="close" /></button></header>
          <div v-if="draft" class="coupon-dialog-content">
            <div class="coupon-tabs coupon-modes" aria-label="选券方式">
              <button type="button" :aria-pressed="draft.automatic" @click="choose({ automatic: true, ticketIds: [] })">推荐最省</button>
              <button type="button" :aria-pressed="!draft.automatic && !selectedIds.length" @click="choose({ automatic: false, ticketIds: [] })">不使用优惠券</button>
            </div>
            <section v-for="issuer in ['platform','merchant']" :key="issuer" class="coupon-choice-group">
              <h3>{{ issuers[issuer] }}</h3>
              <p v-if="!byIssuer(issuer).length" class="coupon-muted">卡包里暂无此类优惠券。</p>
              <button v-for="item in byIssuer(issuer)" :key="item.ticket.id" type="button" class="coupon-choice"
                      :aria-pressed="draft.automatic ? [draftPlan?.platformId,draftPlan?.merchantId].includes(item.ticket.id) : selectedIds.includes(item.ticket.id)"
                      :disabled="Boolean(item.reason)" @click="pick(item,issuer)">
                <span><strong>{{ item.ticket.campaign.name }}</strong>
                  <small>{{ item.reason || campaignScope(item.ticket.campaign) + ' · 至 ' + date(item.ticket.expiresAt) }}</small>
                </span>
                <b v-if="!item.reason">−¥{{ yuan(item.ticket.id === draftPlan?.platformId ? draftPlan.platformCents :
                  item.ticket.id === draftPlan?.merchantId ? draftPlan.merchantCents : item.discountCents) }}</b>
              </button>
            </section>
            <p v-if="draftError" role="alert" class="coupon-error">{{ draftError }}</p>
          </div>
          <footer class="coupon-selection-footer">
            <div v-if="draftPlan" aria-live="polite" class="coupon-selection-price">
              <span v-if="Number(draftPlan.platformCents)">平台优惠 −¥{{ yuan(draftPlan.platformCents) }}</span>
              <span v-if="Number(draftPlan.merchantCents)">商家优惠 −¥{{ yuan(draftPlan.merchantCents) }}</span>
              <div>预计实付 <strong :key="draftPlan.payableCents">¥{{ yuan(draftPlan.payableCents) }}</strong></div>
            </div>
            <div v-else class="coupon-muted" aria-live="polite">{{ draftBusy ? '正在试算…' : '请选择可用组合' }}</div>
            <button type="button" class="coupon-button coupon-primary" :disabled="!draftPlan || draftBusy" @click="apply">确认优惠</button>
          </footer>
        </div>
      </dialog>
    </Teleport>
  </section>
</template>
