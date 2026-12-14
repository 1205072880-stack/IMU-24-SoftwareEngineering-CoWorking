import { createRouter, createWebHistory } from 'vue-router'
import Layout from '@/layout/index.vue'
const router = createRouter({history: createWebHistory(), routes: [{ path: '/login', component: () => import('@/views/login/index.vue') },
{ path: '/', component: Layout, redirect: '/dashboard', children: [{ path: 'dashboard', component: () => import('@/views/workbench/index.vue'), meta: {title: '工作台'} },
{ path: 'sales', component: () => import('@/views/statistics/MealSales.vue'), meta: { title: '销量与备餐' } },
{ path: 'order', component: () => import('@/views/order/index.vue'), meta: { title: '订单管理' } },
{ path: 'food', component: () => import('@/views/food/index.vue'), meta: { title: '菜品管理' } },
{ path: 'category', component: () => import('@/views/category/index.vue'), meta: { title: '分类管理' } },
{ path: 'settings', component: () => import('@/views/merchant-settings/index.vue'), meta: { title: '店铺设置' } },
{ path: 'coupons', component: () => import('@/views/coupons/index.vue'), meta: { title: '营销管理' } }] },
{ path: '/:pathMatch(.*)*', redirect: '/dashboard' }]})
router.beforeEach((to) => {
  if (to.path === '/login') return true
  let user
  try { user = JSON.parse(localStorage.getItem('userInfo') || 'null') } catch { user = null }
  if (!user || user.role !== 'merchant') {
    localStorage.removeItem('userInfo')
    return { path: '/login', query: {redirect: to.fullPath} }
  }
})
export default router
