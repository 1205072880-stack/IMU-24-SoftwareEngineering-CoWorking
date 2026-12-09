<script setup>
import { computed, ref, watch } from "vue";
import { displayDate } from "./forum-api";

const props = defineProps({
  author: { type: Object, required: true },
  date: String,
});
const imageError = ref(false);
watch(() => props.author.avatar, () => { imageError.value = false; });
const initials = computed(() => Array.from(props.author.name || "同学").slice(0, 2).join(""));
</script>

<template>
  <div class="forum-author" :data-role="author.role">
    <span class="forum-avatar" aria-hidden="true">
      <img v-if="author.avatar && !imageError" :src="'/api/common/download?name=' + encodeURIComponent(author.avatar)"
           alt="" width="36" height="36" loading="lazy" @error="imageError = true" />
      <template v-else>{{ initials }}</template>
    </span>
    <div class="forum-author-meta">
      <div class="forum-author-name">
        <strong>{{ author.name }}</strong>
        <span class="forum-badge forum-role">{{ author.role === "merchant" ? "商家" : "学生" }}</span>
      </div>
      <time v-if="date" :datetime="date.replace(' ', 'T')">{{ displayDate(date) }}</time>
    </div>
  </div>
</template>
