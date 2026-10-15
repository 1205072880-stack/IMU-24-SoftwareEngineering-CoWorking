# 石墨深色 UI 试点：学生入口与选餐首页

第一轮完成前端审查、设计系统初稿、学生选餐首页改造和实际运行验证。随后根据入口页反馈，登录和注册页也已统一为石墨深色设计：直接打开学生端即可看到新界面。订单、钱包页面和商家/管理员页面保留当前视觉，后续推广需先确认效果。

## 项目审查

| 项目 | 当前实现 | 本轮判断 |
| --- | --- | --- |
| 学生 Web | Vue 3；Vite 8；原生 HTML 表单；Fetch；单个 App.vue 管理选餐/订单/钱包状态 | 保留现有状态与接口，新增小型视觉组件和独立首页样式 |
| 商家/管理员 Web | Vue 3；Vite 4；Element Plus；Sass；Axios；Vue Router；已有 ECharts | 可继续复用，不迁移 UI 库，不修改这些页面的视觉 |
| 学生入口 | 登录/注册、选餐、订单、钱包 | 已处理登录/注册、选餐首页和清空购物车确认交互 |
| 管理员入口 | 工作台、用户钱包、订单查询、食堂管理 | 路由按后端返回的 role 控制；本轮不变 |
| 商家入口 | 工作台、订单、菜品、分类、店铺设置 | 独立员工 Session；本轮不变 |
| 历史 frontend/user | 微信小程序源码 | 不属于本轮 Web 升级范围 |
| API | 三端通过 /api 代理到本机后端；学生 JWT；员工 Session；商家另有订单 WebSocket | 不变更 API 契约、金额单位、身份验证和订单流转 |

原界面的主要问题：三端 Token 未统一；学生首页导航和表单缺少清晰层级；菜品与购物车密度不均衡；手机端购物车距离餐品操作较远；缺图时没有统一占位；确认操作依赖浏览器默认弹窗；动效、焦点和减少动态效果规则不统一。

现有 Element Plus/Sass/ECharts 保留。学生端没有引入额外生产依赖。现有静态统计页面已在前一轮收起，本次不恢复，也不添加虚假订单数、销量或图表。选餐页没有需要图表表达的任务，真实餐品数量、购物车数量和余额已足够。

## 设计系统初稿

Token 文件：[graphite-tokens.css](../../frontend/shared/graphite-tokens.css)。通过 `.graphite-theme` 显式启用，不改变全站 :root，便于之后逐端推广。

| 用途 | Token / 规则 |
| --- | --- |
| 页面 | `--ui-bg: #171A20` |
| 导航与次级表面 | `--ui-sidebar: #20242C` |
| 购物车 | `--ui-surface: #252B35` |
| 餐品卡片 | `--ui-card: #2C323D`，稳定实色内容表面 |
| 边界 | `--ui-border: #3A4351`，更轻的内容边界使用 #333C49 |
| 强调色 | `--ui-accent: #8EAFF2`；强调按钮配深色文字 #17243F |
| 主/次文字 | #EDF0F5 / #A7B0BF；弱说明 #929EAF |
| 字体 | 系统字体栈，macOS 优先 -apple-system，Windows 使用系统可用字体；不联网加载字体 |
| 文字层级 | 首页标题 28–36px；区域标题 20px；餐品标题 16px；正文 14px；辅助标签 12px；装饰/元信息 10px |
| 间距 | 4 / 8 / 12 / 16 / 20 / 24 / 32px；主区和侧栏使用统一网格 |
| 圆角 | 输入与按钮 9px，内容卡片 14px，导航与浮层 20px；弹窗 22px |
| 材质 | 导航、工具栏、手机购物车栏和确认弹窗使用半透明＋细边框＋局部背景模糊；餐品与正文保持实色 |
| 阴影 | 卡片轻阴影；浮层使用更明显的软阴影和一条内侧高光 |
| 动效 | 基础反馈 160ms，导航/卡片 240ms，首页出现 280ms，弹窗进入 210ms/退出 160ms；只对需要反馈的元素运动 |
| 缓动 | `cubic-bezier(.2,.75,.25,1)`；轻弹性 `cubic-bezier(.2,.9,.3,1.12)` |

不支持 backdrop-filter 时使用先声明的实色背景，不依赖模糊维持可读性。`prefers-reduced-motion: reduce` 下关闭进入/退出动画、卡片悬停位移和流畅滚动；清空确认不等待退出动画。

按钮提供 Hover、Active、禁用与清晰的键盘焦点。表单保留原生键盘行为，选择项明确使用深色调色。手机表单字段 16px、至少 44px 高，避免 iOS 聚焦小字输入时自动放大。卡片悬停只在精确指针设备启用，不给全部卡片添加同时入场或持续动画。

## 试点实现

