<script setup>
import StaffWorkbench from '../../../../shared/components/StaffWorkbench.vue'
const items = [
  ['user','用户与钱包','Wallet','调整学生余额，查看收支明细'],
  ['order','订单查询','Tickets','核对各窗口的订单与取餐进度'],
  ['canteen','食堂管理','School','维护食堂信息与营业状态'],
  ['merchant','商家管理','Shop','开通窗口账号，维护商家资料'],
  ['forum','论坛管理','ChatDotRound','查看帖子、评论与待处理举报'],
  ['coupons','优惠券管理','Ticket','发放平台券，查看窗口优惠']
]
</script>
<template><StaffWorkbench :items="items" /></template>
