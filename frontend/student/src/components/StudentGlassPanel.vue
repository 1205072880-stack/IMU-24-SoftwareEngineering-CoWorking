<script setup>
import { ref } from "vue";
import LiquidGlassPanel from "../../../shared/components/LiquidGlassPanel.vue";
defineProps({
  as: { type: String, default: "div" },
  material: { type: String, default: "content" },
});
const surface = ref(null);
defineExpose({
  get element() {
    return surface.value?.element;
  },
});
</script>
<template>
  <LiquidGlassPanel
    ref="surface"
    :as="as"
    :tilt="false"
    class="student-glass"
    :data-material="material"
    ><slot
  /></LiquidGlassPanel>
</template>
