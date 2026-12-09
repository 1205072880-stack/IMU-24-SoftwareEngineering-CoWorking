<script setup>
import { onBeforeUnmount, ref, watch } from "vue";

const props = defineProps({
  request: { type: Function, required: true },
  type: { type: String, required: true },
  modelValue: [String, Array],
  multiple: Boolean,
  label: String,
  merchant: String,
  disabled: Boolean,
  inline: Boolean,
});
const emit = defineEmits(["update:modelValue"]);
const rows = ref([]);
const loading = ref(false);
const error = ref("");
let generation = 0;
let timer;
const endpoint = "/marketing/coupons/catalog";

async function fetchOptions(q) {
  const current = ++generation;
  const params = new URLSearchParams({ kind: props.type, q });
  if (props.merchant) params.set("merchant", props.merchant);
  loading.value = true;
  error.value = "";
  try {
    const payload = await props.request(endpoint + "?" + params);
    if (current !== generation) return;
    const selected = new Set(Array.isArray(props.modelValue) ? props.modelValue : [props.modelValue]);
    const keep = rows.value.filter((option) => selected.has(option.id));
    const options = new Map([...keep, ...payload].map((option) => [option.id, option]));
    rows.value = [...options.values()];
  } catch (problem) {
    if (current === generation) error.value = problem.message;
  } finally {
    if (current === generation) loading.value = false;
  }
}

function load(q) {
  clearTimeout(timer);
  timer = setTimeout(() => fetchOptions(q), 200);
}
function open(visible) {
  if (visible && !rows.value.length && props.type !== "student") fetchOptions("");
}
watch(() => props.merchant, () => { rows.value = []; generation++; loading.value = false; });
onBeforeUnmount(() => { generation++; clearTimeout(timer); });
</script>

<template>
  <div class="coupon-catalog" :class="{ 'coupon-catalog-inline': inline }">
    <span v-if="label" class="coupon-field-label">{{ label }}</span>
    <el-select :model-value="modelValue" :multiple="multiple" filterable remote :remote-method="load" :reserve-keyword="false"
               :teleported="false" :placeholder="type === 'student' ? '输入姓名或手机号' : '选择或搜索'"
               :aria-label="label" :disabled="disabled" :loading="loading" :multiple-limit="50" clearable
               @visible-change="open" @update:model-value="emit('update:modelValue',$event || (multiple ? [] : ''))">
      <el-option v-for="item in rows" :key="item.id" :value="item.id"
                 :label="item.name + (item.suffix ? ' · ' + item.suffix : item.merchant_name ? ' · ' + item.merchant_name : '')" />
    </el-select>
    <small v-if="error" class="coupon-error" role="alert">{{ error }}</small>
  </div>
</template>
