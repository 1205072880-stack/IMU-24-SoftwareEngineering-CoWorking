<script setup>
import { computed, nextTick, onBeforeUnmount, ref } from "vue";
import ForumEditor from "./ForumEditor.vue";
import ForumIcon from "./ForumIcon.vue";
import ForumPost from "./ForumPost.vue";
import ForumSidebar from "./ForumSidebar.vue";
import ForumThread from "./ForumThread.vue";
import { categories } from "./forum-api";
import { useForumList } from "./useForumList";

const props = defineProps({
  role: { type: String, required: true },
  client: { type: Object, required: true },
  showRail: Boolean,
});
const emit = defineEmits(["browse"]);
const participant = computed(() => props.role !== "admin");
const main = ref(null);
const feedHeading = ref(null);
const selection = ref("all");
const sort = ref("new");
const queryInput = ref("");
const query = ref("");
const current = ref(null);
const view = ref("feed");
const working = ref(new Set());
const selectionLists = [
  { key: "all", label: "全部帖子", icon: "all" },
  { key: "hot", label: "热门讨论", icon: "hot" },
  ...categories,
];
const personal = [
  { key: "mine", label: "我的发布", icon: "user" },
  { key: "liked", label: "我的点赞", icon: "heart" },
  { key: "bookmarked", label: "我的收藏", icon: "bookmark" },
];
const activeLabel = computed(() => [...selectionLists, ...personal].find((item) => item.key === selection.value)?.label);
const overview = ref(null);
const overviewError = ref("");
const muted = computed(() => Boolean(overview.value?.muted));
const detailError = ref("");
const detailLoading = ref(false);
const notice = ref("");
const failedNotice = ref(false);
let noticeTimer;
let overviewRequest;
let detailRequest;
let feedScroll = 0;
let disposed = false;

const { items, loading, error, hasMore, load } = useForumList((page, signal) => {
  const filters = { page, q: query.value, sort: sort.value };
  if (personal.some(({ key }) => key === selection.value)) filters.scope = selection.value;
  if (categories.some(({ key }) => key === selection.value)) filters.category = selection.value;
  return props.client.get("/posts", filters, signal);
});

function notify(message, failed = false) {
  if (disposed) return;
  clearTimeout(noticeTimer);
  notice.value = message;
  failedNotice.value = failed;
  noticeTimer = setTimeout(() => { notice.value = ""; }, 3600);
}

async function refreshOverview() {
  if (disposed) return;
  overviewRequest?.abort();
  const request = new AbortController();
  overviewRequest = request;
  overviewError.value = "";
  try {
    const data = await props.client.get("/overview", {}, request.signal);
    if (!request.signal.aborted) overview.value = data;
  } catch (problem) {
    if (!request.signal.aborted) overviewError.value = problem.message;
  }
}

function select(key) {
  emit("browse");
  detailRequest?.abort();
  detailLoading.value = false;
  detailError.value = "";
  selection.value = key;
  sort.value = key === "hot" ? "hot" : "new";
  queryInput.value = query.value = "";
  current.value = null;
  view.value = "feed";
  feedScroll = 0;
  if (main.value) main.value.scrollTop = 0;
  load();
}

function search() {
  query.value = queryInput.value.trim();
  main.value.scrollTop = 0;
  load();
}

async function openPost(id) {
  emit("browse");
  if (view.value === "feed") feedScroll = main.value.scrollTop;
  detailRequest?.abort();
  const request = new AbortController();
  detailRequest = request;
  view.value = "thread";
  current.value = null;
  detailLoading.value = true;
  detailError.value = "";
  main.value.scrollTop = 0;
  try {
    const data = await props.client.get("/posts/" + id, {}, request.signal);
    if (request.signal.aborted) return;
    current.value = data;
    await nextTick();
    if (!request.signal.aborted) main.value?.querySelector(".forum-back")?.focus({ preventScroll: true });
  } catch (problem) {
    if (!request.signal.aborted) detailError.value = problem.message;
  } finally {
    if (detailRequest === request) detailLoading.value = false;
  }
}

