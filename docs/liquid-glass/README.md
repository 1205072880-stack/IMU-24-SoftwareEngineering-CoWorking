# 动态 Liquid Glass 组件

共享组件位于 [LiquidGlassPanel.vue](../../frontend/shared/components/LiquidGlassPanel.vue)。背景已按用户要求换为原有晨曦图片，最新文件清单、动画机制、截图与测试结果见 [静态晨曦背景及轻量动效](../login-scene/README.md)。本文件同时修正此前说明文档的文字编码。

玻璃组件保留以下能力：

- 两层透明渐变，blur(28px) saturate(150%)，冷白描边与三层阴影；不支持背景模糊时使用实色降级。
- PointerEvent 归一化坐标，经单个 requestAnimationFrame 循环平滑更新 --mx、--my、--rx、--ry，高光随指针移动，倾斜上限 1.5°。
- 输入框聚焦后立即停止倾斜；触控与减少动态效果不启用鼠标倾斜；离开后恢复中心。
- 动画到达目标即停止帧循环，卸载取消帧与监听，减少动态效果同时复位 JS 和 CSS 状态。

组件默认渲染 div，登录页使用 `as="form"`，原生属性、ARIA 与 submit 事件落到同一个根元素，不改变业务提交逻辑。学生、商家、管理员入口共用此组件。

`scripts/verify-liquid-glass.cjs` 已对齐当前背景，实际验证鼠标高光、倾斜上限、焦点保护、触控、减少动态效果、真实注册及卸载清理。结果位于 `.local/liquid-glass/report.json`。此前静态环境光截图保留在本目录的 screenshots 中；当前晨曦界面截图位于 ../login-scene/screenshots。

原 `LiquidAmbientBackground.vue` 及其周期变量已删除；当前背景只有用户原图和两组轻量环境动效，没有旧蓝紫光晕。
