const money = new Intl.NumberFormat("zh-CN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
export const yuan = (cents) => money.format(Number(cents || 0) / 100);
export const date = (value) => value ? String(value).slice(0, 16).replace("T", " ") : "—";
export const types = { fixed: "无门槛券", threshold: "满减券", rate: "折扣券" };
export const states = {
  active: "发放中", draft: "草稿", upcoming: "未开始", paused: "已暂停", offline: "已下架",
  void: "已作废", ended: "已结束", sold_out: "已领完",
  available: "可使用", locked: "已锁定", used: "已使用", expired: "已过期",
  released: "已解锁", returned: "已返还", forfeited: "不再返还",
};
export const issuers = { platform: "平台券", merchant: "商家券" };

export function campaignScope(campaign) {
  const labels = campaign.scopeLabels || [];
  if (labels.length) return [...new Set(labels)].join("、");
  return campaign.issuer === "merchant" ? "本店餐品" : "全平台";
}

export function requirement(campaign) {
  const parts = [];
  if (Number(campaign.minCents) > 0) parts.push("适用餐品满 ¥" + yuan(campaign.minCents));
  else parts.push("无消费门槛");
  if (campaign.capCents) parts.push("最多减 ¥" + yuan(campaign.capCents));
  return parts.join(" · ");
}
