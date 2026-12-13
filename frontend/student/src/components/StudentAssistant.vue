<script setup>
import { ref, onMounted, onUnmounted, nextTick } from "vue";
import AppIcon from "./AppIcon.vue";
import { api } from "../api";

defineProps({ busy: Boolean });
defineEmits(["select"]);
const prompts = ["想吃清淡的时蔬", "来碗牛肉面", "15 元以内的米饭", "喜欢酸甜口味"];
const messages = ref([]);
const draft = ref("");
const sending = ref(false);
const loading = ref(true);
const problem = ref("");
const transcript = ref(null);
const controller = new AbortController();

async function scrollToEnd() {
  await nextTick();
  if (transcript.value) transcript.value.scrollTop = transcript.value.scrollHeight;
}
onMounted(async () => {
  try {
    const items = await api("/ai/history", "GET", undefined, controller.signal);
    messages.value = items.map(item => {
      let cards = [];
      try {
        cards = JSON.parse(item.dishes || "[]").filter(card =>
          typeof card.id === "string" && card.merchantId && card.canteenId);
      } catch { /* 旧会话只显示文字，避免长整型 ID 丢失精度。 */ }
      return { role: item.role, text: item.content, cards };
    });
  } catch {
    problem.value = "暂时无法读取历史消息，仍可发起新提问。";
  } finally {
    loading.value = false;
    scrollToEnd();
  }
});
onUnmounted(() => controller.abort());

async function ask(value) {
  const message = value.trim();
  if (!message || sending.value || loading.value) return;
  problem.value = "";
  sending.value = true;
  draft.value = "";
  messages.value.push({ role: "user", text: message });
  scrollToEnd();
  try {
    const result = await api("/ai/chat", "POST", { message }, controller.signal);
    messages.value.push({ role: "ai", text: result.answer, cards: result.dishes, source: result.source });
  } catch (error) {
    messages.value.pop();
    draft.value = message;
    problem.value = error.message;
  } finally {
    sending.value = false;
    scrollToEnd();
  }
}
</script>
<template>
  <main class="student-main assistant">
    <section class="campus-banner">
      <div><p><AppIcon name="assistant" />智能点餐</p><h1>今天想吃点什么？</h1>
        <p>说说口味、食材或预算，从正在营业的窗口找一份合适的餐。</p></div>
    </section>
    <section class="panel conversation">
      <div ref="transcript" class="transcript" role="log" aria-label="点餐对话" aria-live="polite">
        <p v-if="loading" class="muted">正在读取最近的对话…</p>
        <div v-else-if="!messages.length" class="welcome">
          <AppIcon name="assistant" /><h2>从你的偏好开始</h2><p class="muted">例如「不想吃辣，想吃 15 元以内的饭」</p>
        </div>
        <article v-for="(msg, i) of messages" :key="i" :class="msg.role">
          <small v-if="msg.role==='ai'"><AppIcon name="assistant" /> 点餐助手
            <span v-if="msg.source"> · {{ msg.source === 'model' ? 'AI 解析偏好' : '本地菜单匹配' }}</span>
          </small>
          <p>{{ msg.text }}</p>
          <div v-if="msg.cards?.length" class="suggestions">
            <button v-for="food in msg.cards" :key="food.id" :disabled="busy || sending" @click="$emit('select', food)">
              <span><b>{{ food.name }}</b><small>{{ food.merchantName }}</small></span>
              <strong>¥{{ (Number(food.price)/100).toFixed(2) }}</strong><AppIcon name="arrow" />
            </button>
          </div>
        </article>
        <p v-if="sending" role="status" class="muted">正在查找在售餐品…</p>
      </div>
      <p v-if="problem" role="alert">{{ problem }}</p>
      <div class="examples">
        <button v-for="item in prompts" :key="item" :disabled="loading || sending" @click="ask(item)">{{ item }}</button>
      </div>
      <form @submit.prevent="ask(draft)">
        <input v-model="draft" aria-label="点餐偏好" placeholder="输入想吃的菜、口味或预算…" maxlength="200" :disabled="sending" />
        <button class="primary" :disabled="loading || sending || !draft.trim()">发送 <AppIcon name="arrow" /></button>
      </form>
      <small class="muted">仅推荐在售餐品，点击后前往窗口选餐。涉及食物过敏时，请先向商家确认配料。</small>
    </section>
  </main>
</template>
<style scoped>
.conversation { display: grid; gap: 14px; }
.transcript { height: clamp(270px, calc(100dvh - 520px), 600px); overflow-y: auto; padding: 4px 8px; }
.welcome { text-align: center; padding: 58px 0 20px; }
.welcome .app-icon { width: 40px; height: 40px; color: var(--blue); margin-bottom: 12px; }
.welcome h2, article p { margin: 0 0 8px; }
article { margin-bottom: 22px; overflow-wrap: anywhere; line-height: 1.7; }
article.user { background: #edf4ff; padding: 10px 15px; margin-left: auto; width: fit-content; max-width: 82%; border-radius: 14px 14px 2px 14px; }
article.user p { margin: 0; }
article.ai > small { color: var(--blue); display: block; margin-bottom: 5px; }
.suggestions { display: grid; grid-template-columns: repeat(auto-fit,minmax(min(285px, 100%),1fr)); gap: 10px; }
.suggestions button { display: flex; gap: 10px; text-align: left; align-items: center; padding: 12px; }
.suggestions small { display: block; color: var(--muted); margin-top: 4px; }
.suggestions strong { margin-left: auto; color: #b3410e; }
form,.examples { display: flex; align-items: center; gap: 10px; }
.examples { flex-wrap: wrap; }
.examples button { border-radius: 24px; font-size: 13px; padding: 7px 13px; }
form button { flex: none; min-height: 45px; }
form input { margin: 0; min-width: 0; }
[role="alert"] { color: #a52731; margin: 0; }
</style>
