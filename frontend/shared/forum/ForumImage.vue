<script setup>
import { ref, onMounted, onBeforeUnmount } from "vue";
import ForumIcon from "./ForumIcon.vue";

const props = defineProps({
  id: { type: String, required: true },
  client: { type: Object, required: true },
  alt: { type: String, default: "帖子配图" },
});
const surface = ref(null);
const src = ref("");
const failed = ref(false);
const request = new AbortController();
let observation;
let started = false;

async function load() {
  if (started) return;
  started = true;
  observation?.disconnect();
  try {
    const blob = await props.client.photo(props.id, request.signal);
    if (!request.signal.aborted) src.value = URL.createObjectURL(blob);
  } catch {
    if (!request.signal.aborted) failed.value = true;
  }
}
onMounted(() => {
  if (!("IntersectionObserver" in window)) {
    load();
    return;
  }
  observation = new IntersectionObserver((entries) => {
    if (entries.some((entry) => entry.isIntersecting)) load();
  }, { rootMargin: "120px" });
  observation.observe(surface.value);
});
onBeforeUnmount(() => {
  observation?.disconnect();
  request.abort();
  if (src.value) URL.revokeObjectURL(src.value);
});
</script>

<template>
  <div ref="surface" class="forum-image">
    <img v-if="src" :src="src" :alt="alt" decoding="async" />
    <span v-else-if="failed" class="forum-image-fallback">
      <ForumIcon name="picture" /> 图片暂不可用
    </span>
    <span v-else class="forum-image-fallback" aria-hidden="true"><ForumIcon name="picture" /></span>
  </div>
</template>
