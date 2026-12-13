import { createRouter, createWebHistory } from 'vue-router'
import Layout from '@/layout/index.vue'
const router = createRouter({history: createWebHistory(), routes: [{ path: '/login', component: () => import('@/views/login/index.vue') },
{ path: '/', component: Layout, redirect: '/dashboard', children: [{ path: 'dashboard', component: () => import('@/views/workbench/index.vue'), meta: {title: '工作台'} },
{ path: 'user', component: () => import('@/views/user/index.vue'), meta: { title: '用户与钱包' } },
{ path: 'order', component: () => import('@/views/order/index.vue'), meta: { title: '订单查询' } },
{ path: 'canteen', component: () => import('@/views/canteen/index.vue'), meta: { title: '食堂管理' } },
{ path: 'merchant', component: () => import('@/views/merchant/accounts.vue'), meta: { title: '商家管理' } },
{ path: 'forum', component: () => import('@/views/forum/index.vue'), meta: { title: '论坛管理' } },
{ path: 'coupons', component: () => import('@/views/coupons/index.vue'), meta: { title: '优惠券管理' } }] },
{ path: '/:pathMatch(.*)*', redirect: '/dashboard' }]})
router.beforeEach((to) => {
  if (to.path === '/login') return true
  let user
  try { user = JSON.parse(localStorage.getItem('userInfo') || 'null') } catch { user = null }
  if (!user || user.role !== 'admin') {
    localStorage.removeItem('userInfo')
    return { path: '/login', query: {redirect: to.fullPath} }
  }
})
export default router