async function back() {
  detailRequest?.abort();
  view.value = "feed";
  current.value = null;
  await nextTick();
  feedHeading.value?.focus({ preventScroll: true });
  if (main.value) main.value.scrollTop = feedScroll;
}

function publish() {
  feedScroll = main.value.scrollTop;
  main.value.scrollTop = 0;
  view.value = "new";
}

function edit() {
  main.value.scrollTop = 0;
  view.value = "edit";
}

function saved(post, edited) {
  current.value = post;
  view.value = "thread";
  main.value.scrollTop = 0;
  nextTick(() => main.value?.querySelector(".forum-back")?.focus({ preventScroll: true }));
  notify(edited ? "修改已保存" : "帖子已发布");
  load();
  refreshOverview();
}

function removed() {
  back();
  load();
  refreshOverview();
  notify("帖子已删除");
}

async function changed() {
  const post = current.value;
  if (!post) return;
  try {
    const updated = await props.client.get("/posts/" + post.id);
    if (disposed || current.value?.id !== post.id) return;
    post.commentCount = updated.commentCount;
    const feedPost = items.value.find((item) => item.id === post.id);
    if (feedPost) feedPost.commentCount = updated.commentCount;
    refreshOverview();
  } catch (problem) {
    notify(problem.message, true);
  }
}

async function react(post, kind) {
  if (working.value.has(post.id)) return;
  working.value.add(post.id);
  const active = kind === "like" ? post.liked : post.bookmarked;
  try {
    const data = await props.client.update("/posts/" + post.id + "/reactions/" + kind + "?enabled=" + !active);
    if (disposed) return;
    Object.assign(post, data);
    if (current.value?.id === post.id) Object.assign(current.value, data);
    const feedPost = items.value.find((item) => item.id === post.id);
    if (feedPost) Object.assign(feedPost, data);
    if ((kind === "like" && !data.liked && selection.value === "liked") ||
        (kind === "bookmark" && !data.bookmarked && selection.value === "bookmarked")) {
      // Reload the current page so removing an item does not skip part of the next page.
      load();
    }
    if (kind === "bookmark") notify(data.bookmarked ? "已收藏帖子" : "已取消收藏");
    refreshOverview();
  } catch (problem) {
    notify(problem.message, true);
  } finally {
    working.value.delete(post.id);
  }
}

load();
refreshOverview();
onBeforeUnmount(() => {
  disposed = true;
  clearTimeout(noticeTimer);
  detailRequest?.abort();
  overviewRequest?.abort();
});
</script>

