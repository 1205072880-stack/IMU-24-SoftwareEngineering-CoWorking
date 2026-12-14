<script setup>
import StaffWorkbench from '../../../../shared/components/StaffWorkbench.vue'
const items = [
  ['order','订单管理','Tickets','接单、出餐，处理协商退款'],
  ['food','菜品管理','Food','调整菜品价格、口味与上架状态'],
  ['sales','销量与备餐','TrendCharts','按餐次查看销量与明日备餐建议'],
  ['category','分类管理','Grid','整理窗口的菜品与套餐分类'],
  ['settings','店铺设置','Setting','管理窗口营业与自动接单'],
  ['coupons','营销管理','Ticket','发布优惠活动，查看领券与核销']
]
</script>
<template><StaffWorkbench :items="items" /></template>
