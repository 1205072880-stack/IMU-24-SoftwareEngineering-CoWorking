# 静态晨曦背景与轻量环境动效

直接使用用户提供的 `封面用图片/校园订餐系统晨曦界面.png`。原图尺寸 **1672×941**，文件 1,874,563 字节。没有重画、重新生成、改变构图或重新压缩。

工程资源位于 `frontend/shared/assets/campus-dawn.png`。原图、工程资源及三端生产构建中的 PNG 均逐字节一致，SHA256 为 `ea836e45c29a0f977720cd21478391fc6c63e655baa897fa1fc580187ba4e1e2`。

## 文件与职责

| 文件 | 修改内容 |
| --- | --- |
| frontend/shared/assets/campus-dawn.png | 原图的字节级副本，交给 Vite 生成带内容指纹的静态资源 |
| frontend/shared/components/CampusLoginScene.vue | 背景图、湖面涟漪和右侧 SVG 流线；尺寸同步与卸载清理 |
| frontend/shared/campus-scene.css | 背景容器分层、辅助技术可读的品牌文字、局部玻璃可读性参数 |
| frontend/student/src/App.vue | 替换旧环境光，保留原登录表单；隐藏与图片重复的左侧介绍 |
| frontend/student/src/styles/auth.css | 删除旧渐变背景、轮廓和介绍卡片的无效样式，保持右侧表单位置与操作状态 |
| frontend/admin/src/views/login/index.vue | 接入共享背景，保持员工验证及跳转函数不变 |
| frontend/merchant/src/views/login/index.vue | 同上，保留商家认证和角色检查 |
| frontend/shared/staff-auth.css | 移除不再显示的左侧介绍样式；表单样式仍保留 |
| frontend/shared/graphite-tokens.css | 移除不再使用的旧环境光周期变量 |
| frontend/shared/components/LiquidAmbientBackground.vue | 已删除，不再叠加旧蓝紫光晕 |
| scripts/verify-campus-login-scene.cjs | 资源、动画、裁剪、坐标对齐、输入与减少动态效果检查；生成截图 |
| scripts/verify-liquid-glass.cjs | 对齐当前图片背景，继续验证玻璃高光、倾斜、焦点保护和帧清理 |
| docs/liquid-glass/README.md | 修正旧说明文字编码并指向当前实现 |

原图已经包含“IMU / 校园订餐系统”，所以没有再叠加另一组品牌大标题。左栏保留布局占位和辅助技术可读的标题，右侧登录框保留原布局、登录/注册切换、验证、错误提示和原生表单事件。三端统一使用同一背景资源，商家与管理员的业务脚本未修改。

## 分层与缩放

根容器为 relative/isolation；共享场景为 absolute，位于表单下方，背景图本身不运动。场景中的图片与两个 SVG 共用一个 1672×941 坐标平面。

ResizeObserver 仅在容器尺寸变化时计算 `scale = max(容器宽/1672, 容器高/941)`，相当于 cover 铺满，保持原比例，左侧对齐并垂直居中。图片、湖面裁剪与流线路径一起缩放，避免特效随着窗口变化漂到建筑或标题上。窄屏会按 cover 正常裁切，原图文件不变形。Observer 在组件卸载时断开。

场景及 SVG 均 `pointer-events:none`、`aria-hidden:true`，不接受鼠标、触控或键盘焦点。背景图之后是水波 SVG、流线 SVG，已有登录内容在最上层。未增加新的 JavaScript 逐帧循环或第三方依赖。

## 湖面涟漪

湖面由一条手工对齐原图的 clipPath 限定，纵向约为原图 y=738–886、横向 x=0–1044。其下边界避开原图前景玻璃丝带，再通过渐变 mask 柔化顶部、底部边界。

三组扁椭圆各包含两条轻描边，周期 **8 / 10 / 11 秒**，负延迟分别 **-2 / -6 / -8 秒**。CSS 只变化 scale 与 opacity：从较小的扁椭圆轻轻扩散并淡出，最大组透明度 0.28，外环进一步降低透明度。水面区域外的天空、建筑和左侧品牌不参与动画。

