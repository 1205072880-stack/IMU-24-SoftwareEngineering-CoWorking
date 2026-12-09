<script setup>
import { computed, nextTick, onBeforeUnmount, ref } from "vue";
import ForumActionForm from "../../../../shared/forum/ForumActionForm.vue";
import ForumAuthor from "../../../../shared/forum/ForumAuthor.vue";
import ForumIcon from "../../../../shared/forum/ForumIcon.vue";
import ForumPost from "../../../../shared/forum/ForumPost.vue";
import { categories, categoryLabel, createForumClient, displayDate, number } from "../../../../shared/forum/forum-api";
import { useForumList } from "../../../../shared/forum/useForumList";
import "../../../../shared/forum/forum.css";

const client = createForumClient("admin");
const tabs = [
  { key: "posts", label: "帖子", icon: "all" },
  { key: "comments", label: "评论", icon: "chat" },
  { key: "reports", label: "举报", icon: "flag" },
  { key: "mutes", label: "禁言", icon: "shield" },
];
const cards = [
  { key: "posts", label: "帖子总数", icon: "all", tab: "posts" },
  { key: "comments", label: "评论总数", icon: "chat", tab: "comments" },
  { key: "reactions", label: "点赞与收藏", icon: "heart" },
  { key: "pendingReports", label: "待处理举报", icon: "flag", tab: "reports" },
  { key: "mutedAccounts", label: "禁言账号", icon: "shield", tab: "mutes" },
];
const statuses = { pending: "待处理", dismissed: "已驳回", removed: "已删除内容", unavailable: "原内容已撤回" };
const filtersByTab = { posts: "/posts", comments: "/admin/comments", reports: "/admin/reports", mutes: "/admin/mutes" };
const tab = ref("posts");
const keyword = ref("");
const search = ref("");
const category = ref("");
const role = ref("");
const flag = ref("");
const status = ref("pending");
const forPost = ref(null);
const stats = ref(null);
const statsError = ref("");
const notice = ref("");
const action = ref(null);
const actionError = ref("");
const processing = ref(false);
const area = ref(null);
const preview = ref(null);
const previewLoading = ref(false);
const previewError = ref("");
const { items, loading, error, hasMore, load } = useForumList((page, signal) => {
  const params = { page, size: 15 };
  if (tab.value === "reports") params.status = status.value;
  else params.q = search.value;
  if (tab.value === "posts") Object.assign(params, { category: category.value, role: role.value, flag: flag.value });
  if (tab.value === "comments" && forPost.value) params.postId = forPost.value.id;
  return client.get(filtersByTab[tab.value], params, signal);
});
let statsRequest;
let previewRequest;
let noticeTimer;
let actionFocus;

async function loadStats() {
  statsRequest?.abort();
  statsRequest = new AbortController();
  const signal = statsRequest.signal;
  try {
    const value = await client.get("/admin/stats", {}, signal);
    if (signal.aborted) return;
    stats.value = value;
    statsError.value = "";
  } catch (problem) {
    if (!signal.aborted) statsError.value = problem.message;
  }
}

function switchTab(key, post = null) {
  if (processing.value) return;
  previewRequest?.abort();
  previewLoading.value = false;
  previewError.value = "";
  preview.value = null;
  action.value = null;
  actionError.value = "";
  notice.value = "";
  tab.value = key;
  keyword.value = search.value = "";
  category.value = flag.value = role.value = "";
  status.value = "pending";
  forPost.value = post;
  load();
}

function runSearch() {
  search.value = keyword.value.trim();
  load();
}

async function showPost(id) {
  if (processing.value) return;
  previewRequest?.abort();
  const request = new AbortController();
  previewRequest = request;
  previewError.value = "";
  preview.value = null;
  previewLoading.value = true;
  try {
    const post = await client.get("/posts/" + id, {}, request.signal);
    if (request.signal.aborted) return;
    preview.value = post;
    await nextTick();
    area.value?.querySelector(".forum-admin-preview button")?.focus({ preventScroll: true });
    area.value?.scrollIntoView({ block: "nearest" });
  } catch (problem) {
    if (!request.signal.aborted) previewError.value = problem.message;
  } finally {
    if (request === previewRequest) previewLoading.value = false;
  }
}

