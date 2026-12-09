<script setup>
import { computed } from "vue";
import { campaignScope, date, issuers, requirement, states, yuan } from "./format";

const props = defineProps({ campaign: { type: Object, required: true }, ticket: Object, preview: Boolean, received: Boolean });
const issued = computed(() => Number(props.campaign.issuedCount || 0));
const capacity = computed(() => Math.max(1, Number(props.campaign.totalCount || 1)));
const remaining = computed(() => Math.max(0, capacity.value - issued.value));
const isRate = computed(() => props.campaign.method === "rate");
const face = computed(() => isRate.value ? Number(props.campaign.value || 0) / 10 : yuan(props.campaign.value));
const inactive = computed(() => props.ticket && ["used", "expired", "void"].includes(props.ticket.state));
</script>

<template>
  <article class="coupon-ticket" :data-issuer="campaign.issuer" :class="{ 'is-inactive': inactive, 'just-received': received }">
    <div class="coupon-face">
      <span class="coupon-issuer">{{ issuers[campaign.issuer] }}</span>
      <div class="coupon-value"><small v-if="!isRate">¥</small>{{ face }}<small v-if="isRate">折</small></div>
      <span class="coupon-face-label">{{ campaign.method === "threshold" ? "满减" : isRate ? "折扣" : "直减" }}</span>
    </div>
    <div class="coupon-ticket-body">
      <div class="coupon-ticket-heading">
        <h3>{{ campaign.name || "优惠券名称" }}</h3>
        <span v-if="ticket" class="coupon-state" :data-state="ticket.state">{{ states[ticket.state] }}</span>
        <span v-else-if="campaign.audience === 'new'" class="coupon-state">首单专享</span>
      </div>
      <p class="coupon-requirement">{{ requirement(campaign) }}</p>
      <p class="coupon-scope" :title="campaignScope(campaign)">{{ campaignScope(campaign) }}</p>
      <p v-if="ticket" class="coupon-date">有效至 {{ date(ticket.expiresAt) }}</p>
      <template v-else>
        <p class="coupon-date">领取后 {{ campaign.validDays || 1 }} 天内使用<span v-if="campaign.useUntil">，最晚 {{ date(campaign.useUntil) }}</span></p>
        <p v-if="!preview" class="coupon-date">领取截止 {{ date(campaign.claimEnd) }}</p>
      </template>
      <div v-if="!ticket && !preview" class="coupon-stock">
        <progress :value="issued" :max="capacity" :aria-label="'已发 ' + issued + ' 张'"></progress>
        <span>剩余 {{ remaining }} 张</span>
      </div>
      <div v-if="$slots.actions" class="coupon-ticket-actions"><slot name="actions" /></div>
    </div>
  </article>
</template>
