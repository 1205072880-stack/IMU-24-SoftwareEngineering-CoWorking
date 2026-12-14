// 同主机不同端口共享 Cookie。网关只把当前端的会话交给 Tomcat，HTTP 与 WebSocket 共用规则。
export function staffProxy(role) {
  const name = 'CAMPUS_' + role.toUpperCase()
  function forward(out, req) {
    const cookie = (req.headers.cookie || '').split(/;\s*/).find(c => c.startsWith(name + '='))
    out.removeHeader('cookie')
    if (cookie) out.setHeader('cookie', 'JSESSIONID=' + cookie.slice(name.length + 1))
    out.setHeader('X-Campus-Portal', role)
  }
  return proxy => {
    proxy.on('proxyReq', forward)
    proxy.on('proxyReqWs', forward)
    proxy.on('proxyRes', response => {
      const cookies = response.headers['set-cookie']
      if (cookies) response.headers['set-cookie'] = cookies.map(c => c.replace(/^JSESSIONID=/i, name + '='))
    })
  }
}