function ask(config) {
  actionFocus = document.activeElement;
  actionError.value = "";
  action.value = config;
  nextTick(() => area.value?.querySelector(".forum-inline-action")?.scrollIntoView({ block: "nearest" }));
}

function cancel() {
  action.value = null;
  nextTick(() => actionFocus?.isConnected && actionFocus.focus({ preventScroll: true }));
}

function removePost(post) {
  ask({
    icon: "trash", title: "删除帖子《" + post.title + "》？", danger: true, confirm: "删除帖子",
    description: "图片、评论和互动会一并删除，举报处理记录会保留。",
    run: () => client.remove("/posts/" + post.id),
    success: "违规帖子已删除", closePreview: true,
  });
}

function removeComment(comment) {
  ask({
    icon: "trash", title: "删除 " + comment.author.name + " 的评论？", danger: true, confirm: "删除评论",
    description: "该评论下其他人的回复会保留。",
    run: () => client.remove("/posts/" + comment.postId + "/comments/" + comment.id),
    success: "评论已删除",
  });
}

function changeFlag(post, field, label) {
  const enabled = !post[field];
  invoke({
    run: () => client.update("/admin/posts/" + post.id + "/flags", { [field]: enabled }),
    success: enabled ? "已设为" + label : "已取消" + label,
    onSuccess: () => {
      post[field] = enabled;
      if (preview.value?.id === post.id) preview.value[field] = enabled;
    },
  });
}

function handle(report, action) {
  const remove = action === "remove";
  ask({
    icon: "flag", title: remove ? "删除这条举报对应的内容？" : "驳回这条举报？",
    description: remove ? "内容将从论坛移除，处理结果将归档。" : "内容会保留，举报将归档。",
    danger: remove, confirm: remove ? "删除并处理" : "确认驳回",
    run: () => client.update("/admin/reports/" + report.id, { action }),
    success: "举报已处理", closePreview: remove,
  });
}

function mute(author, active) {
  ask({
    icon: "shield", title: (active ? "禁言 " : "解除禁言 ") + author.name + "？",
    description: active ? "该账号暂时无法在论坛发帖、编辑和评论。" : "",
    reason: active ? "禁言原因" : "", confirm: active ? "确认禁言" : "解除禁言", danger: active,
    run: (reason) => client.update("/admin/mutes/" + author.kind + "/" + author.id, { active, reason }),
    success: active ? "账号已禁言" : "禁言已解除",
  });
}

async function invoke(config, reason) {
  if (processing.value) return;
  processing.value = true;
  actionError.value = "";
  try {
    await config.run(reason);
    if (config.closePreview) preview.value = null;
    config.onSuccess?.();
    if (action.value) cancel();
    clearTimeout(noticeTimer);
    notice.value = config.success;
    noticeTimer = setTimeout(() => { notice.value = ""; }, 3200);
    await Promise.all([load(), loadStats()]);
  } catch (problem) {
    actionError.value = problem.message;
  } finally {
    processing.value = false;
  }
}

load();
loadStats();
onBeforeUnmount(() => {
  statsRequest?.abort();
  previewRequest?.abort();
  clearTimeout(noticeTimer);
});
</script>

