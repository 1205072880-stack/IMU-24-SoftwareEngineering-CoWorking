<script setup>
import { ref, watch } from "vue";
import { api } from "../api";
import AppIcon from "./AppIcon.vue";
import { issuers, requirement, yuan } from "../../../shared/coupons/format";

const props = defineProps({ merchant: { type: [String,Number], required: true } });
defineEmits(["open"]);
const items = ref([]);
watch(() => props.merchant, async (id, previous, onCleanup) => {
  const active = new AbortController();
  onCleanup(() => active.abort());
  items.value = [];
  try {
    const data = await api("/student/coupons/window/" + id,"GET",undefined,active.signal);
    if (!active.signal.aborted) items.value = data;
  } catch {
    // The independent coupon centre stays available if this compact preview cannot load.
  }
}, { immediate: true });
</script>

<template>
  <section v-if="items.length" class="coupon-theme coupon-window-offers" aria-label="本窗口可领优惠">
    <div class="coupon-window-heading"><AppIcon name="coupons" /><h3>本窗口可领</h3></div>
    <div class="coupon-window-list">
      <button v-for="item in items" :key="item.id" type="button" class="coupon-window-card" :data-issuer="item.issuer" @click="$emit('open')">
        <b>{{ item.method === "rate" ? Number(item.value)/10+"折" : "减 ¥"+yuan(item.value) }}</b>
        <span><strong>{{ item.name }}</strong><small>{{ issuers[item.issuer] }} · {{ requirement(item) }}</small></span>
      </button>
    </div>
  </section>
</template>
