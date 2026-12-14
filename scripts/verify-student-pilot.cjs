const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const AxeBuilder =
  require("../.local/browser-tests/node_modules/@axe-core/playwright").default;
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const root = path.resolve(__dirname, "..");
const output = path.join(root, ".local/student-pilot");
fs.mkdirSync(output, { recursive: true });
const results = [];
function pass(test) {
  results.push({ test, passed: true });
  console.log("PASS " + test);
}
async function noOverflow(page, width) {
  assert.equal(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
    true,
    "Horizontal overflow at " + width,
  );
}
async function main() {
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 1000 },
  });
  const page = await context.newPage(),
    errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  const axeReports = [];
  try {
    await page.goto("http://127.0.0.1:3002");
    await page
      .getByRole("button", { name: "没有账号？注册", exact: true })
      .click();
    await page
      .getByLabel(/^手机号/)
      .fill("193" + Date.now().toString().slice(-8));
    await page
      .getByLabel("密码", { exact: true })
      .fill("Pilot-ui-" + Date.now() + "!");
    await page.locator("#student-number").fill("08"+Date.now().toString().slice(-8));
    await page.getByRole("button", { name: "注册并登录", exact: true }).click();
    const demo = JSON.parse(
      fs.readFileSync(path.join(root, ".local/defense-demo.json"), "utf8"),
    );
    await page.getByLabel("食堂", { exact: true }).selectOption(demo.canteenId);
    await page
      .getByLabel("窗口", { exact: true })
      .selectOption(demo.shops[0].id);
    const add = page.getByRole("button", {
      name: "加入购物车：答辩·宫保鸡丁饭",
      exact: true,
    });
    await add.waitFor();
    for (const width of [1440, 1280, 1024, 820, 768, 390, 320]) {
      await page.setViewportSize({ width, height: 1000 });
      await page.waitForTimeout(100);
      await noOverflow(page, width);
    }
    pass("320–1440px 七档视口无横向溢出，桌面/平板/手机布局正常");
    await page.setViewportSize({ width: 1440, height: 1000 });
    await page.locator(".skip-link").focus();
    await page.keyboard.press("Enter");
    assert.equal(
      await page.evaluate(() => document.activeElement.id),
      "student-menu",
    );
    await add.focus();
    await page.keyboard.press("Enter");
    await page.getByRole("button", { name: "提交订单", exact: true }).waitFor();
    await page.waitForFunction(
      () => document.querySelector(".cart-count")?.textContent === "1",
    );
    pass("跳转主内容链接、键盘加入餐品与真实购物车更新正常");
    const clear = page.getByRole("button", { name: "清空", exact: true });
    await clear.click();
    const dialog = page.getByRole("dialog", {
      name: "清空这一餐？",
      exact: true,
    });
    await dialog.waitFor();
    assert.equal(
      await page.evaluate(() => document.activeElement.textContent.trim()),
      "保留餐品",
    );
    await page.screenshot({
      path: path.join(root, "docs/student-glass/screenshots/after-dialog.png"),
    });
    const modalAxe = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa"])
      .analyze();
    axeReports.push({ screen: "dialog", violations: modalAxe.violations });
    assert.equal(
      modalAxe.violations.length,
      0,
      JSON.stringify(
        modalAxe.violations.map((v) => ({
          id: v.id,
          nodes: v.nodes.map((n) => n.target),
        })),
      ),
    );
    await page.keyboard.press("Escape");
    await dialog.waitFor({ state: "hidden" });
    assert.equal(
      await clear.evaluate((e) => e === document.activeElement),
      true,
    );
    assert.equal(await page.locator(".cart-count").textContent(), "1");
    await clear.click();
    await dialog
      .getByRole("button", { name: "清空购物车", exact: true })
      .click();
    await dialog.waitFor({ state: "hidden" });
    await page.waitForFunction(
      () => document.querySelector(".cart-count")?.textContent === "0",
    );
    pass("玻璃确认弹窗焦点、Escape取消、确认清空真实购物车正常");
    await page.getByPlaceholder("在当前窗口搜索").fill("不存在的餐品");
    await page
      .getByRole("heading", { name: "没有找到这道餐品", exact: true })
      .waitFor();
    await page.getByPlaceholder("在当前窗口搜索").fill("");
    await add.waitFor();
    const desktopAxe = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa"])
      .analyze();
    axeReports.push({ screen: "desktop", violations: desktopAxe.violations });
    assert.equal(
      desktopAxe.violations.length,
      0,
      JSON.stringify(
        desktopAxe.violations.map((v) => ({
          id: v.id,
          nodes: v.nodes.map((n) => n.target),
        })),
      ),
    );
    pass("搜索空结果反馈正确，桌面 WCAG A/AA 自动检查无违规");
    await page.setViewportSize({ width: 390, height: 844 });
    await page.getByRole("button", { name: "展开导航", exact: true }).click();
    const navigation = page.getByRole("navigation", { name: "学生功能" });
    await navigation.waitFor();
    assert.equal(
      await navigation
        .getByRole("button", { name: "选餐", exact: true })
        .evaluate((e) => e === document.activeElement),
      true,
    );
    await page.keyboard.press("Escape");
    await navigation.waitFor({ state: "hidden" });
    assert.equal(
      await page
        .getByRole("button", { name: "展开导航", exact: true })
        .evaluate((e) => e === document.activeElement),
      true,
    );
    await page.getByRole("button", { name: /^购物车 0 份/ }).click();
    assert.equal(
      await page
        .locator("#student-basket")
        .evaluate((e) => e === document.activeElement),
      true,
    );
    await page.keyboard.press("Escape");
    await page
      .getByRole("dialog", { name: "购物车面板", exact: true })
      .waitFor({ state: "hidden" });
    await page.getByRole("button", { name: "展开导航", exact: true }).click();
    await page.getByRole("button", { name: "我的订单", exact: true }).click();
    await page
      .getByRole("heading", { name: "我的订单", exact: true })
      .waitFor();
    assert.equal(await page.locator(".student-mode").count(), 1);
    await page.getByRole("button", { name: "展开导航", exact: true }).click();
    await page.getByRole("button", { name: "选餐", exact: true }).click();
    await page.locator(".pilot-mode").waitFor();
    pass("手机导航可展开/Escape关闭，购物车快捷入口可聚焦，订单导航保持原功能");
    await page.emulateMedia({ reducedMotion: "reduce" });
    assert.equal(
      await page
        .locator(".menu-main")
        .evaluate((e) => getComputedStyle(e).animationName),
      "none",
    );
    const mobileAxe = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa"])
      .analyze();
    axeReports.push({ screen: "mobile", violations: mobileAxe.violations });
    assert.equal(
      mobileAxe.violations.length,
      0,
      JSON.stringify(
        mobileAxe.violations.map((v) => ({
          id: v.id,
          nodes: v.nodes.map((n) => n.target),
        })),
      ),
    );
    pass("减少动态效果偏好生效，手机 WCAG A/AA 自动检查无违规");
    await page.setViewportSize({ width: 1440, height: 1000 });
    await page.addStyleTag({
      content:
        ".pilot-mode .tabs,.pilot-mode .topbar{backdrop-filter:none!important;-webkit-backdrop-filter:none!important;background:#222730!important}",
    });
    await add.waitFor();
    await noOverflow(page, 1440);
    pass("关闭背景模糊后，实色导航仍清晰且布局正常");
    assert.equal(errors.length, 0, errors.join("\n"));
    fs.writeFileSync(
      path.join(output, "report.json"),
      JSON.stringify(
        {
          verifiedAt: new Date().toISOString(),
          results,
          axeReports,
          scriptErrors: errors,
        },
        null,
        2,
      ),
    );
  } catch (e) {
    await page
      .screenshot({ path: path.join(output, "failure.png"), fullPage: true })
      .catch(() => {});
    fs.writeFileSync(
      path.join(output, "failure.json"),
      JSON.stringify({ error: e.message, results, axeReports }, null, 2),
    );
    throw e;
  } finally {
    await browser.close();
  }
}
main().catch((e) => {
  console.error(e.message);
  process.exitCode = 1;
});
