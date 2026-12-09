<script setup>
import { onMounted, onBeforeUnmount, ref, watch } from "vue";

const props = defineProps({ stats: Object, engine: Object });
const trend = ref(null);
const rank = ref(null);
let charts, resize, motion;

function draw() {
  if (!charts) return;
  const rows = props.stats?.trend || [];
  const ranking = (props.stats?.ranking || []).slice(0,6).reverse();
  const base = {
    animation: !motion.matches,
    animationDuration: 330,
    textStyle: { fontFamily: '"Segoe UI","Microsoft YaHei",sans-serif', color: "#475569" },
    color: ["#584dce","#288674"],
    tooltip: { trigger: "axis", renderMode: "richText" },
  };
  const short = (value) => value.length > 13 ? value.slice(0,12) + "…" : value;
  charts[0].setOption({
    ...base, grid: { top: 39, right: 14, bottom: 28, left: 35 },
    legend: { top: 0, data: ["领取与发放","核销"] },
    xAxis: { type: "category", data: rows.map((row) => String(row.day).slice(5)), boundaryGap: false },
    yAxis: { type: "value", minInterval: 1, splitLine: { lineStyle: { color: "#e7ecf5" } } },
    series: [
      { name: "领取与发放", type: "line", smooth: true, showSymbol: false, data: rows.map((row) => Number(row.issued)) },
      { name: "核销", type: "line", smooth: true, showSymbol: false, data: rows.map((row) => Number(row.used)) },
    ],
  });
  charts[1].setOption({
    ...base, grid: { top: 34, right: 14, bottom: 25, left: 14, containLabel: true },
    legend: { top: 0, data: ["累计领取","当前核销"] },
    xAxis: { type: "value", minInterval: 1, splitLine: { lineStyle: { color: "#e7ecf5" } } },
    yAxis: { type: "category", data: ranking.map((row) => short(row.name)) },
    series: [
      { name: "累计领取", type: "bar", data: ranking.map((row) => Number(row.issued)), barMaxWidth: 12 },
      { name: "当前核销", type: "bar", data: ranking.map((row) => Number(row.used)), barMaxWidth: 12 },
    ],
  });
}

onMounted(() => {
  charts = [props.engine.init(trend.value), props.engine.init(rank.value)];
  motion = window.matchMedia("(prefers-reduced-motion: reduce)");
  motion.addEventListener("change", draw);
  resize = new ResizeObserver(() => charts?.forEach((chart) => chart.resize()));
  resize.observe(trend.value);
  resize.observe(rank.value);
  draw();
});
watch(() => props.stats, draw);
onBeforeUnmount(() => {
  resize?.disconnect();
  motion?.removeEventListener("change", draw);
  charts?.forEach((chart) => chart.dispose());
  charts = null;
});
</script>

<template>
  <div class="coupon-charts">
    <section class="coupon-metric-panel"><h3>近 14 天领取与核销</h3><div ref="trend" class="coupon-chart" role="img" aria-label="按天展示领取、发放和核销数量"></div></section>
    <section class="coupon-metric-panel"><h3>热门活动对比</h3><p v-if="!stats?.ranking?.length" class="coupon-muted">发布活动后显示排行。</p>
      <div ref="rank" class="coupon-chart" role="img" aria-label="各活动累计领取和当前核销的对比"></div></section>
  </div>
</template>
