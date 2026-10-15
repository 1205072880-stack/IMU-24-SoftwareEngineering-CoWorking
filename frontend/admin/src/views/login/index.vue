<template>
  <div class="login-container staff-auth graphite-theme campus-scene-host">
    <CampusLoginScene />
    <div class="login-content">
      <div class="login-left">
        <div class="brand-intro scene-accessible">
          <img src="@/assets/logo-white.svg" class="brand-logo" alt="Logo" v-if="false" />
          <h1>智慧食堂</h1>
          <p class="subtitle">Smart Campus Dining System</p>
          <ul class="features">
            <li><el-icon><DataAnalysis /></el-icon> 数据可视化看板</li>
            <li><el-icon><Food /></el-icon> 菜品智能管理</li>
            <li><el-icon><List /></el-icon> 订单实时监控</li>
          </ul>
        </div>
      </div>
      <div class="login-right">
        <LiquidGlassPanel class="login-form-box">
          <h2>欢迎回来</h2>
          <p class="form-subtitle">请登录您的账户</p>
          
          <el-form ref="loginFormRef" :model="loginForm" :rules="loginRules" size="large">
            <el-form-item prop="username">
              <el-input 
                v-model="loginForm.username" 
                placeholder="请输入账号" 
                prefix-icon="User"
              />
            </el-form-item>
            <el-form-item prop="password">
              <el-input 
                v-model="loginForm.password" 
                type="password" 
                placeholder="请输入密码" 
                prefix-icon="Lock"
                show-password
                @keyup.enter="handleLogin"
              />
            </el-form-item>
            <el-form-item>
              <el-button 
                type="primary" 
                :loading="loading" 
                class="login-btn"
                @click="handleLogin"
              >
                登 录
              </el-button>
            </el-form-item>
          </el-form>

          <div class="quick-login">
            <div class="divider">
              <span>快速登录 (演示用)</span>
            </div>
            <div class="account-tags">
              <el-tag 
                v-for="(account, index) in quickAccounts" 
                :key="index"
                effect="plain"
                class="account-tag"
                @click="fillAccount(account)"
              >
                {{ account.label }}
              </el-tag>
            </div>
          </div>

          <div class="merchant-link" style="margin-top: 20px; text-align: center;">
            <el-divider />
            <p><a @click="router.push('/merchant-login')" style="color: #409eff; text-decoration: none;">商家登录入口 →</a></p>
          </div>
        </LiquidGlassPanel>
      </div>
    </div>
  </div>
</template>

<script setup>
import LiquidGlassPanel from '../../../../shared/components/LiquidGlassPanel.vue'
import CampusLoginScene from '../../../../shared/components/CampusLoginScene.vue'
import '../../../../shared/graphite-tokens.css'
import '../../../../shared/staff-auth.css'
import '../../../../shared/campus-scene.css'
import { ref, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { loginApi } from '@/api/login'

const router = useRouter()
const loginFormRef = ref(null)
const loading = ref(false)

const loginForm = reactive({
  username: '',
  password: ''
})

const loginRules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const quickAccounts = [
  { label: '超级管理员', u: 'admin', p: '123456' },
  { label: '商家', u: 'manager', p: '123456' },
  { label: '员工', u: 'staff', p: '123456' }
]

const fillAccount = (account) => {
  loginForm.username = account.u
  loginForm.password = account.p
  ElMessage.success(`已填入${account.label}账号`)
}

const handleLogin = async () => {
  if (!loginFormRef.value) return
  
  await loginFormRef.value.validate(async (valid) => {
    if (valid) {
      loading.value = true
      try {
        const res = await loginApi(loginForm)
        if (res.code === 1) {
          ElMessage.success('登录成功')
          localStorage.setItem('userInfo', JSON.stringify(res.data))
          router.push('/')
        } else {
          ElMessage.error(res.msg || '登录失败')
        }
      } catch (error) {
        console.error(error)
      } finally {
        loading.value = false
      }
    }
  })
}
</script>
