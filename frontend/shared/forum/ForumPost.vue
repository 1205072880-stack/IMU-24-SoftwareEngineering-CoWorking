<script setup>
import ForumAuthor from "./ForumAuthor.vue";
import ForumIcon from "./ForumIcon.vue";
import ForumImage from "./ForumImage.vue";
import { categoryLabel, number } from "./forum-api";

defineProps({
  post: { type: Object, required: true },
  client: { type: Object, required: true },
  detail: Boolean,
  interactive: Boolean,
  busy: Boolean,
});
defineEmits(["open", "reaction"]);
</script>

<template>
  <article class="forum-post" :class="{ 'forum-post-detail': detail }">
    <div class="forum-post-meta">
      <ForumAuthor :author="post.author" :date="post.createdAt" />
      <div class="forum-post-tags">
        <span v-if="post.merchantName" class="forum-badge"><ForumIcon name="shop" />{{ post.merchantName }}</span>
        <span v-if="post.orderLinked" class="forum-badge">已关联订单</span>
        <span v-if="post.pinned" class="forum-badge forum-pin"><ForumIcon name="pin" />置顶</span>
        <span v-if="post.featured" class="forum-badge forum-featured"><ForumIcon name="star" />精华</span>
        <span class="forum-badge forum-category">{{ categoryLabel(post.category) }}</span>
      </div>
    </div>
    <div class="forum-post-body" :class="{ 'with-cover': !detail && post.images.length }">
      <div class="forum-post-text">
        <h2 v-if="detail">{{ post.title }}</h2>
        <h3 v-else><button type="button" class="forum-title-button" @click="$emit('open', post.id)">{{ post.title }}</button></h3>
        <p :class="{ 'forum-preview-text': !detail }">{{ post.content }}</p>
      </div>
      <button v-if="!detail && post.images.length" type="button" class="forum-cover"
              :aria-label="'查看配图：' + post.title" @click="$emit('open', post.id)">
        <ForumImage :key="post.images[0]" :client="client" :id="post.images[0]" />
      </button>
    </div>
    <div v-if="detail && post.images.length" class="forum-image-grid">
      <ForumImage v-for="(id, index) in post.images" :key="id" :client="client" :id="id" :alt="'帖子配图 ' + (index + 1)" />
    </div>
    <div class="forum-post-footer">
      <div class="forum-engagement">
        <button v-if="interactive" type="button" class="forum-reaction" aria-label="点赞"
                :aria-pressed="post.liked" :disabled="busy" @click="$emit('reaction', post, 'like')">
          <ForumIcon name="heart" /><span>{{ number(post.likeCount) }}</span>
        </button>
        <span v-else class="forum-reaction"><ForumIcon name="heart" />{{ number(post.likeCount) }} 赞</span>
        <button v-if="!detail" type="button" class="forum-reaction" aria-label="查看评论" @click="$emit('open', post.id)">
          <ForumIcon name="chat" /><span>{{ number(post.commentCount) }}</span>
        </button>
        <span v-else class="forum-reaction"><ForumIcon name="chat" />{{ number(post.commentCount) }} 评论</span>
        <button v-if="interactive" type="button" class="forum-reaction" aria-label="收藏"
                :aria-pressed="post.bookmarked" :disabled="busy" @click="$emit('reaction', post, 'bookmark')">
          <ForumIcon name="bookmark" /><span>{{ number(post.bookmarkCount) }}</span>
        </button>
        <span v-else class="forum-reaction"><ForumIcon name="bookmark" />{{ number(post.bookmarkCount) }} 收藏</span>
      </div>
      <slot />
    </div>
  </article>
</template>
