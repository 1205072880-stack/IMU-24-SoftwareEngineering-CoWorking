// app.js
App({
  onLaunch() {
    // 展示本地存储能力
    const logs = wx.getStorageSync('logs') || []
    logs.unshift(Date.now())
    wx.setStorageSync('logs', logs)

    this.globalData.userInfo = wx.getStorageSync('userInfo') || null
  },
  globalData: {
    userInfo: null,
    baseUrl: 'http://localhost:8080' // Adjust as needed
  }
})