- 桌面使用玻璃侧栏导航、固定顶部工具栏、餐品网格和独立实色购物车。宽屏增加餐品列数，中等宽度将购物车移到下方。
- 手机导航折叠，展开时聚焦当前入口；Escape 或遮罩可关闭。底部提供购物车入口，点击后聚焦购物车。保留订单和钱包入口。
- 原生 SVG 图标提供统一线宽。缺图使用明确的装饰占位，不用无关图片冒充餐品；图片加载失败也会回退到占位。
- 玻璃确认弹窗使用原生 dialog 的模态语义和焦点约束，初始焦点放在“保留餐品”，Escape 取消并恢复焦点。确认后仍调用原有清空接口。
- 添加跳到主内容的键盘链接、可见焦点、当前导航标识、加载状态及数量反馈。
- 所有餐品、套餐、口味、金额、余额和购物车数量仍来自真实业务数据或其计算结果。

本轮没有修改后端源码、数据库结构、学生请求模块或身份验证逻辑。视觉状态由 `.pilot-mode.graphite-theme` 控制，登录/注册再使用 `.auth-mode` 细分布局；切换到订单/钱包后不会把试点样式扩散过去。登录/注册保留相同的手机号与密码规则，增加中文行内校验、显示/隐藏密码和键盘切换，仍调用原认证接口。

## 运行验证

使用本机 Microsoft Edge 无头浏览器、真实后端和隔离 MySQL 验收库验证。手机测试是浏览器视口模拟，不代表已完成所有手机硬件或 Safari 的兼容性测试。

- 学生生产构建通过。
- 320 / 390 / 768 / 820 / 1024 / 1280 / 1440px 七档宽度没有横向溢出。
- 键盘跳转主区、Enter 加购、搜索空结果、真实购物车更新通过。
- 清空弹窗的初始焦点、Escape 取消、取消保留餐品、确认清空与焦点恢复通过。
- 手机导航展开与关闭、购物车聚焦、切换订单和返回选餐通过。
- 减少动态效果偏好生效；关闭模糊后实色导航仍可读。
- axe-core 的 WCAG 2 A/AA 自动检查：桌面首页、手机首页和确认弹窗均为 0 条违规。自动检查不能代替全部人工无障碍验收。
- 完整业务回归通过：注册登录、选餐、数量增减、下单、余额不足、钱包支付、重复支付、商家 Web 出餐和自取、拒单退款、批量接单。

浏览器结果保存在 `.local/student-pilot/report.json` 与 `.local/student-web-verification/report.json`。测试只使用本机验收数据，账号密码不写入报告或提交。

复跑命令（先启动本机系统，并准备独立答辩演示数据）：

```powershell
npm.cmd --prefix frontend/student run build
npm.cmd install --prefix .local/browser-tests playwright @axe-core/playwright
node scripts/verify-student-pilot.cjs
node scripts/verify-student-web.cjs
node scripts/capture-student-pilot.cjs after
```

## 截图

截图使用相同的真实演示窗口和餐品，浏览器宽度一致；没有更改演示账号余额或替换餐品数据。

| 桌面改造前 | 桌面改造后 |
| --- | --- |
| [完整截图](screenshots/before-desktop.png) | [完整截图](screenshots/after-desktop.png) |

![改造后的桌面选餐首页](screenshots/after-desktop.png)

- [手机改造前完整页面](screenshots/before-mobile.png)
- [手机改造后当前视口](screenshots/after-mobile.png) / [完整页面](screenshots/after-mobile-full.png)
- [玻璃确认弹窗](screenshots/after-dialog.png)
- [原登录页](screenshots/before-auth-desktop.png) / [新登录页](screenshots/after-auth-desktop.png)
- [原注册页](screenshots/before-register-desktop.png) / [新注册页](screenshots/after-register-desktop.png)
- [手机登录/注册入口](screenshots/after-auth-mobile.png)

## 本轮文件与回退

- `frontend/shared/graphite-tokens.css`：可复用主题变量初稿。
- `frontend/student/src/styles/menu-pilot.css`：仅首页启用的布局、材质、动效和响应式规则。
- `frontend/student/src/styles/auth.css`：登录、注册入口的深色布局和响应式规则。
- `frontend/student/src/components/AppIcon.vue`：原生 SVG 图标。
- `frontend/student/src/components/GlassConfirm.vue`：清空购物车确认浮层。
- `frontend/student/src/App.vue`：首页结构、导航状态、可访问性与视觉组件接入。
- `scripts/capture-student-pilot.cjs`、`scripts/verify-student-pilot.cjs`：截图和真实浏览器验收。
- `scripts/capture-student-auth.cjs`、`scripts/verify-student-auth.cjs`：登录/注册截图与中文校验、密码显示、真实认证、无障碍检查。
- `docs/ui-pilot/`：本报告和截图。

修改前的学生 Web 基线提交为 `4d740f6`。本轮 UI 改动单独提交，后续需要回退时可撤销该 UI 提交，不必重置历史或覆盖其他业务修复。未向 GitHub 推送。
