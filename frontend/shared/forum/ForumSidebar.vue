<script setup>
import ForumIcon from "./ForumIcon.vue";
import { categoryLabel, number } from "./forum-api";

defineProps({ overview: Object, error: String });
defineEmits(["open", "category", "retry"]);
</script>

<template>
  <aside id="forum-activity" class="forum-rail" aria-label="论坛动态">
    <div v-if="error" class="forum-rail-card forum-inline-error" role="alert">
      <span>动态暂不可用</span><button type="button" class="forum-text" @click="$emit('retry')">重试</button>
    </div>
    <template v-if="overview">
      <section class="forum-rail-card">
        <h2><ForumIcon name="hot" /> 热门帖子</h2>
        <div v-if="overview.popular.length" class="forum-popular">
          <button v-for="post in overview.popular" :key="post.id" type="button" @click="$emit('open', post.id)">
            <span>{{ post.title }}</span><small>{{ number(post.likes) }} 赞 · {{ number(post.comments) }} 评论</small>
          </button>
        </div>
        <p v-else>有互动的帖子会优先出现在这里。</p>
      </section>
      <section v-if="overview.topics.length" class="forum-rail-card">
        <h2><ForumIcon name="chat" /> 近 7 天话题</h2>
        <div class="forum-topic-list">
          <button v-for="topic in overview.topics" :key="topic.category" type="button" class="forum-topic"
                  @click="$emit('category', topic.category)">
            <span>{{ categoryLabel(topic.category) }}</span><span>{{ number(topic.posts) }} 帖</span>
          </button>
        </div>
      </section>
      <section class="forum-rail-card">
        <h2><ForumIcon name="info" /> 公告</h2>
        <details v-for="item in overview.announcements" :key="item.id">
          <summary>{{ item.title }}</summary>
          <p class="forum-announcement">{{ item.content }}</p>
        </details>
        <p v-if="!overview.announcements.length">暂无公告。</p>
      </section>
      <section class="forum-rail-card">
        <h2><ForumIcon name="all" /> 论坛统计</h2>
        <dl class="forum-mini-stats">
          <div><dt>帖子</dt><dd>{{ number(overview.stats.posts) }}</dd></div>
          <div><dt>评论</dt><dd>{{ number(overview.stats.comments) }}</dd></div>
          <div><dt>互动</dt><dd>{{ number(overview.stats.reactions) }}</dd></div>
        </dl>
      </section>
    </template>
  </aside>
</template>
