<script setup>
// 学生工作区使用实体表面，登录页继续独立使用 LiquidGlassPanel。
import { ref } from "vue";
defineProps({
  as: { type: String, default: "div" },
  material: { type: String, default: "content" },
  tilt: Boolean,
});
const surface = ref(null);
defineExpose({ get element() { return surface.value; } });
</script>
<template>
  <component :is="as" ref="surface" class="student-panel" :data-material="material"><slot /></component>
</template>
