import axios from 'axios'
import { ElMessage } from 'element-plus'

const service = axios.create({
  baseURL: '/api', // Vite proxy will handle this
  timeout: 10000
})

let redirecting = false
function requireLogin(error) {
  error.authExpired = true
  localStorage.removeItem('userInfo')
  if (!redirecting && window.location.pathname !== '/login') {
    redirecting = true
    const returnTo = window.location.pathname + window.location.search + window.location.hash
    window.location.replace('/login?redirect=' + encodeURIComponent(returnTo))
  }
  return Promise.reject(error)
}

// Request Interceptor
service.interceptors.request.use(
  config => {
    const userInfo = localStorage.getItem('userInfo')
    // if (userInfo) {
    //   config.headers['Authorization'] = ...
    // }
    return config
  },
  error => {
    return Promise.reject(error)
  }
)

// Response Interceptor
service.interceptors.response.use(
  response => {
    const res = response.data
    // Assuming backend returns code 0 or 1. 
    // Backend: code 1 is success, 0 is error
    if (res.code === 0 && res.msg === 'NOTLOGIN') {
      return requireLogin(new Error('登录已失效，请重新登录'))
    }
    return res
  },
  error => {
    if (error.response?.status === 401) {
      error.message = '登录已失效，请重新登录'
      return requireLogin(error)
    }
    let { message } = error;
    if (message == "Network Error") {
      message = "后端接口连接异常";
    }
    else if (message.includes("timeout")) {
      message = "系统接口请求超时";
    }
    else if (message.includes("Request failed with status code")) {
      message = error.response?.data?.msg || '请求失败，请稍后重试';
    }
    error.message = message
    ElMessage({
      message: message,
      type: 'error',
      duration: 5 * 1000
    })
    return Promise.reject(error)
  }
)

export default service

