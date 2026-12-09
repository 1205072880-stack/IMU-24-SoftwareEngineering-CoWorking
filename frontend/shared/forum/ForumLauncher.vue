<script setup>
import { defineAsyncComponent, nextTick, onBeforeUnmount, ref } from "vue";
import ForumIcon from "./ForumIcon.vue";
import { createForumClient } from "./forum-api";
import "../graphite-tokens.css";
import "./forum.css";

const props = defineProps({
  role: { type: String, required: true },
  getToken: Function,
  basketVisible: Boolean,
});
const emit = defineEmits(["manage"]);
const ForumBoard = defineAsyncComponent(() => import("./ForumBoard.vue"));
const client = createForumClient(props.role, props.getToken);
const trigger = ref(null);
const dialog = ref(null);
const closeButton = ref(null);
const open = ref(false);
const closing = ref(false);
const showRail = ref(false);
let previousOverflow = "";
let closeTimer;

async function show() {
  if (open.value) return;
  showRail.value = false;
  open.value = true;
  await nextTick();
  if (!dialog.value) return;
  dialog.value.showModal();
  previousOverflow = document.documentElement.style.overflow;
  document.documentElement.style.overflow = "hidden";
  closeButton.value?.focus({ preventScroll: true });
}

function finish() {
  clearTimeout(closeTimer);
  dialog.value?.close();
  document.documentElement.style.overflow = previousOverflow;
  open.value = false;
  closing.value = false;
  nextTick(() => trigger.value?.focus({ preventScroll: true }));
}

function close() {
  if (!open.value || closing.value) return;
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) {
    finish();
    return;
  }
  closing.value = true;
  closeTimer = setTimeout(finish, 210);
}
onBeforeUnmount(() => {
  clearTimeout(closeTimer);
  if (dialog.value?.open) {
    dialog.value.close();
    document.documentElement.style.overflow = previousOverflow;
  }
});
</script>

<template>
  <Teleport to="body">
    <button ref="trigger" type="button" class="forum-launcher" :class="{ 'above-basket': basketVisible }"
            :data-role="role" aria-haspopup="dialog" :aria-expanded="open" @click="show">
      <ForumIcon name="forum" /><span>食堂论坛</span>
    </button>
    <dialog v-if="open" ref="dialog" class="graphite-theme forum-dialog" :data-theme="role === 'student' ? 'student' : 'staff'"
            :class="{ 'is-closing': closing }" aria-labelledby="canteen-forum-title"
            @cancel.prevent="close" @click.self="close">
      <div class="forum-frame">
        <header class="forum-window-head">
          <div class="forum-window-mark"><ForumIcon name="forum" /></div>
          <h2 id="canteen-forum-title">食堂论坛</h2>
          <div class="forum-window-actions">
            <button type="button" class="forum-icon-button forum-rail-toggle" :aria-expanded="showRail"
                    aria-controls="forum-activity" :aria-label="showRail ? '返回论坛内容' : '查看论坛动态'"
                    @click="showRail = !showRail">
              <ForumIcon :name="showRail ? 'left' : 'info'" />
            </button>
            <button v-if="role === 'admin'" type="button" class="forum-button forum-management-link" @click="close(); emit('manage')">
              <ForumIcon name="shield" /> 论坛管理
            </button>
            <button ref="closeButton" type="button" class="forum-icon-button" aria-label="关闭论坛" @click="close">
              <ForumIcon name="close" />
            </button>
          </div>
        </header>
        <Suspense>
          <ForumBoard :role="role" :client="client" :show-rail="showRail" @browse="showRail = false" />
          <template #fallback><div class="forum-opening" role="status">正在打开论坛…</div></template>
        </Suspense>
      </div>
    </dialog>
  </Teleport>
</template>
