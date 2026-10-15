# 学生端 Liquid Glass 重构交付

本轮范围是登录后的选餐、订单和钱包。登录主页的原图、湖面/流线效果、表单和认证继续保留；商家/管理员页面未扩展重写。

## 背景资源与分层

已确认原文件存在：`封面用图片/内蒙古大学校园订餐系统背景_2560x1440.png`，实际尺寸 2560×1440，2,705,737 字节。工程中只有一份新增运行资源：`frontend/student/public/images/imu-campus-bg.png`。

原图、工程副本和生产构建 `dist/images/imu-campus-bg.png` 字节一致，SHA256 为 `286d7ff1e83e5533c570f4801e5c7755d648c4b456cc620def04b84fcf2bc46c`。没有改图、重新压缩、重画校徽或使用外部图床。

根容器启用 `.student-mode.student-shell`，使用 relative/isolation。壁纸是独立 fixed 图层、z-index 0，主体、导航、浮层分别位于更高层。背景通过 `/images/imu-campus-bg.png` 引用，cover、居中、不重复、pointer-events:none。壁纸 opacity=1、filter=none，没有整体暗色遮罩。

学生系统内不挂载登录页的 CampusLoginScene，所以没有湖水涟漪、SVG 流线、环境光、缩放或背景视差。静态照片中已有的水面和曲线只是图片像素。

## 组件与设计系统

复用 `frontend/shared/components/LiquidGlassPanel.vue`。只增加向后兼容的 `tilt` 属性，默认 true，原登录页行为不变。学生专用包装 `StudentGlassPanel.vue` 默认关闭整体倾斜，复用原有 PointerEvent、RAF 平滑高光、输入焦点保护和卸载清理。对业务页面而言，鼠标只改变光照，导航、表单、交易明细不跟随鼠标晃动。

学生样式集中在 `student-glass.css`，所有新增规则以 `.student-mode` 为前提，未覆盖全站 :root 或登录入口。基础间距、字体、动画仍引用原 Graphite Token；学生颜色、分割线和五种材质参数只在学生范围内定义。

| 材质 | 使用位置 | 填充透明度起止 | 模糊 |
| --- | --- | --- | --- |
| shell | 顶部、侧栏 | 0.43 / 0.48 | 22px |
| toolbar | 筛选区 | 0.50 / 0.56 | 16px |
| content | 餐品、订单、明细 | 0.66 / 0.64 | 16px |
| raised | 购物车、订单详情 | 0.77 / 0.73 | 24px |
| balance | 钱包余额 | 0.65 / 0.62 | 20px |

边缘使用独立的 1px 渐变遮罩，内部挖空，不用白色渐变盖住整个内容区。高光仍跟随 --mx/--my；内侧细线、顶部反射和柔和投影区分层次，没有用外发光替代边框。浏览器不支持模糊时使用稳固表面，不支持渐变遮罩时保留细描边。

按钮、原生输入/选择器、键盘焦点、禁用状态和按压反馈统一定义，未为了样式重新封装业务表单。普通内容区不持续运动，卡片仅在精确指针悬停时轻微抬升；页面进入动画结束后不保留透明度动画的 backdrop root，以免子面板的模糊失效。

## 页面结果

- 选餐：浮动顶栏、统一侧栏、紧凑筛选、三列/四列餐品网格。沿用真实照片和价格；缺图时保留明确图标占位，未生成虚假餐品。
- 购物车：宽屏为右侧摘要，空车紧凑；窄窗口使用已有原生 dialog 抽屉，保留备注、数量、金额、焦点约束和关闭反馈。
- 订单：列表与进度详情使用同一套材质，选中边界、取餐状态、订单号与金额分级显示。空列表提供去选餐操作。
- 钱包：余额与明细并排，窄窗口上下排列。收入、支出和结余来自原 API；“本页条数”明确是当前页数据，不冒充总量。
- 支付/取消继续使用原生确认；本轮没有修改确认后的业务处理。清空购物车继续使用已有玻璃确认框。

## 修改文件

| 文件 | 作用 |
| --- | --- |
| frontend/student/public/images/imu-campus-bg.png | 指定原图的运行副本 |
| frontend/shared/components/LiquidGlassPanel.vue | 新增默认开启的 tilt 配置和只读 DOM 引用，原行为兼容 |
| frontend/student/src/components/StudentGlassPanel.vue | 学生材质包装，关闭倾斜、复用动态高光 |
| frontend/student/src/styles/student-glass.css | 五种材质、静态背景、导航、三页内容、控件、响应式、动效和降级 |
| frontend/student/src/App.vue | 统一布局、接入面板；订单/钱包扩展为同一学生主题 |
| scripts/capture-student-shell.cjs | 真实数据的登录/三页截图与 1920px 布局截图 |
| scripts/verify-student-glass.cjs | 壁纸、材质、高光、滚动、登录回归、真实交易及无障碍检查 |
| scripts/verify-student-pilot.cjs | 对齐三页统一导航及截图位置 |
| scripts/verify-student-workspace.cjs | 本轮抽屉/状态检查截图写入新交付目录 |
| scripts/verify-liquid-glass.cjs | 原登录玻璃回归截图写入本轮独立目录 |

