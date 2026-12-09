<script setup>
import { computed, ref, watch } from "vue";
import CouponTicket from "./CouponTicket.vue";
import CouponCatalog from "./CouponCatalog.vue";
import { campaignScope, date, states, types, yuan } from "./format";
import { requestKey } from "../forum/forum-api";
import { useForumList } from "../forum/useForumList";

const props = defineProps({ campaign: Object, role: String, request: Function });
const emit = defineEmits(["update"]);
const tab = ref("issued");
const user = ref("");
const busy = ref(false);
const grantNotice = ref("");
const grantError = ref("");
let pending;
const path = computed(() => "/marketing/coupons/" + props.campaign.id);
const history = { issued: "领取记录", used: "核销记录", log: "操作日志" };
const labels = { create: "创建草稿", edit: "修改草稿", publish: "发布", pause: "暂停", resume: "恢复", offline: "下架", void: "作废", grant: "定向发放" };
const { items, hasMore, load, error, loading } = useForumList((page) => props.request(path.value + "/history?kind=" + tab.value + "&page=" + page));
watch(tab, () => load(), { immediate: true });
async function grant() {
  if (!user.value || busy.value) return;
  busy.value = true;
  grantError.value = "";
  grantNotice.value = "";
  if (pending?.userId !== user.value) pending = { userId: user.value, requestKey: requestKey() };
  try {
    await props.request(path.value + "/grant", "POST", pending);
    pending = undefined;
    grantNotice.value = "已发放到该学生卡包。";
    emit("update");
    if (tab.value === "issued") load();
  } catch (problem) {
    grantError.value = problem.message;
  } finally {
    busy.value = false;
  }
}
</script>

<template>
  <div class="coupon-admin-detail">
    <div class="coupon-detail-columns">
      <CouponTicket :campaign="campaign" />
      <dl class="coupon-rule-grid">
        <div><dt>活动状态</dt><dd>{{ states[campaign.activity] }}</dd></div>
        <div><dt>优惠类型</dt><dd>{{ types[campaign.method] }}</dd></div>
        <div><dt>人群</dt><dd>{{ { all: "全部学生", new: "首单学生", targeted: "指定学生群体" }[campaign.audience] }}</dd></div>
        <div><dt>每人限领</dt><dd>{{ campaign.perUser }} 张</dd></div>
        <div><dt>领取开始</dt><dd>{{ date(campaign.claimStart) }}</dd></div>
        <div><dt>领取结束</dt><dd>{{ date(campaign.claimEnd) }}</dd></div>
        <div><dt>使用范围</dt><dd>{{ campaignScope(campaign) }}</dd></div>
        <div><dt>叠加</dt><dd>{{ campaign.stackable ? "允许" : "单独使用" }}</dd></div>
      </dl>
    </div>
    <p>{{ campaign.description }}</p>
    <form v-if="role==='admin' && campaign.issuer==='platform' && campaign.activity==='active'" class="coupon-grant" @submit.prevent="grant">
      <CouponCatalog v-model="user" :request="request" type="student" label="定向发放给学生" :disabled="busy" />
      <button class="coupon-button coupon-primary" type="submit" :disabled="!user || busy">{{ busy ? "发放中…" : "发放一张" }}</button>
    </form>
    <p v-if="grantNotice" class="coupon-feedback" role="status">{{ grantNotice }}</p><p v-if="grantError" class="coupon-feedback coupon-error" role="alert">{{ grantError }}</p>
    <nav class="coupon-tabs" aria-label="活动明细"><button v-for="(label,key) in history" :key="key" type="button" :aria-pressed="tab===key" @click="tab=key">{{ label }}</button></nav>
    <div v-if="error" class="coupon-feedback coupon-error" role="alert">{{ error }} <button type="button" class="coupon-button" @click="load()">重试</button></div>
    <el-table :data="items" v-loading="loading && !items.length" empty-text="暂无记录">
      <template v-if="tab==='issued'">
        <el-table-column prop="name" label="学生" min-width="105" /><el-table-column label="来源" width="85"><template #default="{row}">{{ row.source==='grant' ? '定向发放' : '自主领取' }}</template></el-table-column>
        <el-table-column label="状态" width="85"><template #default="{row}">{{ states[row.state] }}</template></el-table-column>
        <el-table-column label="获得时间" min-width="155"><template #default="{row}">{{ date(row.acquired_at) }}</template></el-table-column>
        <el-table-column label="有效期" min-width="155"><template #default="{row}">{{ date(row.expires_at) }}</template></el-table-column>
      </template>
      <template v-else-if="tab==='used'">
        <el-table-column prop="number" label="订单" min-width="155" /><el-table-column prop="name" label="学生" min-width="100" />
        <el-table-column label="原优惠" min-width="80"><template #default="{row}">¥{{ yuan(row.discount_cents) }}</template></el-table-column>
        <el-table-column label="状态" min-width="85"><template #default="{row}">{{ states[row.state] }}</template></el-table-column>
        <el-table-column label="核销时间" min-width="155"><template #default="{row}">{{ date(row.used_at) }}</template></el-table-column>
      </template>
      <template v-else>
        <el-table-column prop="name" label="操作人" min-width="100" /><el-table-column label="操作" width="95"><template #default="{row}">{{ labels[row.action] || row.action }}</template></el-table-column>
        <el-table-column prop="reason" label="原因" min-width="160" /><el-table-column label="操作时间" min-width="155"><template #default="{row}">{{ date(row.created_at) }}</template></el-table-column>
      </template>
    </el-table>
    <button v-if="hasMore" type="button" class="coupon-button coupon-more" :disabled="loading" @click="load(true)">加载更多</button>
  </div>
</template>
