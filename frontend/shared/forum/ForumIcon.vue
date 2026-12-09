<script setup>
defineProps({ name: { type: String, required: true } });
const paths = {
  forum: "M20 11.5a7.7 7.7 0 0 1-8 7.5 8.6 8.6 0 0 1-3.2-.6L4 20l1.4-4A7.1 7.1 0 0 1 4 11.5a8 8 0 0 1 16 0ZM8.5 11.5h.1m3.4 0h.1m3.4 0h.1",
  all: "M4 5h16v14H4zM8 9h8m-8 5h5",
  hot: "M13 3c1 5-3 5-3 9-1.4-.5-2.4-1.5-2.8-3A6.8 6.8 0 0 0 5 14a7 7 0 0 0 14 0c0-4-2.6-7.2-6-11Z",
  food: "M4 3v5a3 3 0 0 0 6 0V3M7 3v18m11-18c-2 2-3 5-3 9h4m0-9v18",
  chat: "M5 5h14v10h-7l-4 4v-4H5zM9 9h6m-6 3h3",
  feedback: "M5 4h14v16H5zM8 8h8m-8 4h8m-8 4h5",
  shop: "M4 10l2-6h12l2 6M4 10a2 2 0 0 0 4 0 2 2 0 0 0 4 0 2 2 0 0 0 4 0 2 2 0 0 0 4 0M6 13v7h12v-7m-8 7v-5h4v5",
  user: "M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0ZM5 20a7 7 0 0 1 14 0",
  heart: "M12 20S4 15.1 4 9.8C4 7 6 5.5 8.3 5.5c1.7 0 3.1.8 3.7 2.2.6-1.4 2-2.2 3.7-2.2C18 5.5 20 7 20 9.8 20 15.1 12 20 12 20Z",
  bookmark: "M7 4h10a1 1 0 0 1 1 1v15l-6-4-6 4V5a1 1 0 0 1 1-1Z",
  pin: "M8 4h8m-7 0v6l-3 4h12l-3-4V4m-3 10v6",
  star: "M12 3l2.7 5.6 6.3.9-4.5 4.4 1.1 6.2L12 17.2l-5.6 2.9 1.1-6.2L3 9.5l6.3-.9L12 3Z",
  search: "M16 10.5a5.5 5.5 0 1 1-11 0 5.5 5.5 0 0 1 11 0Zm-1.5 4 4.5 4.5",
  plus: "M12 5v14M5 12h14",
  close: "M6 6l12 12M18 6 6 18",
  refresh: "M19 11a7 7 0 1 0-1.8 5m1.8-10v5h-5",
  left: "m11 6-6 6 6 6m-6-6h14",
  right: "m10 6 6 6-6 6",
  edit: "m5 15-.5 4.5L9 19l10-10-4-4L5 15ZM13 7l4 4",
  trash: "M4 7h16M9 7V4h6v3m3 0-1 13H7L6 7m4 3v7m4-7v7",
  flag: "M6 21V4h11l-2 4 2 4H6",
  picture: "M4 5h16v14H4zM4 16l4-4 4 4 3-3 5 5m-6-9h.1",
  info: "M20 12a8 8 0 1 1-16 0 8 8 0 0 1 16 0Zm-8-1v5m0-8h.1",
  check: "m5 12 4 4L19 6",
  shield: "m12 3 7 3v5c0 4.2-3.1 7.5-7 10-3.9-2.5-7-5.8-7-10V6l7-3Z",
};
</script>

<template>
  <svg class="forum-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor"
       stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path :d="paths[name]" />
  </svg>
</template>
