<script setup>
import { nextTick, onUnmounted, ref } from "vue";
const element = ref(null),
  title = ref(""),
  message = ref(""),
  label = ref("确认"),
  closing = ref(false);
let resolve, previousFocus;
async function open(options) {
  if (resolve) return Promise.resolve(false);
  title.value = options.title;
  message.value = options.message;
  label.value = options.confirmText || "确认";
  closing.value = false;
  previousFocus = document.activeElement;
  await nextTick();
  element.value.showModal();
  return new Promise((done) => {
    resolve = done;
  });
}
async function finish(confirmed) {
  if (!resolve || closing.value) return;
  closing.value = true;
  if (!matchMedia("(prefers-reduced-motion: reduce)").matches)
    await new Promise((done) => setTimeout(done, 160));
  element.value?.close();
  previousFocus?.focus({ preventScroll: true });
  const done = resolve;
  resolve = null;
  done?.(confirmed);
}
onUnmounted(() => {
  resolve?.(false);
  resolve = null;
});
defineExpose({ open });
</script>
<template>
  <dialog
    ref="element"
    class="glass-confirm glass-surface"
    :class="{ closing }"
    aria-labelledby="cart-confirm-title"
    aria-describedby="cart-confirm-description"
    @cancel.prevent="finish(false)"
  >
    <span class="confirm-symbol" aria-hidden="true">?</span>
    <h2 id="cart-confirm-title">{{ title }}</h2>
    <p id="cart-confirm-description">{{ message }}</p>
    <div class="confirm-actions">
      <button autofocus @click="finish(false)" :disabled="closing">
        保留餐品</button
      ><button class="confirm-danger" @click="finish(true)" :disabled="closing">
        {{ label }}
      </button>
    </div>
  </dialog>
</template>
<style scoped>
.glass-confirm {
  width: min(420px, calc(100vw - 40px));
  padding: 28px;
  color: var(--ui-text);
  background: #2b323e;
  border: 1px solid #5a6679;
  border-radius: 22px;
  box-shadow: var(--ui-shadow-float);
}
.glass-confirm::backdrop {
  background: rgb(7 11 18 / 65%);
}
.glass-confirm[open] {
  animation: confirm-in 210ms var(--ui-spring) both;
}
.glass-confirm.closing {
  animation: confirm-out 160ms var(--ui-ease) both;
}
.confirm-symbol {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  margin-bottom: 18px;
  border-radius: 13px;
  background: #40516c;
  border: 1px solid #617698;
  color: #d2e1fc;
  font-size: 22px;
}
.glass-confirm h2 {
  font-size: 19px;
  margin: 0 0 10px;
  font-weight: 600;
}
.glass-confirm p {
  color: var(--ui-muted);
  font-size: 13px;
  line-height: 1.8;
  margin: 0 0 26px;
}
.confirm-actions {
  display: flex;
  gap: 12px;
  justify-content: flex-end;
}
.confirm-actions button {
  min-height: 42px;
  padding: 9px 16px;
  font-size: 12px;
}
.confirm-actions .confirm-danger {
  background: #63424b;
  color: #ffd1c9;
  border-color: #94626e;
}
.confirm-actions .confirm-danger:hover:not(:disabled) {
  background: #77505a;
  border-color: #ba8291;
}
@supports (
  (backdrop-filter: blur(16px)) or (-webkit-backdrop-filter: blur(16px))
) {
  .glass-confirm {
    background: var(--ui-glass);
    backdrop-filter: blur(24px);
    -webkit-backdrop-filter: blur(24px);
  }
  .glass-confirm::backdrop {
    backdrop-filter: blur(4px);
    -webkit-backdrop-filter: blur(4px);
  }
}
@keyframes confirm-in {
  from {
    opacity: 0;
    transform: translateY(8px) scale(0.97);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}
@keyframes confirm-out {
  to {
    opacity: 0;
    transform: translateY(4px) scale(0.98);
  }
}
@media (prefers-reduced-motion: reduce) {
  .glass-confirm[open],
  .glass-confirm.closing {
    animation: none;
  }
}
</style>
