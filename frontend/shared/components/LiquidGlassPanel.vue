<script setup>
import { nextTick, onMounted, onUnmounted, ref } from "vue";

const props = defineProps({
  as: { type: String, default: "div" },
  tilt: { type: Boolean, default: true },
});
const panel = ref(null),
  editing = ref(false),
  active = ref(false);
const center = () => ({ x: 0.5, y: 0.5, rx: 0, ry: 0 });
let current = center(),
  target = center(),
  frame = 0,
  lastTime = 0;
let reducedMotion,
  finePointer,
  disposed = false;
const clamp = (value) => Math.min(1, Math.max(0, value));
const isEditor = (element) =>
  element?.matches('input, textarea, select, [contenteditable="true"]');

// Pointer events only change a target. One RAF loop smooths and writes the visual state.
function write() {
  if (!panel.value) return;
  const style = panel.value.style;
  style.setProperty("--mx", current.x.toFixed(4));
  style.setProperty("--my", current.y.toFixed(4));
  style.setProperty("--rx", `${current.rx.toFixed(4)}deg`);
  style.setProperty("--ry", `${current.ry.toFixed(4)}deg`);
}
function tick(time) {
  frame = 0;
  if (disposed) return;
  const elapsed = lastTime ? Math.min(time - lastTime, 50) : 16;
  lastTime = time;
  const blend = 1 - Math.exp(-elapsed / 55);
  let unsettled = false;
  for (const key of ["x", "y", "rx", "ry"]) {
    current[key] += (target[key] - current[key]) * blend;
    if (Math.abs(target[key] - current[key]) < 0.0005)
      current[key] = target[key];
    else unsettled = true;
  }
  write();
  if (unsettled) frame = requestAnimationFrame(tick);
  else lastTime = 0;
}
function schedule() {
  if (disposed) return;
  if (reducedMotion?.matches || !finePointer?.matches) {
    current = { ...target };
    write();
    return;
  }
  if (!frame && !disposed) frame = requestAnimationFrame(tick);
}
function track(event) {
  if (
    event.pointerType !== "mouse" ||
    reducedMotion?.matches ||
    !finePointer?.matches
  )
    return;
  const rect = panel.value.getBoundingClientRect();
  if (!rect.width || !rect.height) return;
  const x = clamp((event.clientX - rect.left) / rect.width);
  const y = clamp((event.clientY - rect.top) / rect.height);
  active.value = true;
  target = {
    x,
    y,
    rx: editing.value || !props.tilt ? 0 : (0.5 - y) * 3,
    ry: editing.value || !props.tilt ? 0 : (x - 0.5) * 3,
  };
  schedule();
}
function reset() {
  active.value = false;
  target = center();
  schedule();
}
function focusIn(event) {
  if (!isEditor(event.target)) return;
  editing.value = true;
  // Stop tilt immediately; an editor must remain stationary even during entry animation.
  current.rx = target.rx = 0;
  current.ry = target.ry = 0;
  write();
}
async function focusOut() {
  await nextTick();
  if (disposed) return;
  editing.value =
    panel.value?.contains(document.activeElement) &&
    isEditor(document.activeElement);
  target.rx = target.ry = 0;
  schedule();
}
function preferenceChanged() {
  cancelAnimationFrame(frame);
  frame = lastTime = 0;
  active.value = false;
  current = center();
  target = center();
  write();
}
onMounted(() => {
  reducedMotion = matchMedia("(prefers-reduced-motion: reduce)");
  finePointer = matchMedia("(hover: hover) and (pointer: fine)");
  reducedMotion.addEventListener("change", preferenceChanged);
  finePointer.addEventListener("change", preferenceChanged);
  window.addEventListener("blur", reset);
  window.addEventListener("resize", reset);
  write();
});
onUnmounted(() => {
  disposed = true;
  cancelAnimationFrame(frame);
  reducedMotion?.removeEventListener("change", preferenceChanged);
  finePointer?.removeEventListener("change", preferenceChanged);
  window.removeEventListener("blur", reset);
  window.removeEventListener("resize", reset);
});
defineExpose({
  get element() {
    return panel.value;
  },
});
</script>

<template>
  <component
    :is="as"
    ref="panel"
    class="liquid-glass-panel"
    :data-glass-active="active"
    :data-glass-editing="editing"
    :data-glass-tilt="tilt"
    @pointerenter="track"
    @pointermove="track"
    @pointerleave="reset"
    @pointercancel="reset"
    @focusin="focusIn"
    @focusout="focusOut"
  >
    <slot />
  </component>
</template>

<style scoped>
.liquid-glass-panel[data-glass-active] {
  --mx: 0.5;
  --my: 0.5;
  --rx: 0deg;
  --ry: 0deg;
  position: relative;
  border-radius: var(--liquid-radius, 28px);
  border: 1px solid var(--liquid-border, #dce9ff38);
  background: var(--liquid-fallback, #263145);
  box-shadow: var(
    --liquid-shadow,
    0 24px 70px #050b1d66,
    inset 0 1px 0 #ffffff2b,
    inset 0 -1px 0 #02071366
  );
  transform: perspective(1100px) rotateX(var(--rx)) rotateY(var(--ry));
}
.liquid-glass-panel::before {
  content: "";
  position: absolute;
  inset: 0;
  border-radius: inherit;
  pointer-events: none;
  background:
    radial-gradient(
      360px circle at calc(var(--mx) * 100%) calc(var(--my) * 100%),
      var(--liquid-highlight, #d7e8ff38),
      transparent 68%
    ),
    linear-gradient(135deg, #ffffff0a, transparent 42%, #b7cfff06);
  opacity: 0.36;
  transition: opacity var(--ui-duration, 240ms) var(--ui-ease, ease);
}
.liquid-glass-panel[data-glass-active="true"]::before {
  opacity: 1;
}
.liquid-glass-panel[data-glass-editing="true"] {
  transform: perspective(1100px) rotateX(0deg) rotateY(0deg);
}
.liquid-glass-panel[data-glass-tilt="false"] {
  transform: none;
}
@supports (
  (backdrop-filter: blur(28px)) or (-webkit-backdrop-filter: blur(28px))
) {
  .liquid-glass-panel[data-glass-active] {
    background:
      linear-gradient(
        145deg,
        var(--liquid-fill-top, #7a99c51a),
        transparent 48%
      ),
      linear-gradient(
        170deg,
        var(--liquid-fill, #1d2a424f),
        var(--liquid-fill-bottom, #18213566)
      );
    backdrop-filter: blur(28px) saturate(150%);
    -webkit-backdrop-filter: blur(28px) saturate(150%);
  }
}
@media (prefers-reduced-motion: reduce), (hover: none), (pointer: coarse) {
  .liquid-glass-panel[data-glass-active] {
    transform: none;
  }
  .liquid-glass-panel::before {
    transition: none;
  }
}
</style>