## 右侧流线

使用三条 SVG path，沿原图右上玻璃边缘、右侧弯曲丝带和下方丝带高光排列，最左端约在原图 x=944，避开左侧文字。

描边采用低透明蓝白/暖白渐变，没有霓虹外发光。pathLength 统一为 1000，stroke-dasharray 为 170 830，stroke-dashoffset 缓慢变化到 -1000，周期 **14 / 18 / 16 秒**，错开初始相位。原图流线保持静态，仅用少量轻描边暗示流动。

`prefers-reduced-motion:reduce` 下水波、流线动画均为 none，附加描边透明度归零，只保留完整静态背景。此前玻璃面板的输入焦点保护、触控禁用倾斜和减少动态效果仍保留。

## 实际验证

已实际执行：

```powershell
npm.cmd --prefix frontend/student run build
npm.cmd --prefix frontend/admin run build
npm.cmd --prefix frontend/merchant run build
node scripts/verify-campus-login-scene.cjs
node scripts/verify-liquid-glass.cjs
node scripts/verify-student-auth.cjs
node scripts/verify-student-web.cjs
```

- 三端生产构建通过。三个 package.json 没有 lint 或类型检查脚本，没有声称执行不存在的检查。
- 原 PNG、工程资源、三端构建资源字节一致；图片在浏览器中正常解码为 1672×941。
- 浏览器 computed style 确认三组水波与三条流线的实际周期。间隔一秒采样后，水波 transform、opacity 及流线 dashoffset 变化。
- 1440、1920、980、390px 检查没有横向溢出，图片与 SVG 层的实际矩形对齐。
- 将动画暂停在两个不同真实相位后截图比较：左侧品牌/天空区域及建筑区域像素差异为零，湖面区域出现变化，确认并非只存在动画代码。
- 减少动态效果时两层停止。装饰层不阻挡中文校验、切换创建账号、显示密码及点击提交。
- 学生真实注册、登录、错误密码反馈、退出通过；axe WCAG A/AA 自动检查通过。玻璃鼠标高光、输入聚焦停止倾斜、卸载后无残留帧的回归通过。
- 完整交易回归通过：真实下单、钱包支付、余额不足保护、重复支付幂等、商家接单、出餐、自取完成、权限拒绝及拒单退款。
- 学生页面无新增脚本或控制台错误，商家/管理员错误账号仍显示原来的认证错误。

结果保存在 `.local/login-scene/report.json`，详细玻璃和业务测试结果保存在原有 `.local/liquid-glass/`、`.local/student-auth/` 和 `.local/student-web-verification/`。

## 实际截图

- [学生端 1440×900](screenshots/student-desktop.png)
- [学生端 1920×1080](screenshots/student-1920.png)
- [学生端 980px](screenshots/student-980.png)
- [管理员入口](screenshots/admin-desktop.png) / [商家入口](screenshots/merchant-desktop.png)
- [湖面相位 A](screenshots/lake-phase-a.png) / [湖面相位 B](screenshots/lake-phase-b.png)
- [完整画面相位 A](screenshots/student-phase-a.png) / [完整画面相位 B](screenshots/student-phase-b.png)

单张静态截图不能展示缓慢流动，建议直接在运行中的登录页观察 8–18 秒。相位截图用于比较实际渲染位置，运行时不会暂停动画。

## 范围与未验证项

未修改后端源码、接口契约、数据库或角色权限；没有修改用户原图。修改前的已有未提交文件已保存至 `.local/dawn-scene-checkpoint-20261015-232244.zip`。已有业务修改继续保留，本轮只本地提交，不推送 GitHub。

验证环境为 Windows Edge/Playwright。未做 Safari、Firefox、真实手机与低端 GPU 的专项性能基准；没有宣称所有硬件均达到固定帧率。当前只增加六个扁椭圆与三条 path，无视频资源、WebGL 或新重量级依赖。保留原 PNG 的画质，资源大小约 1.87MB；后续没有擅自重新压缩。

商家/管理员构建仍有现有 Sass 旧接口与大包体提示，构建成功，本轮未调整框架或拆包。
