<template>
  <div style="padding:24px" v-loading="loading">
    <el-card><h2>店铺信息</h2>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="窗口">{{ merchant.name || '—' }}</el-descriptions-item>
        <el-descriptions-item label="食堂">{{ merchant.canteenName || '—' }}</el-descriptions-item>
        <el-descriptions-item label="窗口号">{{ merchant.windowNumber || '—' }}</el-descriptions-item>
        <el-descriptions-item label="取餐方式">到店自取</el-descriptions-item>
      </el-descriptions>
      <h3>订单设置</h3>
      <el-switch :model-value="settings.autoAcceptOrder===1" :disabled="loading || saving" active-text="自动接单" @change="toggle" />
      <p>开启后，学生钱包支付成功的订单直接进入制作中；关闭后，需要在订单管理中手动接单。</p>
      <el-button :disabled="loading || saving" @click="load">刷新设置</el-button>
    </el-card>
  </div>
</template>
<script setup>
import {ref,onMounted} from 'vue'
import {ElMessage} from 'element-plus'
import request from '@/api/request'
const merchant=ref({}),settings=ref({}),loading=ref(false),saving=ref(false)
const user=JSON.parse(localStorage.getItem('userInfo') || '{}')
async function load(){
 loading.value=true
 try{
  const [shop,config]=await Promise.all([request({url:'/merchant/byEmployee/'+user.id}),request({url:'/merchantSettings'})])
  if(shop.code!==1 || config.code!==1) throw Error(shop.msg || config.msg || '加载失败')
  merchant.value=shop.data;settings.value=config.data
 }catch(e){if(!e.authExpired)ElMessage.error(e.message)}finally{loading.value=false}
}
async function toggle(){
 saving.value=true
 try{
  const result=await request({url:'/merchantSettings/toggleAutoAccept',method:'put'})
  if(result.code!==1)throw Error(result.msg || '设置失败')
  await load();ElMessage.success('接单设置已保存')
 }catch(e){if(!e.authExpired)ElMessage.error(e.message)}finally{saving.value=false}
}
onMounted(load)
</script>
