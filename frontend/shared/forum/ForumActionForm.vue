<script setup>
import { onMounted, ref } from "vue";
import ForumIcon from "./ForumIcon.vue";

defineProps({
  action: { type: Object, required: true },
  busy: Boolean,
  error: String,
});
defineEmits(["confirm", "cancel"]);

const reason = ref("");
const form = ref(null);
onMounted(() => form.value?.querySelector("textarea, .forum-action-cancel")?.focus());
</script>

<template>
  <form ref="form" class="forum-inline-action" @submit.prevent="$emit('confirm', reason.trim())">
    <div class="forum-inline-title"><ForumIcon :name="action.icon || 'info'" /><strong>{{ action.title }}</strong></div>
    <p v-if="action.description">{{ action.description }}</p>
    <label v-if="action.reason" class="forum-label">
      {{ action.reason }}
      <textarea v-model.trim="reason" class="forum-field" rows="3" maxlength="300" required
                :disabled="busy" placeholder="请简要说明原因" />
    </label>
    <p v-if="error" class="forum-error" role="alert">{{ error }}</p>
    <div class="forum-form-actions">
      <button type="button" class="forum-button forum-action-cancel" :disabled="busy" @click="$emit('cancel')">取消</button>
      <button type="submit" class="forum-button" :class="action.danger ? 'forum-danger' : 'forum-primary'" :disabled="busy">
        {{ busy ? "正在处理…" : action.confirm }}
      </button>
    </div>
  </form>
</template>