<template>
  <div class="forum-board" :class="{ 'show-rail': showRail }">
    <nav class="forum-nav" aria-label="论坛分类">
      <div class="forum-nav-list">
        <button v-for="item in selectionLists" :key="item.key" type="button" :aria-current="selection === item.key ? 'true' : undefined"
                @click="select(item.key)"><ForumIcon :name="item.icon" /><span>{{ item.label }}</span></button>
      </div>
      <div v-if="participant" class="forum-nav-list forum-personal">
        <div class="forum-nav-label">我的论坛</div>
        <button v-for="item in personal" :key="item.key" type="button" :aria-current="selection === item.key ? 'true' : undefined"
                @click="select(item.key)"><ForumIcon :name="item.icon" /><span>{{ item.label }}</span></button>
      </div>
    </nav>
    <section ref="main" class="forum-main" aria-label="帖子内容">
      <div v-if="view === 'feed'" class="forum-content">
        <div class="forum-feed-heading">
          <h2 ref="feedHeading" tabindex="-1">{{ activeLabel }}</h2>
          <button v-if="participant" type="button" class="forum-button forum-primary" :disabled="muted" @click="publish">
            <ForumIcon name="plus" /> 发布帖子
          </button>
        </div>
        <p v-if="muted" class="forum-muted-banner" role="status">当前账号已被论坛禁言，仍可浏览帖子和互动。</p>
        <form class="forum-filters" @submit.prevent="search">
          <label class="forum-search">
            <ForumIcon name="search" />
            <span class="forum-sr">搜索帖子</span>
            <input v-model="queryInput" class="forum-field" type="search" maxlength="80" placeholder="搜索标题、正文或昵称" />
          </label>
          <button type="submit" class="forum-button">搜索</button>
          <label class="forum-sort">
            <span class="forum-sr">帖子排序</span>
            <select v-model="sort" class="forum-field" @change="load()">
              <option value="new">最新发布</option><option value="hot">按热度</option>
            </select>
          </label>
          <button type="button" class="forum-icon-button" aria-label="刷新帖子" @click="load(); refreshOverview()">
            <ForumIcon name="refresh" />
          </button>
        </form>
        <div v-if="error" class="forum-inline-error" role="alert">
          <span>{{ error }}</span><button type="button" class="forum-text" @click="load(Boolean(items.length))">重试</button>
        </div>
        <div v-if="loading && !items.length" class="forum-feed" role="status" aria-label="正在加载帖子">
          <div v-for="index in 3" :key="index" class="forum-skeleton" aria-hidden="true"><i /><i /><i /></div>
        </div>
        <div v-else-if="!items.length && !error" class="forum-empty">
          <span class="forum-empty-icon"><ForumIcon :name="query ? 'search' : 'forum'" /></span>
          <h3>{{ query ? "没有找到相关帖子" : "这里还没有帖子" }}</h3>
          <p>{{ query ? "试试其他关键词。" : selection === "all" ? "分享你今天的食堂体验。" : "可以切换分类查看其他讨论。" }}</p>
        </div>
        <div v-else class="forum-feed">
          <ForumPost v-for="(post, index) in items" :key="post.id" :post="post" :client="client"
                     :interactive="participant" :busy="working.has(post.id)"
                     :style="{ '--forum-delay': Math.min(index, 6) * 33 + 'ms' }" @open="openPost" @reaction="react" />
        </div>
        <button v-if="hasMore" type="button" class="forum-button forum-more" :disabled="loading" @click="load(true)">
          {{ loading ? "加载中…" : "加载更多帖子" }}
        </button>
      </div>
      <div v-else-if="view === 'new' || view === 'edit'" class="forum-content">
        <h2 class="forum-view-title">{{ view === "edit" ? "编辑帖子" : "发布帖子" }}</h2>
        <ForumEditor :post="view === 'edit' ? current : undefined" :category="selection" :role="role" :client="client"
                     @cancel="view === 'edit' ? openPost(current.id) : back()" @saved="saved" />
      </div>
      <div v-else class="forum-content">
        <ForumThread v-if="current" :key="current.id" :post="current" :client="client" :participant="participant"
                     :muted="muted" :reaction-busy="working.has(current.id)" @back="back" @edit="edit"
                     @reaction="react" @changed="changed" @removed="removed" @notice="notify" />
        <div v-else-if="detailLoading" class="forum-skeleton" role="status" aria-label="正在加载帖子详情"><i /><i /><i /></div>
        <div v-else-if="detailError" class="forum-inline-error" role="alert">
          <span>{{ detailError }}</span><button type="button" class="forum-text" @click="back">返回帖子列表</button>
        </div>
      </div>
    </section>
    <ForumSidebar :overview="overview" :error="overviewError" @open="openPost" @category="select" @retry="refreshOverview" />
    <Transition name="forum-toast">
      <div v-if="notice" class="forum-notice" :class="{ 'is-error': failedNotice }" :role="failedNotice ? 'alert' : 'status'">
        <ForumIcon :name="failedNotice ? 'info' : 'check'" /><span>{{ notice }}</span>
      </div>
    </Transition>
  </div>
</template>
