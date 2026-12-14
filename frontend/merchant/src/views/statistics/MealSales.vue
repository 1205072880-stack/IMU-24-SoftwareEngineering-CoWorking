<script setup>
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { engine } from '../../../../shared/coupons/chart-engine'
import request from '@/api/request'
const periods = [7,14,30]
const meals = ['早餐','午餐','晚餐']
const hours = ['00:00 – 09:59','10:00 – 15:59','16:00 – 23:59']
const days = ref(7), selected = ref(''), loading = ref(false), error = ref('')
const data = ref({ dates:[], sales:[], menu:[] })
const canvas = ref(null)
let chart, observer
async function load() {
  loading.value=true
  error.value=''
  try {
    const res=await request.get('/statistics/merchant/meals',{params:{days:days.value}})
    if (res.code!==1) throw new Error(res.msg)
    data.value=res.data
    if (!items.value.has(selected.value)) selected.value=''
  } catch(e) {error.value=e.message}
  finally {loading.value=false}
}
const items=computed(()=>{
  const map=new Map(data.value.menu.map(m=>[m.itemKey,m.name]))
  for(const row of data.value.sales) if(!map.has(row.itemKey)) map.set(row.itemKey,row.label)
  return map
})
const series=computed(()=>{
  const rows=meals.map(()=>data.value.dates.map(()=>0))
  for(const row of data.value.sales) {
    if(selected.value && row.itemKey!==selected.value) continue
    rows[row.meal][data.value.dates.indexOf(row.dayKey)]+=Number(row.qty)
  }
  return rows
})
const history=computed(()=>data.value.dates.slice(0,-1))
const suggestions=computed(()=>{
  // 使用完整自然日（含零销量日），不把尚未结束的今天纳入均值。
  const index=new Map(data.value.menu.map(m=>[m.itemKey,{...m,sum:[0,0,0],total:0}]))
  for(const r of data.value.sales) {
    const entry=index.get(r.itemKey)
    if(!entry || !history.value.includes(r.dayKey)) continue
    entry.sum[r.meal]+=Number(r.qty)
    entry.total+=Number(r.qty)
  }
  return [...index.values()].filter(x=>!selected.value || x.itemKey===selected.value)
    .sort((a,b)=>b.total-a.total)
})
function draw() {
  if(!chart) return
  chart.setOption({
    animationDuration:300,
    animation:!matchMedia('(prefers-reduced-motion: reduce)').matches,
    color:['#dd8829','#3565cf','#179282'],tooltip:{trigger:'axis',renderMode:'richText'},
    legend:{top:4},grid:{left:42,right:20,top:46,bottom:30},
    xAxis:{type:'category',data:data.value.dates.map(d=>d.slice(5)),boundaryGap:false},
    yAxis:{type:'value',minInterval:1,splitLine:{lineStyle:{color:'#e5edf6'}}},
    series:meals.map((name,i)=>({name,type:'line',data:series.value[i],symbolSize:7}))
  })
}
watch(series,draw,{flush:'post'})
onMounted(()=>{
  chart=engine.init(canvas.value)
  observer=new ResizeObserver(()=>chart.resize())
  observer.observe(canvas.value)
  load()
})
onBeforeUnmount(()=>{observer?.disconnect();chart?.dispose()})
</script>
<template>
  <div class="meal-report" v-loading="loading">
    <div class="controls">
      <h2>分餐销量</h2>
      <select aria-label="查看菜品" v-model="selected"><option value="">全部餐品</option><option v-for="[key,name] in items" :key="key" :value="key">{{ name }}</option></select>
      <select aria-label="统计周期" v-model="days" @change="load"><option v-for="n in periods" :key="n" :value="n">近 {{n}} 天</option></select>
      <el-button @click="load">刷新</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <div class="summary" v-if="!error">
      <section v-for="(name,i) in meals" :key="name"><span>{{name}} · {{hours[i]}}</span>
      <strong>{{ series[i].reduce((a,b)=>a+b,0) }} 份</strong></section>
    </div>
    <section v-show="!error">
      <h3>{{items.get(selected)||'全部餐品'}} · 每日销量</h3>
      <p>按付款时间统计，扣除已取消及退回的份数，套餐按一份计。含今天截至当前的销量。</p>
      <div ref="canvas" class="trend" role="img" aria-label="早餐、午餐、晚餐销量折线图"></div>
    </section>
    <section v-if="!error">
      <h3>明日备餐建议</h3>
      <p>按前 {{history.length}} 个完整自然日的分餐平均销量向上取整，含零销量日。仅列在售餐品，历史无销量显示「样本不足」。</p>
      <el-table :data="suggestions" empty-text="暂无在售餐品">
        <el-table-column prop="name" label="餐品" min-width="175"/>
        <el-table-column prop="total" label="历史销量（份）" width="145"/>
        <el-table-column v-for="(m,i) in meals" :key="m" :label="m+'建议（份）'" min-width="125">
          <template #default="{row}">{{ row.total ? Math.ceil(row.sum[i]/history.length) : '样本不足' }}</template>
        </el-table-column>
      </el-table>
    </section>
  </div>
</template>
<style scoped>
.meal-report {max-width:1350px;margin:auto;display:grid;gap:18px;color:#193355;grid-template-columns:minmax(0,1fr)}
.controls,.summary {display:flex;align-items:center;gap:14px;flex-wrap:wrap}
.controls h2 {margin:0 auto 0 0;font-size:21px}
.controls select {padding:9px 14px;border-radius:9px;border:1px solid #d7e2f0;background:white;color:inherit;max-width:280px}
section {background:white;border:1px solid #dce5ef;border-radius:16px;padding:21px;box-shadow:0 6px 24px #18356008}
.summary section {flex:1;min-width:185px;border-top:3px solid #dd8829}
.summary section:nth-child(2){border-top-color:#3565cf}
.summary section:last-child{border-top-color:#179282}
strong {display:block;font-size:26px;margin-top:9px}
p,span {color:#566d87;font-size:14px;line-height:1.6}
p {margin:6px 0 15px}
h3 {margin:0;font-size:17px}
.trend {height:230px}
</style>