现有登录样式、CampusLoginScene、API 请求模块、后端和数据库结构未修改。旧 menu-pilot.css 保留为现有入口及控件基础，新学生规则集中、显式作用于学生范围。

## 实际验证

1. 指定源图、副本和生产资源字节一致。确认背景的 computed style 为 fixed、cover、opacity 1、filter none、animation none、transform none。
2. 登录主页 1440×900 修改前后截图逐字节一致。原登录玻璃高光、焦点保护、真实注册、错误密码、退出和卸载清理回归通过。
3. 四种主要材质的实际透明度参数不同；鼠标从卡片左上移到右下，坐标与径向高光确实变化，rx/ry 始终为 0。
4. 正常模糊与临时关闭模糊的实际截图不同，确认玻璃效果实际参与渲染。进入动画结束后不再持有动画，避免只测到 CSS 声明却看不到背景模糊。
5. 滚动后壁纸仍在 viewport 顶部并覆盖整屏。所有截图使用视口截图，以反映 fixed 背景的实际显示；长页面可滚动查看。
6. 1920、1440、1180、980、390px 无横向溢出。桌面侧栏、较窄购物车抽屉、窄窗口订单/钱包导航及减少动态效果通过。
7. 选餐、订单、钱包的 axe WCAG A/AA 自动检查均无违规。修复了页脚在明亮背景上的对比度和窄窗口导航遮罩层级。
8. 使用新建独立测试学生真实加购、调数量、备注、下单和钱包支付：100 元余额扣除 32 元后为 68 元，两页显示同一真实交易。验收订单通过原取消 API 清理，不操作原有答辩学生余额。
9. 原完整业务回归通过：服务端定价、余额不足、重复支付幂等、商家接单、出餐、自取完成、403 权限保护、拒单退款和批量接单。
10. AST 对比确认 14 个认证/API/购物车/订单/钱包函数体未变：run、login、logout、loadHome、loadMenu、loadCart、add、quantity、checkout、loadOrders、selectOrder、loadWallet、pay、cancel。

实际执行了三端 build（公共组件有兼容扩展）及以下浏览器检查：

```powershell
npm.cmd --prefix frontend/student run build
npm.cmd --prefix frontend/admin run build
npm.cmd --prefix frontend/merchant run build
node scripts/verify-student-glass.cjs
node scripts/verify-student-workspace.cjs
node scripts/verify-student-pilot.cjs
node scripts/verify-student-auth.cjs
node scripts/verify-liquid-glass.cjs
node scripts/verify-student-web.cjs
node scripts/capture-student-shell.cjs after
```

这些项目没有配置 lint 或类型检查脚本，没有声称执行不存在的检查。详细结果位于 `.local/student-glass/report.json` 及原有认证、交易验收目录。未新增生产依赖。

## 截图

- [1920px 选餐](screenshots/after-menu-1920.png) / [1440px 选餐](screenshots/after-menu.png)
- [真实已支付订单](screenshots/orders-paid.png) / [真实钱包明细](screenshots/wallet-real-transactions.png)
- [真实购物车](screenshots/cart.png) / [980px 购物车抽屉](screenshots/v2-cart-drawer-980.png)
- [空订单](screenshots/after-orders.png) / [原有答辩钱包数据](screenshots/after-wallet.png)
- [滚动后的背景](screenshots/menu-scrolled.png) / [鼠标左上](screenshots/pointer-left.png) / [鼠标右下](screenshots/pointer-right.png)
- [登录基线](screenshots/before-login.png) / [登录回归](screenshots/login-regression.png)

前后照片使用真实演示账号或独立验收账号，没有用假业务数据填页面。

## 回退与限制

修改前 HEAD 为 `39d7762`，现有未提交文件保存至 `.local/student-glass-checkpoint-20261016-000526.zip`。已逐字节检查原有业务修改和用户原图仍保留。本轮只本地提交，不向 GitHub 推送。

本轮实际浏览器为 Windows Edge/Playwright。没有进行 Safari、Firefox、真实手机及低端 GPU 的完整性能基准，也不把自动检查当作全部人工无障碍验收。商家/管理员构建仍有原有 Sass legacy API 和大包体提示，构建成功，本轮不扩展拆包或迁移框架。
