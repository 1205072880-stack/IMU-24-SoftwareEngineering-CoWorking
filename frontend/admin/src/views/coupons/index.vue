<script setup>
import { engine } from "../../../../shared/coupons/chart-engine";
import CouponAdmin from "../../../../shared/coupons/CouponAdmin.vue";
import { couponRequest } from "@/api/coupons";
</script>

<template>
  <CouponAdmin role="admin" :request="couponRequest" :engine="engine" />
</template>
