<template>
  <div class="layout-container staff-campus">
    <el-container>
      <el-aside width="208px" class="layout-aside">
        <div class="logo-container">
          <div class="logo-icon">
            <el-icon size="24" color="#fff"><Bowl /></el-icon>
          </div>
          <h1 class="logo-text">校园食堂</h1>
        </div>
        
        <el-menu
          :default-active="activeMenu"
          class="side-menu"
          :collapse="false"
          background-color="#1f2937"
          text-color="#9ca3af"
          active-text-color="#ffffff"
          router
        >
          <el-menu-item index="/dashboard"><el-icon><Odometer /></el-icon><span>工作台</span></el-menu-item>
          <el-menu-item index="/order"><el-icon><Tickets /></el-icon><span>订单管理</span></el-menu-item>
          <el-menu-item index="/food"><el-icon><Food /></el-icon><span>菜品管理</span></el-menu-item>
          <el-menu-item index="/sales"><el-icon><TrendCharts /></el-icon><span>销量与备餐</span></el-menu-item>
          <el-menu-item index="/category"><el-icon><Grid /></el-icon><span>分类管理</span></el-menu-item>
          <el-menu-item index="/settings"><el-icon><Setting /></el-icon><span>店铺设置</span></el-menu-item>
          <el-menu-item index="/coupons"><el-icon><Ticket /></el-icon><span>营销管理</span></el-menu-item>
        </el-menu>
      </el-aside>

      <el-container>
        <el-header class="layout-header">
          <div class="header-left">
            <span class="staff-role">商家中心</span>
            <div class="page-title">{{ pageTitle }}</div>
          </div>
          <div class="header-right">
            <div class="user-info">
              <el-avatar :size="32" class="user-avatar">{{ userInfo.name?.[0] || 'A' }}</el-avatar>
              <el-dropdown @command="handleCommand">
                <span class="el-dropdown-link">
                  {{ userInfo.name || '管理员' }}
                  <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                </span>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </div>
        </el-header>
        
        <el-main class="layout-main">
          <router-view v-slot="{ Component }">
            <transition name="fade-transform" mode="out-in">
              <component :is="Component" />
            </transition>
          </router-view>
        </el-main>
      </el-container>
    </el-container>
    <ForumLauncher role="merchant" />
  </div>
</template>

<script setup>
import { computed, defineAsyncComponent, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { logoutApi } from '@/api/login'
import { ElMessage } from 'element-plus'
import orderWebSocket from '@/utils/websocket'
import { getMerchantByEmployeeId } from '@/api/merchant'

const ForumLauncher = defineAsyncComponent(() => import('../../../shared/forum/ForumLauncher.vue'))

const route = useRoute()
const router = useRouter()

const activeMenu = computed(() => route.path)
const pageTitle = computed(() => route.meta.title || '智慧食堂')
const userInfo = JSON.parse(localStorage.getItem('userInfo') || '{}')

// 使用登录接口返回的角色，接口权限由后端校验。
const isAdmin = computed(() => userInfo.role === 'admin')
const isMerchant = computed(() => userInfo.role === 'merchant')

const handleCommand = async (command) => {
  if (command === 'logout') {
    try {
      // 断开WebSocket连接
      orderWebSocket.disconnect()
      
      await logoutApi()
      localStorage.removeItem('userInfo')
      ElMessage.success('已退出登录')
      router.push('/login')
    } catch (error) {
      console.error(error)
    }
  }
}

// 初始化WebSocket连接（仅商家端）
const initWebSocket = async () => {
  if (!isMerchant.value) {
    return // 管理员不需要WebSocket连接
  }
  
  try {
    if (userInfo.id) {
      const res = await getMerchantByEmployeeId(userInfo.id)
      if (res.code === 1 && res.data) {
        const merchantId = res.data.id
        
        // 连接WebSocket
        orderWebSocket.connect(merchantId)
        
        // 监听新订单事件
        orderWebSocket.on('newOrder', (orderData) => {
          console.log('收到新订单:', orderData)
          // 可以在这里刷新订单列表或更新订单计数
        })
      }
    }
  } catch (error) {
    console.error('初始化WebSocket失败:', error)
  }
}

onMounted(() => {
  initWebSocket()
})

onUnmounted(() => {
  orderWebSocket.disconnect()
})
</script>

<style scoped lang="scss">
.layout-container {
  height: 100vh;
  background-color: var(--bg-color);
}

.el-container {
  height: 100%;
}

.layout-aside {
  background-color: #1f2937;
  box-shadow: 2px 0 8px rgba(0,0,0,0.15);
  display: flex;
  flex-direction: column;
  z-index: 10;

  .logo-container {
    height: 64px;
    display: flex;
    align-items: center;
    padding: 0 20px;
    background-color: #111827;
    
    .logo-icon {
      width: 32px;
      height: 32px;
      background: #4f46e5;
      border-radius: 8px;
      display: flex;
      align-items: center;
      justify-content: center;
      margin-right: 12px;
    }

    .logo-text {
      color: #fff;
      font-size: 18px;
      font-weight: 600;
      margin: 0;
    }
  }

  .side-menu {
    border-right: none;
    flex: 1;
    padding-top: 10px;

    .menu-group-title {
      padding: 12px 20px 8px;
      font-size: 12px;
      color: #6b7280;
      font-weight: 600;
      text-transform: uppercase;
      letter-spacing: 0.5px;
    }

    :deep(.el-menu-item) {
      margin: 4px 10px;
      border-radius: 6px;
      height: 46px;
      line-height: 46px;

      &.is-active {
        background-color: #4f46e5;
        font-weight: 500;
      }

      &:hover:not(.is-active) {
        background-color: #374151;
      }
    }
  }
}

.layout-header {
  height: 64px;
  background-color: #fff;
  border-bottom: 1px solid #e5e7eb;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 0 30px;
  box-shadow: 0 1px 2px rgba(0,0,0,0.03);
}

.page-title {
  font-size: 18px;
  font-weight: 600;
  color: #111827;
}

.user-info {
  display: flex;
  align-items: center;
  cursor: pointer;
  padding: 4px 8px;
  border-radius: 20px;
  transition: background 0.2s;

  &:hover {
    background-color: #f3f4f6;
  }

  .user-avatar {
    background-color: #4f46e5;
    margin-right: 8px;
  }

  .el-dropdown-link {
    font-size: 14px;
    color: #374151;
    display: flex;
    align-items: center;
  }
}

.layout-main {
  padding: 24px;
  overflow-y: auto;
}

/* Transitions */
.fade-transform-enter-active,
.fade-transform-leave-active {
  transition: all 0.3s;
}

.fade-transform-enter-from {
  opacity: 0;
  transform: translateX(-20px);
}

.fade-transform-leave-to {
  opacity: 0;
  transform: translateX(20px);
}
</style>
<style src="../../../shared/staff-campus.css"></style>
