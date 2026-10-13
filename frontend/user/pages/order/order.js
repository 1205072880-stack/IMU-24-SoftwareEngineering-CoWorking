// pages/order/order.js
const request = require('../../utils/request')
const { DEFAULT_IMAGES, getOrderStatusText } = require('../../utils/config')
const { formatPrice, formatTime, getImageUrl, showLoading, hideLoading, showError, checkLogin, navigateToLogin } = require('../../utils/util')

Page({
  data: {
    currentTab: 0,
    orders: [],
    defaultOrderImg: DEFAULT_IMAGES.order,
    statusFilter: '', // 状态过滤：'', 1, 2/3/4(进行中), 5(已完成)
    page: 1,
    pageSize: 10,
    hasMore: true,
    isLoading: false
  },

  // 定时刷新定时器
  refreshTimer: null,

  onShow() {
    if (!checkLogin()) {
      navigateToLogin()
      return
    }
    // 刷新第一页
    this.resetAndLoad()
    // 启动定时刷新（每10秒刷新一次）
    this.startAutoRefresh()
  },

  onHide() {
    // 页面隐藏时停止定时刷新
    this.stopAutoRefresh()
  },

  onUnload() {
    // 页面卸载时停止定时刷新
    this.stopAutoRefresh()
  },

  /**
   * 启动自动刷新
   */
  startAutoRefresh() {
    this.stopAutoRefresh() // 先清除之前的定时器
    this.refreshTimer = setInterval(() => {
      // 静默刷新（不显示加载提示）
      this.silentRefresh()
    }, 10000) // 每10秒刷新一次
  },

  /**
   * 停止自动刷新
   */
  stopAutoRefresh() {
    if (this.refreshTimer) {
      clearInterval(this.refreshTimer)
      this.refreshTimer = null
    }
  },

  /**
   * 静默刷新（不显示loading）
   */
  async silentRefresh() {
    if (this.data.isLoading) return
    
    try {
      const requestData = {
        page: 1,
        pageSize: this.data.page * this.data.pageSize // 加载当前已显示的所有数据
      }
      
      if (this.data.statusFilter && this.data.statusFilter > 0) {
        requestData.status = this.data.statusFilter
      }
      
      const result = await request({
        url: '/order/userPage',
        method: 'GET',
        data: requestData
      })

      if (result && result.records) {
        const sourceRecords = this.filterRecordsByTab(result.records)
        // 【关键修复】使用与 loadOrders 完全相同的格式化逻辑
        const formattedOrders = sourceRecords.map(order => {
          // 获取第一个菜品信息
          const firstDish = order.orderDetails && order.orderDetails.length > 0 
            ? order.orderDetails[0] 
            : null
          
          const statusText = getOrderStatusText(order.status)
          
          // 格式化菜品名称显示
          let dishNameText = '订单商品'
          if (firstDish) {
            if (order.orderDetails.length > 1) {
              dishNameText = `${firstDish.name} 等${order.orderDetails.length}件商品`
            } else {
              dishNameText = firstDish.name
            }
          }
          
          return {
            id: order.id || order.number,
            orderNumber: order.number || '',
            merchantId: order.merchantId || null,
            shopName: order.merchantName || order.canteenName || '商家',
            status: order.status,
            statusText: statusText,
            firstDishName: dishNameText,
            count: order.sumNum || 1,
            pickupCode: this.buildPickupCode(order),
            amount: formatPrice(order.amount),
            orderTime: formatTime(order.orderTime),
            image: firstDish ? getImageUrl(firstDish.image, DEFAULT_IMAGES.order) : DEFAULT_IMAGES.order
          }
        })

        this.setData({
          orders: formattedOrders
        })
      }
    } catch (error) {
      console.error('静默刷新失败:', error)
      // 静默失败，不提示用户
    }
  },

  // 下拉刷新
  onPullDownRefresh() {
    this.resetAndLoad()
  },

  // 上拉加载更多
  onReachBottom() {
    if (this.data.hasMore && !this.data.isLoading) {
      this.loadOrders()
    }
  },

  /**
   * 重置并加载第一页
   */
  async resetAndLoad() {
    this.setData({
      page: 1,
      orders: [],
      hasMore: true
    })
    await this.loadOrders()
    wx.stopPullDownRefresh()
  },

  /**
   * 切换标签页
   */
  switchTab(e) {
    const index = parseInt(e.currentTarget.dataset.index)
    let statusFilter = 0
    
    if (this.data.currentTab === index) return

    switch(index) {
      case 0: statusFilter = 0; break       // 全部（0表示不筛选）
      case 1: statusFilter = 1; break       // 待付款
      case 2: statusFilter = 'in_progress'; break // 进行中（待接单/制作中/待取餐）
      case 4: statusFilter = 5; break       // 已完成
    }
    
    this.setData({
      currentTab: index,
      statusFilter: statusFilter
    })
    this.resetAndLoad()
  },

  /**
   * 加载订单列表 - 对接后端API
   */
  async loadOrders() {
    if (this.data.isLoading || !this.data.hasMore) return

    this.setData({ isLoading: true })
    showLoading('加载中...')
    
    try {
      const requestData = {
        page: this.data.page,
        pageSize: this.data.pageSize
      }
      
      if (this.data.statusFilter && this.data.statusFilter > 0) {
        requestData.status = this.data.statusFilter
      }
      
      const result = await request({
        url: '/order/userPage',
        method: 'GET',
        data: requestData
      })
      
      hideLoading()
      
      if (result && result.records && result.records.length > 0) {
        const sourceRecords = this.filterRecordsByTab(result.records)
        const newOrders = sourceRecords.map(order => {
          // 获取第一个菜品信息
          const firstDish = order.orderDetails && order.orderDetails.length > 0 
            ? order.orderDetails[0] 
            : null
          
          const statusText = getOrderStatusText(order.status)
          
          // 格式化菜品名称显示
          let dishNameText = '订单商品'
          if (firstDish) {
            if (order.orderDetails.length > 1) {
              dishNameText = `${firstDish.name} 等${order.orderDetails.length}件商品`
            } else {
              dishNameText = firstDish.name
            }
          }
          
          return {
            id: order.id || order.number,
            orderNumber: order.number || '',
            merchantId: order.merchantId || null,
            shopName: order.merchantName || order.canteenName || '商家',
            status: order.status,
            statusText: statusText,
            firstDishName: dishNameText,
            count: order.sumNum || 1,
            pickupCode: this.buildPickupCode(order),
            amount: formatPrice(order.amount),
            orderTime: formatTime(order.orderTime),
            image: firstDish ? getImageUrl(firstDish.image, DEFAULT_IMAGES.order) : DEFAULT_IMAGES.order
          }
        })
        
        this.setData({
          orders: [...this.data.orders, ...newOrders],
          page: this.data.page + 1,
          isLoading: false,
          hasMore: result.records.length === this.data.pageSize
        })
      } else {
        this.setData({
          isLoading: false,
          hasMore: false
        })
      }
    } catch (error) {
      hideLoading()
      console.error('加载订单失败:', error)
      this.setData({ isLoading: false })
      showError((error && error.msg) || '订单加载失败，请稍后重试')
    }
  },

  /**
   * 去支付
   */
  goPay(e) {
    const orderId = e.currentTarget.dataset.id
    // 跳转到支付页面
    wx.navigateTo({
      url: `/pages/payment/payment?orderId=${orderId}`
    })
  },

  /**
   * 查看订单详情
   */
  viewOrderDetail(e) {
    const orderId = e.currentTarget.dataset.id
    wx.navigateTo({ 
      url: `/pages/order/detail?id=${orderId}` 
    })
  },

  goToIndex() {
    wx.switchTab({ url: '/pages/index/index' })
  },

  contactShop(e) {
    const { merchantId, merchantName, orderId, orderNumber } = e.currentTarget.dataset
    if (!merchantId) {
      showError('商家信息缺失，暂时无法联系')
      return
    }

    const encodedMerchantName = encodeURIComponent(merchantName || '商家')
    const encodedOrderNo = encodeURIComponent(orderNumber || orderId || '')
    wx.navigateTo({
      url: `/pages/chat/chat?merchantId=${merchantId}&merchantName=${encodedMerchantName}&orderId=${orderId || ''}&orderNumber=${encodedOrderNo}`
    })
  },

  filterRecordsByTab(records = []) {
    if (this.data.statusFilter === 'in_progress') {
      return records.filter(order => [2, 3, 4].includes(order.status))
    }
    return records
  },

  buildPickupCode(order) {
    if (!order) return '--'
    if (order.pickupCode) return String(order.pickupCode)
    const source = String(order.number || order.id || '')
    if (!source) return '--'
    const tail = source.slice(-4).padStart(4, '0')
    return `A-${tail}`
  }
})

