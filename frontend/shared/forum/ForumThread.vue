<script setup>
import { nextTick, ref, watch } from "vue";
import ForumActionForm from "./ForumActionForm.vue";
import ForumAuthor from "./ForumAuthor.vue";
import ForumIcon from "./ForumIcon.vue";
import ForumPost from "./ForumPost.vue";
import { number, requestKey } from "./forum-api";
import { useForumList } from "./useForumList";

const props = defineProps({
  post: { type: Object, required: true },
  client: { type: Object, required: true },
  participant: Boolean,
  muted: Boolean,
  reactionBusy: Boolean,
});
const emit = defineEmits(["back", "edit", "reaction", "removed", "changed", "notice"]);
const path = "/posts/" + props.post.id;
const { items, loading, error, hasMore, load, cancel } = useForumList((page, signal) =>
  props.client.get(path + "/comments", { page }, signal));
const expanded = ref(true);
const commentInput = ref(null);
const comment = ref("");
const commentKey = ref(requestKey());
const sending = ref(false);
const commentError = ref("");
const replyTo = ref(null);
const action = ref(null);
const actionBusy = ref(false);
const actionError = ref("");
const actionArea = ref(null);
let previousAction;
watch(expanded, (open) => {
  if (open) load();
  else cancel();
}, { immediate: true });

function reply(item) {
  if (sending.value || props.muted) return;
  replyTo.value = item;
  commentKey.value = requestKey();
  commentInput.value?.focus();
}

async function sendComment() {
  if (!comment.value.trim() || sending.value) return;
  sending.value = true;
  commentError.value = "";
  try {
    await props.client.create(path + "/comments", {
      content: comment.value,
      parentId: replyTo.value?.id,
      requestKey: commentKey.value,
    });
    comment.value = "";
    replyTo.value = null;
    commentKey.value = requestKey();
    await load();
    emit("changed");
    emit("notice", "评论已发布");
  } catch (problem) {
    commentError.value = problem.message;
  } finally {
    sending.value = false;
  }
}

function ask(type, id) {
  previousAction = document.activeElement;
  actionError.value = "";
  if (type === "reportPost" || type === "reportComment") {
    action.value = {
      icon: "flag", title: type === "reportPost" ? "举报帖子" : "举报评论",
      reason: "举报原因", confirm: "提交举报", type, id,
    };
  } else {
    action.value = {
      icon: "trash", title: type === "deletePost" ? "删除这篇帖子？" : "删除这条评论？",
      description: type === "deletePost" ? "帖子及其图片、评论和互动记录会一并删除。" : "已收到的回复会保留。",
      confirm: "确认删除", danger: true, type, id,
    };
  }
  nextTick(() => actionArea.value?.scrollIntoView({ block: "nearest" }));
}

function cancelAction() {
  action.value = null;
  nextTick(() => previousAction?.isConnected && previousAction.focus({ preventScroll: true }));
}

async function submitAction(reason) {
  if (actionBusy.value) return;
  const { type, id } = action.value;
  actionBusy.value = true;
  actionError.value = "";
  try {
    if (type === "reportPost" || type === "reportComment") {
      const status = await props.client.create("/reports", { targetKind: type === "reportPost" ? "post" : "comment", targetId: id, reason });
      emit("notice", status === "pending" ? "举报已提交，等待管理员处理" : "此前提交的举报已处理");
    } else if (type === "deletePost") {
      await props.client.remove(path);
      emit("removed");
      return;
    } else {
      await props.client.remove(path + "/comments/" + id);
      if (replyTo.value?.id === id) replyTo.value = null;
      if (expanded.value) await load();
      emit("changed");
      emit("notice", "评论已删除");
    }
    cancelAction();
  } catch (problem) {
    actionError.value = problem.message;
  } finally {
    actionBusy.value = false;
  }
}
</script>

