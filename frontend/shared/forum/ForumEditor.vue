<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from "vue";
import ForumIcon from "./ForumIcon.vue";
import ForumImage from "./ForumImage.vue";
import { categories, postForm, requestKey } from "./forum-api";

const props = defineProps({
  post: Object,
  category: String,
  role: String,
  client: { type: Object, required: true },
});
const emit = defineEmits(["cancel", "saved"]);
const allowed = computed(() => categories.filter(({ key }) => props.role === "merchant" || key !== "merchant"));
const draft = ref({
  merchantId: props.post?.merchantId || null,
  orderId: props.post?.orderId || null,
  title: props.post?.title || "",
  content: props.post?.content || "",
  category: props.post?.category || allowed.value.find(({ key }) => key === props.category)?.key ||
    (props.role === "merchant" ? "merchant" : "recommendation"),
  revision: props.post?.revision,
  requestKey: requestKey(),
  retainedImages: [...(props.post?.images || [])],
});
const attachments = ref([]);
const working = ref(false);
const error = ref("");
const fileInput = ref(null);
const titleInput = ref(null);
let disposed = false;
const imageCount = computed(() => draft.value.retainedImages.length + attachments.value.length);

function addFiles(event) {
  const files = Array.from(event.target.files);
  event.target.value = "";
  error.value = "";
  if (files.length + imageCount.value > 3) {
    error.value = "每篇帖子最多 3 张图片";
    return;
  }
  if (files.some((file) => !["image/jpeg", "image/png"].includes(file.type) || file.size > 900 * 1024 || !file.size)) {
    error.value = "请选择不超过 900 KB 的 JPG 或 PNG 图片";
    return;
  }
  attachments.value.push(...files.map((file) => ({ file, preview: URL.createObjectURL(file) })));
}

function removeFile(index) {
  const [item] = attachments.value.splice(index, 1);
  URL.revokeObjectURL(item.preview);
}

async function save() {
  if (working.value) return;
  if (!draft.value.merchantId) {
    error.value = "请选择关联窗口";
    return;
  }
  if (!draft.value.title.trim() || !draft.value.content.trim()) {
    error.value = "请输入标题和正文";
    return;
  }
  error.value = "";
  working.value = true;
  try {
    const form = postForm(draft.value, attachments.value);
    const post = props.post ? await props.client.update("/posts/" + props.post.id, form) :
      await props.client.create("/posts", form);
    if (!disposed) emit("saved", post, Boolean(props.post));
  } catch (problem) {
    if (!disposed) error.value = problem.message;
  } finally {
    working.value = false;
  }
}

const shops = ref([]), orders = ref([]), loading = ref(false);
let selection = 0;
async function loadOrders(reset = true) {
  const current = ++selection;
  orders.value = [];
  if (reset) draft.value.orderId = null;
  const id = draft.value.merchantId;
  if (!id) return;
  loading.value = true;
  error.value = "";
  try {
    const items = await props.client.get("/shops/" + id + "/orders");
    if (selection === current) orders.value = items;
  } catch (e) { if (selection === current) error.value = e.message; }
  finally { if (selection === current) loading.value = false; }
}
onMounted(async () => {
  titleInput.value?.focus();
  try {
    shops.value = await props.client.get("/shops");
    if (props.role==="merchant") draft.value.merchantId = shops.value[0]?.id;
    await loadOrders(false);
  } catch (e) { error.value = e.message; }
});
onBeforeUnmount(() => {
  disposed = true;
  for (const item of attachments.value) URL.revokeObjectURL(item.preview);
});
</script>

<template>
  <form class="forum-editor" @submit.prevent="save">
    <label class="forum-label">分类
      <select v-model="draft.category" class="forum-field" :disabled="working">
        <option v-for="item in allowed" :key="item.key" :value="item.key">{{ item.label }}</option>
      </select>
    </label>
    <div class="forum-relations">
      <label class="forum-label">关联窗口
        <select class="forum-field" v-model="draft.merchantId" required :disabled="working || role==='merchant'" @change="loadOrders()">
          <option disabled :value="null">选择发帖涉及的窗口</option>
          <option v-for="shop in shops" :key="shop.id" :value="shop.id">{{shop.name}}</option>
        </select>
      </label>
      <label class="forum-label">关联订单
        <select class="forum-field" v-model="draft.orderId" :disabled="working || loading || !draft.merchantId">
          <option :value="null">{{ loading ? '正在读取…' : orders.length ? '不关联具体订单' : '暂无可关联的已支付订单' }}</option>
          <option v-for="item in orders" :key="item.id" :value="item.id">{{item.placed}} · {{item.dish || "餐品"}} · 尾号 {{item.suffix}}</option>
        </select>
      </label>
    </div>
    <small>公开展示窗口名与关联状态，其他同学看不到订单号。</small>
    <label class="forum-label">标题
      <input ref="titleInput" v-model.trim="draft.title" class="forum-field" maxlength="80" required
             placeholder="用一句话说明你想分享的内容" :disabled="working" />
    </label>
    <label class="forum-label">正文
      <textarea v-model.trim="draft.content" class="forum-field forum-story" rows="8" maxlength="4000" required
                placeholder="写下你的推荐、用餐体验或建议…" :disabled="working" />
    </label>
    <div class="forum-upload">
      <div class="forum-upload-head">
        <div><strong>配图</strong><p>最多 3 张 JPG 或 PNG，每张不超过 900 KB。</p></div>
        <button type="button" class="forum-button" :disabled="working || imageCount >= 3" @click="fileInput.click()">
          <ForumIcon name="picture" /> 添加图片
        </button>
        <input ref="fileInput" type="file" accept="image/png,image/jpeg" multiple hidden
               aria-label="选择帖子配图" @change="addFiles" />
      </div>
      <div v-if="imageCount" class="forum-image-grid">
        <div v-for="(id, index) in draft.retainedImages" :key="id" class="forum-attachment">
          <ForumImage :id="id" :client="client" />
          <button type="button" class="forum-icon-button" :aria-label="'移除现有图片 ' + (index + 1)"
                  :disabled="working" @click="draft.retainedImages.splice(index, 1)"><ForumIcon name="close" /></button>
        </div>
        <div v-for="(item, index) in attachments" :key="item.preview" class="forum-attachment">
          <div class="forum-image"><img :src="item.preview" alt="待上传配图" /></div>
          <button type="button" class="forum-icon-button" :aria-label="'移除待上传图片 ' + (index + 1)"
                  :disabled="working" @click="removeFile(index)"><ForumIcon name="close" /></button>
        </div>
      </div>
    </div>
    <p v-if="error" class="forum-error" role="alert">{{ error }}</p>
    <div class="forum-form-actions">
      <button class="forum-button" type="button" :disabled="working" @click="$emit('cancel')">取消编辑</button>
      <button class="forum-button forum-primary" type="submit" :disabled="working">
        <ForumIcon :name="post ? 'check' : 'plus'" /> {{ working ? "正在保存…" : post ? "保存修改" : "发布帖子" }}
      </button>
    </div>
  </form>
</template>
