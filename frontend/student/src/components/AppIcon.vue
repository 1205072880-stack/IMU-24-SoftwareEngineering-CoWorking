<script setup>
defineProps({ name: { type: String, required: true } });
const paths = {
  assistant: ["M10 4c.6 5.6 2.4 7.4 8 8-5.6.6-7.4 2.4-8 8-.6-5.6-2.4-7.4-8-8 5.6-.6 7.4-2.4 8-8Z", "M19 2v6M16 5h6M19 16v4m-2-2h4"],
  phone: ["M7 3H4a1 1 0 0 0-1 1c0 9.4 7.6 17 17 17a1 1 0 0 0 1-1v-4l-5-2-2 2c-3-1.5-4.5-3-6-6l2-2-2-5Z"],
  menu: ["M4 4h6v6H4z", "M14 4h6v6h-6z", "M4 14h6v6H4z", "M14 14h6v6h-6z"],
  orders: ["M6 3h12v18l-3-2-3 2-3-2-3 2z", "M9 8h6M9 12h6"],
  coupons: ["M3 7h18v3a2 2 0 0 0 0 4v3H3v-3a2 2 0 0 0 0-4z", "M14 7v2m0 2v2m0 2v2"],
  wallet: [
    "M4 7V5a2 2 0 0 1 2-2h12v4",
    "M4 7h16v14H4z",
    "M20 12h-6v4h6",
    "M17 14h.01",
  ],
  bag: ["M5 7h14l1 14H4z", "M9 8V6a3 3 0 0 1 6 0v2"],
  search: ["M16 16l5 5", "M18 10A8 8 0 1 1 2 10a8 8 0 0 1 16 0"],
  meal: [
    "M6 12a6 6 0 1 0 12 0 6 6 0 0 0-12 0",
    "M9 12a3 3 0 0 0 3 3",
    "M2 3v6m3-6v6M2 6h3M3.5 9v12",
    "M22 3c-3 2-3 6 0 7v11M22 3v7",
  ],
  leaf: ["M20 4C10 3 4 6 5 13c1 6 10 8 13 0 1-3 1-6 2-9", "M4 21l10-10"],
  pin: [
    "M19 10c0 6-7 11-7 11S5 16 5 10a7 7 0 1 1 14 0",
    "M15 10a3 3 0 1 1-6 0 3 3 0 0 1 6 0",
  ],
  navigation: ["M4 6h16M4 12h16M4 18h16"],
  close: ["m6 6 12 12M18 6 6 18"],
  eye: [
    "M2 12s3-7 10-7 10 7 10 7-3 7-10 7S2 12 2 12",
    "M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0",
  ],
  eyeOff: [
    "m3 3 18 18",
    "M10 5a10 10 0 0 1 12 7 15 15 0 0 1-3 4",
    "M6 6a15 15 0 0 0-4 6s3 7 10 7a11 11 0 0 0 5-1",
    "M9 9a4 4 0 0 0 6 6",
  ],
  arrow: ["M4 12h16m-6-6 6 6-6 6"],
};
</script>
<template>
  <svg
    class="app-icon"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.5"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
    focusable="false"
  >
    <path v-for="(d, i) in paths[name] || paths.menu" :key="i" :d="d" />
  </svg>
</template>
<style scoped>
.app-icon {
  display: inline-block;
  width: 20px;
  height: 20px;
  flex: 0 0 auto;
  vertical-align: middle;
}
</style>
