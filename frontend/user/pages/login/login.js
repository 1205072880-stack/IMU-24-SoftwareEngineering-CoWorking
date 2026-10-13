const request = require('../../utils/request')

Page({
  data: {
    mode: 'login',
    phone: '',
    password: '',
    confirmPassword: '',
    submitting: false
  },

  onPhoneInput(e) {
    this.setData({ phone: String(e.detail.value || '').trim() })
  },

  onPasswordInput(e) {
    this.setData({ password: e.detail.value || '' })
  },

  onConfirmPasswordInput(e) {
    this.setData({ confirmPassword: e.detail.value || '' })
  },

  switchMode() {
    this.setData({
      mode: this.data.mode === 'login' ? 'register' : 'login',
      password: '',
      confirmPassword: ''
    })
  },

  validate() {
    const { mode, phone, password, confirmPassword } = this.data
    if (!/^1\d{10}$/.test(phone)) return '请输入正确的11位手机号'
    if (password.length < 8 || password.length > 128) return '密码长度必须为8至128位'
    if (mode === 'register' && password !== confirmPassword) return '两次输入的密码不一致'
    return ''
  },

  async submit() {
    if (this.data.submitting) return

    const error = this.validate()
    if (error) {
      wx.showToast({ title: error, icon: 'none' })
      return
    }

    const isRegister = this.data.mode === 'register'
    this.setData({ submitting: true })
    wx.showLoading({ title: isRegister ? '注册中...' : '登录中...', mask: true })

    try {
      const result = await request({
        url: isRegister ? '/userAuth/register' : '/userAuth/login',
        method: 'POST',
        data: {
          phone: this.data.phone,
          password: this.data.password
        },
        silent: true
      })

      const user = result && result.user
      const token = result && result.token
      if (!user || !token) throw new Error('登录响应缺少用户或令牌')

      wx.setStorageSync('userInfo', user)
      wx.setStorageSync('token', token)
      wx.setStorageSync('phone', user.phone || this.data.phone)
      getApp().globalData.userInfo = user

      wx.showToast({
        title: isRegister ? '注册成功' : '登录成功',
        icon: 'success'
      })
      setTimeout(() => wx.switchTab({ url: '/pages/index/index' }), 800)
    } catch (err) {
      const message = (err && err.msg) || (err && err.message) || (isRegister ? '注册失败' : '登录失败')
      wx.showToast({ title: message, icon: 'none' })
    } finally {
      wx.hideLoading()
      this.setData({ submitting: false })
    }
  }
})
