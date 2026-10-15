<script setup>
import { ref, onMounted, onUnmounted, nextTick } from "vue";
import AppIcon from "./AppIcon.vue";
defineProps({ empty: Boolean });
const surface = ref(null),
  closing = ref(false),
  narrow = ref(false);
let media, previousFocus, closeTimer;
function sync() {
  clearTimeout(closeTimer);
  closing.value = false;
  surface.value?.close();
  narrow.value = media.matches;
  if (!narrow.value) surface.value?.show();
}
async function open() {
  if (!narrow.value || surface.value.open) return;
  previousFocus = document.activeElement;
  closing.value = false;
  surface.value.showModal();
  await nextTick();
}
function close() {
  if (!narrow.value || closing.value) return;
  closing.value = true;
  const finish = () => {
    surface.value?.close();
    closing.value = false;
    previousFocus?.focus({ preventScroll: true });
  };
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) finish();
  else closeTimer = setTimeout(finish, 200);
}
function trapFocus(event) {
  if (!narrow.value || event.key !== "Tab") return;
  const fields = [
    ...surface.value.querySelectorAll(
      'button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex="0"]',
    ),
  ].filter((element) => element.getClientRects().length);
  const first = fields[0],
    last = fields.at(-1);
  if (
    (event.shiftKey &&
      (document.activeElement === first ||
        document.activeElement === surface.value.querySelector(".basket"))) ||
    (!event.shiftKey && document.activeElement === last)
  ) {
    event.preventDefault();
    (event.shiftKey ? last : first)?.focus();
  }
}
onMounted(() => {
  media = matchMedia("(max-width: 1180px)");
  sync();
  media.addEventListener("change", sync);
});
onUnmounted(() => {
  clearTimeout(closeTimer);
  media?.removeEventListener("change", sync);
});
defineExpose({ open });
</script>
<template>
  <dialog
    ref="surface"
    class="basket-shell glass-surface"
    :class="{ closing, 'empty-cart': empty }"
    :aria-modal="narrow ? 'true' : undefined"
    aria-label="购物车面板"
    @cancel.prevent="close"
    @keydown="trapFocus"
    @click="
      (event) => {
        if (event.target === surface) close();
      }
    "
  >
    <button
      v-if="narrow"
      class="basket-close text-button"
      aria-label="关闭购物车"
      @click="close"
    >
      <AppIcon name="close" />
    </button>
    <slot />
  </dialog>
</template>