<template>
  <div class="forum-thread">
    <button type="button" class="forum-back" @click="$emit('back')">
      <ForumIcon name="left" /> 返回帖子列表
    </button>
    <ForumPost :post="post" :client="client" :interactive="participant"
               :busy="reactionBusy" detail @reaction="(item, kind) => $emit('reaction', item, kind)">
      <div v-if="participant" class="forum-post-actions">
        <template v-if="post.mine">
          <button type="button" class="forum-text" :disabled="muted" @click="$emit('edit')"><ForumIcon name="edit" /> 编辑</button>
          <button type="button" class="forum-text" @click="ask('deletePost', post.id)"><ForumIcon name="trash" /> 删除</button>
        </template>
        <button v-else type="button" class="forum-text" @click="ask('reportPost', post.id)"><ForumIcon name="flag" /> 举报</button>
      </div>
    </ForumPost>
    <div ref="actionArea" class="forum-thread-action">
      <ForumActionForm v-if="action" :key="action.type + action.id" :action="action" :busy="actionBusy" :error="actionError"
                       @confirm="submitAction" @cancel="cancelAction" />
    </div>
    <section class="forum-comments">
      <div class="forum-section-head">
        <h3>讨论 <span>{{ number(post.commentCount) }}</span></h3>
        <button type="button" class="forum-text" :aria-expanded="expanded" aria-controls="forum-comment-list" @click="expanded = !expanded">
          {{ expanded ? "收起评论" : "展开评论" }}
        </button>
      </div>
      <Transition name="forum-expand">
        <div v-if="expanded" id="forum-comment-list" class="forum-comment-area">
          <div class="forum-comment-inner">
            <form v-if="participant && !muted" class="forum-comment-form" @submit.prevent="sendComment">
              <div v-if="replyTo" class="forum-reply-target">
                <span>回复 {{ replyTo.author.name }}</span>
                <button type="button" class="forum-text" :disabled="sending" @click="reply(null)">取消回复</button>
              </div>
              <label class="forum-label">
                <span class="forum-sr">{{ replyTo ? "回复内容" : "评论内容" }}</span>
                <textarea ref="commentInput" v-model="comment" class="forum-field"
                          rows="3" maxlength="600" required :disabled="sending"
                          :placeholder="replyTo ? '写下你的回复…' : '说说你的看法…'" />
              </label>
              <p v-if="commentError" role="alert" class="forum-error">{{ commentError }}</p>
              <div class="forum-form-actions">
                <button type="submit" class="forum-button forum-primary" :disabled="sending || !comment.trim()">
                  {{ sending ? "正在发送…" : replyTo ? "发送回复" : "发布评论" }}
                </button>
              </div>
            </form>
            <p v-if="muted" class="forum-muted-banner" role="status">当前账号已被论坛禁言，仍可浏览内容。</p>
            <div v-if="error" class="forum-inline-error" role="alert">
              <span>{{ error }}</span>
              <button type="button" class="forum-text" @click="load()">重试</button>
            </div>
            <p v-if="loading && !items.length" class="forum-subtle" role="status">正在加载评论…</p>
            <p v-else-if="!items.length && !error" class="forum-subtle">还没有评论。</p>
            <article v-for="item in items" :key="item.id" class="forum-comment" :class="{ 'is-reply': item.parentId }">
              <ForumAuthor :author="item.author" :date="item.createdAt" />
              <p v-if="item.parentId" class="forum-comment-context">{{ item.replyTo ? "回复 " + item.replyTo : "回复的评论已删除" }}</p>
              <p class="forum-comment-text">{{ item.content }}</p>
              <div v-if="participant" class="forum-comment-actions">
                <button type="button" class="forum-text" :disabled="muted || sending" @click="reply(item)">回复</button>
                <button v-if="item.mine" type="button" class="forum-text" @click="ask('deleteComment', item.id)">删除评论</button>
                <button v-else type="button" class="forum-text" @click="ask('reportComment', item.id)">举报评论</button>
              </div>
            </article>
            <button v-if="hasMore" type="button" class="forum-button forum-more" :disabled="loading" @click="load(true)">
              {{ loading ? "加载中…" : "加载更多评论" }}
            </button>
          </div>
        </div>
      </Transition>
    </section>
  </div>
</template>