<template>
  <div class="forum-admin">
    <dl class="forum-admin-stats" aria-label="论坛统计">
      <div v-for="item in cards" :key="item.key" class="forum-admin-stat">
        <dt><ForumIcon :name="item.icon" /> {{ item.label }}</dt>
        <dd><button v-if="item.tab" type="button" :disabled="processing" :aria-label="item.label + ' ' + (stats ? number(stats[item.key]) : '加载中')" @click="switchTab(item.tab)">{{ stats ? number(stats[item.key]) : "…" }}</button>
            <template v-else>{{ stats ? number(stats[item.key]) : "…" }}</template></dd>
      </div>
    </dl>
    <div v-if="statsError" class="forum-inline-error" role="alert">
      <span>{{ statsError }}</span><button type="button" class="forum-text" @click="loadStats">重试统计</button>
    </div>
    <section ref="area" class="forum-admin-panel" aria-label="内容管理">
      <div class="forum-admin-bar">
        <nav class="forum-admin-tabs" aria-label="论坛管理分区">
          <button v-for="item in tabs" :key="item.key" type="button" :aria-current="tab === item.key ? 'true' : undefined"
                  :disabled="processing" @click="switchTab(item.key)"><ForumIcon :name="item.icon" /> {{ item.label }}</button>
        </nav>
        <button type="button" class="forum-icon-button" aria-label="刷新管理列表" :disabled="processing" @click="load(); loadStats()">
          <ForumIcon name="refresh" />
        </button>
      </div>
      <form class="forum-filters forum-admin-filters" @submit.prevent="runSearch">
        <template v-if="tab !== 'reports'">
          <label class="forum-search">
            <ForumIcon name="search" /><span class="forum-sr">搜索管理列表</span>
            <input v-model="keyword" type="search" class="forum-field" maxlength="80" :disabled="processing"
                   :placeholder="tab === 'mutes' ? '搜索禁言账号昵称' : '搜索内容或作者昵称'" />
          </label>
          <button type="submit" class="forum-button" :disabled="processing">搜索</button>
        </template>
        <template v-if="tab === 'posts'">
          <select v-model="category" class="forum-field forum-admin-select" aria-label="分类筛选" :disabled="processing" @change="load()">
            <option value="">全部分类</option><option v-for="item in categories" :key="item.key" :value="item.key">{{ item.label }}</option>
          </select>
          <select v-model="role" class="forum-field forum-admin-select" aria-label="作者身份筛选" :disabled="processing" @change="load()">
            <option value="">全部身份</option><option value="student">学生</option><option value="merchant">商家</option>
          </select>
          <select v-model="flag" class="forum-field forum-admin-select" aria-label="帖子标记筛选" :disabled="processing" @change="load()">
            <option value="">所有状态</option><option value="pinned">已置顶</option><option value="featured">精华</option>
          </select>
        </template>
        <select v-if="tab === 'reports'" v-model="status" class="forum-field forum-admin-select" aria-label="举报状态筛选"
                :disabled="processing" @change="load()">
          <option value="">全部举报</option>
          <option v-for="(label, key) in statuses" :key="key" :value="key">{{ label }}</option>
        </select>
        <button v-if="forPost" type="button" class="forum-button" :disabled="processing" @click="switchTab('comments')">
          {{ forPost.title }} <ForumIcon name="close" />
        </button>
      </form>

      <div v-if="previewLoading" class="forum-subtle" role="status">正在读取帖子…</div>
      <div v-if="previewError" class="forum-inline-error" role="alert">{{ previewError }}</div>
      <div v-if="preview" class="forum-admin-preview">
        <button type="button" class="forum-back" :disabled="processing" @click="preview = null"><ForumIcon name="close" /> 关闭详情</button>
        <ForumPost :post="preview" :client="client" detail>
          <div class="forum-admin-actions">
            <button type="button" class="forum-text" :disabled="processing" @click="switchTab('comments', preview)">查看评论</button>
            <button type="button" class="forum-text" :disabled="processing" @click="removePost(preview)">删除帖子</button>
          </div>
        </ForumPost>
      </div>
      <ForumActionForm v-if="action" :key="action.title" :action="action" :busy="processing" :error="actionError"
                       @cancel="cancel" @confirm="invoke(action, $event)" />
      <p v-else-if="actionError" class="forum-inline-error" role="alert">{{ actionError }}</p>
      <p v-if="notice" class="forum-admin-notice" role="status"><ForumIcon name="check" /> {{ notice }}</p>
      <div v-if="error" class="forum-inline-error" role="alert">
        <span>{{ error }}</span><button type="button" class="forum-text" @click="load(Boolean(items.length))">重试</button>
      </div>
      <div v-if="loading && !items.length" class="forum-skeleton" role="status" aria-label="正在加载管理列表"><i /><i /><i /></div>
      <p v-else-if="!items.length && !error" class="forum-empty">没有符合当前条件的记录。</p>
      <div v-else class="forum-admin-list">
        <template v-if="tab === 'posts'">
          <article v-for="post in items" :key="post.id" class="forum-admin-row">
            <div class="forum-admin-row-head">
              <ForumAuthor :author="post.author" :date="post.createdAt" />
              <div class="forum-post-tags">
                <span v-if="post.pinned" class="forum-badge forum-pin"><ForumIcon name="pin" />置顶</span>
                <span v-if="post.featured" class="forum-badge forum-featured"><ForumIcon name="star" />精华</span>
                <span class="forum-badge forum-category">{{ categoryLabel(post.category) }}</span>
              </div>
            </div>
            <h3><button type="button" class="forum-title-button" @click="showPost(post.id)">{{ post.title }}</button></h3>
            <p class="forum-admin-excerpt">{{ post.content }}</p>
            <div class="forum-admin-row-head forum-admin-foot">
              <span class="forum-subtle">{{ number(post.likeCount) }} 赞 · {{ number(post.commentCount) }} 评论 · {{ number(post.bookmarkCount) }} 收藏</span>
              <div class="forum-admin-actions">
                <button type="button" class="forum-text" :disabled="processing" @click="switchTab('comments', post)">查看评论</button>
                <button type="button" class="forum-text" :disabled="processing" @click="changeFlag(post, 'pinned', '置顶')">{{ post.pinned ? "取消置顶" : "置顶" }}</button>
                <button type="button" class="forum-text" :disabled="processing" @click="changeFlag(post, 'featured', '精华')">{{ post.featured ? "取消精华" : "设为精华" }}</button>
                <button type="button" class="forum-text" :disabled="processing" @click="mute(post.author, true)">禁言</button>
                <button type="button" class="forum-text" :disabled="processing" @click="removePost(post)">删除</button>
              </div>
            </div>
          </article>
        </template>
        <template v-else-if="tab === 'comments'">
          <article v-for="comment in items" :key="comment.id" class="forum-admin-row">
            <div class="forum-admin-row-head">
              <ForumAuthor :author="comment.author" :date="comment.createdAt" />
              <button type="button" class="forum-text forum-admin-post-link" @click="showPost(comment.postId)">{{ comment.postTitle }}</button>
            </div>
            <p v-if="comment.parentId" class="forum-subtle">{{ comment.replyTo ? "回复 " + comment.replyTo : "回复的评论已删除" }}</p>
            <p class="forum-admin-excerpt">{{ comment.content }}</p>
            <div class="forum-admin-actions">
              <button type="button" class="forum-text" :disabled="processing" @click="mute(comment.author, true)">禁言</button>
              <button type="button" class="forum-text" :disabled="processing" @click="removeComment(comment)">删除评论</button>
            </div>
          </article>
        </template>
        <template v-else-if="tab === 'reports'">
          <article v-for="report in items" :key="report.id" class="forum-admin-row forum-admin-report">
            <div class="forum-admin-row-head">
              <h3>{{ report.targetKind === "post" ? "帖子举报" : "评论举报" }}</h3>
              <span class="forum-badge" :class="report.status === 'pending' ? 'forum-featured' : 'forum-category'">{{ statuses[report.status] }}</span>
            </div>
            <p class="forum-subtle">举报人 {{ report.reporterName || "已注销账号" }} · {{ displayDate(report.createdAt) }}</p>
            <p class="forum-admin-excerpt"><strong>举报原因</strong> {{ report.reason }}</p>
            <blockquote>{{ report.excerpt }}</blockquote>
            <div class="forum-admin-row-head forum-admin-foot">
              <ForumAuthor :author="report.author" />
              <div class="forum-admin-actions">
                <button v-if="report.status === 'pending'" type="button" class="forum-text" @click="showPost(report.postId)">查看原帖</button>
                <button type="button" class="forum-text" :disabled="processing" @click="mute(report.author, true)">禁言</button>
                <template v-if="report.status === 'pending'">
                  <button type="button" class="forum-text" :disabled="processing" @click="handle(report, 'dismiss')">驳回</button>
                  <button type="button" class="forum-button forum-danger" :disabled="processing" @click="handle(report, 'remove')">删除内容</button>
                </template>
                <span v-else class="forum-subtle">{{ displayDate(report.handledAt) }}</span>
              </div>
            </div>
          </article>
        </template>
        <template v-else>
          <article v-for="entry in items" :key="entry.author.kind + ':' + entry.author.id" class="forum-admin-row">
            <div class="forum-admin-row-head">
              <ForumAuthor :author="entry.author" :date="entry.updatedAt" />
              <button type="button" class="forum-button" :disabled="processing" @click="mute(entry.author, false)">解除禁言</button>
            </div>
            <p class="forum-admin-excerpt">{{ entry.reason }}</p>
          </article>
        </template>
      </div>
      <button v-if="hasMore" type="button" class="forum-button forum-more" :disabled="loading || processing" @click="load(true)">
        {{ loading ? "加载中…" : "加载更多" }}
      </button>
    </section>
  </div>
</template>
