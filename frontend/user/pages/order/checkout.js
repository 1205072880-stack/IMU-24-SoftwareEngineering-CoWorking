const request = require('../../utils/request')
const { showError, showSuccess, showLoading, hideLoading } = require('../../utils/util')

Page({
  data: {
    orderItems: [],
    dishAmount: '0.00',
    totalAmount: '0.00',
    remark: '',
    canteenName: '',
    selectedCoupon: null,
    availableCoupons: [],
    couponDiscount: 0,
    submitting: false
  },

  onLoad() {
    const orderData = wx.getStorageSync('orderData')
    if (!orderData || !orderData.items || orderData.items.length === 0) {
      showError('购物车为空')
      setTimeout(() => wx.navigateBack(), 1500)
      return
    }

    this.setData({
      orderItems: orderData.items,
      dishAmount: orderData.total,
      totalAmount: orderData.total,
      canteenName: orderData.canteenName || '食堂档口'
    })
    this.loadAvailableCoupons()
  },

  async loadAvailableCoupons() {
    try {
      const res = await request({
        url: '/coupon/my',
        method: 'GET',
        data: { status: 0 },
        silent: true
      })

      const dishAmountInCents = Math.round(Number(this.data.dishAmount) * 100)
      const availableCoupons = Array.isArray(res)
        ? res.filter(coupon => dishAmountInCents >= Number(coupon.minAmount || 0))
        : []
      this.setData({ availableCoupons })
    } catch (error) {
      console.warn('优惠券暂不可用，将按原价提交订单', error)
      this.setData({ availableCoupons: [] })
    }
  },

  selectCoupon() {
    const coupons = this.data.availableCoupons
    if (coupons.length === 0) {
      showError('暂无可用优惠券')
      return
    }

    const itemList = coupons.map(coupon => {
      const amount = (Number(coupon.amount || 0) / 100).toFixed(2)
      const minAmount = (Number(coupon.minAmount || 0) / 100).toFixed(2)
      return `${coupon.couponName || '优惠券'} - 满${minAmount}减${amount}`
    })
    itemList.push('不使用优惠券')

    wx.showActionSheet({
      itemList,
      success: ({ tapIndex }) => {
        if (tapIndex === coupons.length) {
          this.setData({ selectedCoupon: null, couponDiscount: 0 }, () => this.calculateTotal())
          return
        }
        const coupon = coupons[tapIndex]
        this.setData({
          selectedCoupon: coupon,
          couponDiscount: Number(coupon.amount || 0) / 100
        }, () => this.calculateTotal())
      }
    })
  },

  calculateTotal() {
    const dishAmount = Number(this.data.dishAmount) || 0
    const discount = Number(this.data.couponDiscount) || 0
    this.setData({ totalAmount: Math.max(dishAmount - discount, 0).toFixed(2) })
  },

  onRemarkInput(e) {
    this.setData({ remark: e.detail.value })
  },

  async submitOrder() {
    if (this.data.submitting) return
    if (!this.data.orderItems.length) {
      showError('购物车为空')
      return
    }

    this.setData({ submitting: true })
    showLoading('提交中...')
    try {
      await request({
        url: '/order/submit',
        method: 'POST',
        data: {
          remark: this.data.remark,
          userCouponId: this.data.selectedCoupon ? this.data.selectedCoupon.id : null
        }
      })

      wx.removeStorageSync('orderData')
      showSuccess('下单成功，请完成支付')
      setTimeout(() => wx.switchTab({ url: '/pages/order/order' }), 1000)
    } catch (error) {
      console.error('提交订单失败:', error)
      showError((error && error.msg) || '下单失败，请重试')
    } finally {
      hideLoading()
      this.setData({ submitting: false })
    }
  }
})
