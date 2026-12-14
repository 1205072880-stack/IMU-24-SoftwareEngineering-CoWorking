// 桌面专项：真实菜单与购物车；仅故障/空数据展示使用浏览器拦截，不修改数据库。
const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const AxeBuilder =
  require("../.local/browser-tests/node_modules/@axe-core/playwright").default;
const fs = require("node:fs"),
  path = require("node:path"),
  assert = require("node:assert/strict");
const root = path.resolve(__dirname, ".."),
  output = path.join(root, "docs/student-glass/screenshots");
const demo = JSON.parse(
  fs.readFileSync(path.join(root, ".local/defense-demo.json"), "utf8"),
);
const results = [];
function pass(test) {
  results.push({ test, passed: true });
  console.log("PASS " + test);
}
async function main() {
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 1000 },
  });
  const page = await context.newPage(),
    errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  try {
    await page.goto("http://127.0.0.1:3002");
    await page
      .getByRole("button", { name: "没有账号？注册", exact: true })
      .click();
    await page
      .getByLabel(/^手机号/)
      .fill("192" + Date.now().toString().slice(-8));
    await page
      .getByLabel("密码", { exact: true })
      .fill("Workspace-" + Date.now() + "!");
    await page.locator("#student-number").fill("08"+Date.now().toString().slice(-8));
    await page.getByRole("button", { name: "注册并登录", exact: true }).click();
    await page.getByLabel("食堂", { exact: true }).selectOption(demo.canteenId);
    await page
      .getByLabel("窗口", { exact: true })
      .selectOption(demo.shops[0].id);
    const add = page.getByRole("button", {
      name: "加入购物车：答辩·宫保鸡丁饭",
      exact: true,
    });
    await add.waitFor();
    for (const width of [1440, 1180, 980]) {
      await page.setViewportSize({ width, height: 1000 });
      await page.waitForTimeout(320);
      assert(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
        "Overflow " + width,
      );
      if (width === 1440)
        assert(await page.locator(".basket-shell").isVisible());
      else assert(!(await page.locator(".basket-shell").isVisible()));
    }
    pass("1440/1180/980px 桌面窗口无横向溢出，窄窗口购物车不占菜单空间");
    await page.getByRole("button", { name: /^购物车 0 份/ }).click();
    const drawer = page.getByRole("dialog", {
      name: "购物车面板",
      exact: true,
    });
    await drawer.waitFor();
    assert.equal(await drawer.getAttribute("aria-modal"), "true");
    assert(
      !(await page
        .getByRole("button", { name: "提交订单", exact: true })
        .count()),
    );
    await page.keyboard.press("Escape");
    await drawer.waitFor({ state: "hidden" });
    assert(
      await page
        .getByRole("button", { name: /^购物车 0 份/ })
        .evaluate((e) => e === document.activeElement),
    );
    pass("空购物车紧凑；抽屉 Escape 关闭并恢复入口焦点");
    await add.click();
    await page.waitForFunction(
      () => document.querySelector(".cart-count")?.textContent === "1",
    );
    await page.getByRole("button", { name: /^购物车 1 份/ }).click();
    await page
      .getByRole("button", { name: "增加：答辩·宫保鸡丁饭", exact: true })
      .click();
    await page.waitForFunction(
      () => document.querySelector(".cart-count")?.textContent === "2",
    );
    await page.getByLabel("订单备注", { exact: true }).fill("少放辣椒");
    assert.equal(await page.locator(".total strong").innerText(), "¥32.00");
    await page.waitForTimeout(300);
    const axe = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa"])
      .analyze();
    assert.equal(
      axe.violations.length,
      0,
      JSON.stringify(
        axe.violations.map((v) => ({
          id: v.id,
          nodes: v.nodes.map((n) => n.target),
        })),
      ),
    );
    await page.screenshot({
      path: path.join(output, "v2-cart-drawer-980.png"),
    });
    // Native dialog keeps Tab navigation within its contents.
    for (let i = 0; i < 12; i++) {
      await page.keyboard.press("Tab");
      assert(await drawer.evaluate((e) => e.contains(document.activeElement)));
    }
    await page.getByRole("button", { name: "关闭购物车", exact: true }).click();
    await drawer.waitFor({ state: "hidden" });
    await page.setViewportSize({ width: 1440, height: 1000 });
    await drawer.waitFor();
    assert.equal(
      await page.getByLabel("订单备注", { exact: true }).inputValue(),
      "少放辣椒",
    );
    assert.equal(await page.locator(".total strong").innerText(), "¥32.00");
    await page.screenshot({
      path: path.join(output, "v2-cart-desktop.png"),
      fullPage: true,
    });
    pass(
      "真实加购/数量/金额/备注正确；980px 抽屉焦点约束及 WCAG 检查通过，切回宽屏保留购物车",
    );
    await page.getByPlaceholder("在当前窗口搜索").fill("不存在的餐品");
    await page.getByRole("heading", { name: "没有找到这道餐品" }).waitFor();
    await page.screenshot({ path: path.join(output, "v2-search-empty.png") });
    await page.getByRole("button", { name: "清除搜索", exact: true }).click();
    await add.waitFor();
    // Failure injection only in this browser session, followed by a real API retry.
    await page.route("**/api/dish/list?**", (route) => route.abort("failed"), {
      times: 1,
    });
    await page
      .getByLabel("窗口", { exact: true })
      .selectOption(demo.shops[1].id);
    await page.getByRole("heading", { name: "菜单暂时没能加载" }).waitFor();
    await page.screenshot({ path: path.join(output, "v2-load-failure.png") });
    await page.getByRole("button", { name: "重新加载", exact: true }).click();
    await page.locator(".food").first().waitFor();
    pass("搜索空结果可恢复；菜单请求失败有独立反馈，重试恢复真实数据");
    let resume;
    const gate = new Promise((resolve) => {
      resume = resolve;
    });
    await page.route(
      "**/api/dish/list?**",
      async (route) => {
        await gate;
        await route.continue();
      },
      { times: 1 },
    );
    await page
      .getByLabel("窗口", { exact: true })
      .selectOption(demo.shops[0].id);
    await page.getByRole("heading", { name: "正在加载餐品" }).waitFor();
    resume();
    await add.waitFor();
    // Empty menu is a UI boundary test, never written to API/database.
    for (const url of ["**/api/dish/list?**", "**/api/setmeal/list?**"]) {
      await page.route(
        url,
        (route) => route.fulfill({ json: { code: 1, data: [] } }),
        { times: 1 },
      );
    }
    await page
      .getByLabel("窗口", { exact: true })
      .selectOption(demo.shops[1].id);
    await page.getByRole("heading", { name: "这里还没有在售餐品" }).waitFor();
    await page.screenshot({ path: path.join(output, "v2-menu-empty.png") });
    await page.getByRole("button", { name: "刷新菜单", exact: true }).click();
    await page.locator(".food").first().waitFor();
    pass("加载中、无在售餐品、加载失败互不混淆，空数据后可刷新恢复");
    await page.emulateMedia({ reducedMotion: "reduce" });
    assert.equal(
      await page
        .locator(".menu-main")
        .evaluate((e) => getComputedStyle(e).animationName),
      "none",
    );
    assert.equal(errors.length, 0, errors.join("\n"));
    pass("减少动态效果有效，无页面脚本异常");
    fs.mkdirSync(path.join(root, ".local/student-workspace"), {
      recursive: true,
    });
    fs.writeFileSync(
      path.join(root, ".local/student-workspace/report.json"),
      JSON.stringify(
        {
          verifiedAt: new Date().toISOString(),
          results,
          scriptErrors: errors,
          axeViolations: axe.violations,
        },
        null,
        2,
      ),
    );
  } finally {
    await browser.close();
  }
}
main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
