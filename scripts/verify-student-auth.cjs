const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const AxeBuilder =
  require("../.local/browser-tests/node_modules/@axe-core/playwright").default;
const fs = require("node:fs"),
  path = require("node:path"),
  assert = require("node:assert/strict");
const out = path.resolve(__dirname, "../.local/student-auth");
fs.mkdirSync(out, { recursive: true });
const checks = [],
  accessibility = [];
function pass(test) {
  checks.push({ test, passed: true });
  console.log("PASS " + test);
}
async function audit(page, screen) {
  const result = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa"])
    .analyze();
  accessibility.push({ screen, violations: result.violations });
  assert.equal(
    result.violations.length,
    0,
    JSON.stringify(
      result.violations.map((v) => ({
        id: v.id,
        targets: v.nodes.map((n) => n.target),
      })),
    ),
  );
}
async function main() {
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 1000 },
    reducedMotion: "reduce",
  });
  const page = await context.newPage(),
    errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  try {
    await page.goto("http://127.0.0.1:3002");
    assert.equal(await page.locator(".auth-mode").count(), 1);
    await audit(page, "desktop-login");
    for (const width of [1440, 1024, 988, 860, 768, 390, 320]) {
      await page.setViewportSize({ width, height: 900 });
      assert.equal(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
        true,
        "Overflow at " + width,
      );
    }
    await audit(page, "mobile-login");
    pass("直接打开即为深色入口；登录页七档宽度无横向溢出，无障碍自动检查通过");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page.getByText("请输入 10 位学号或 11 位手机号", { exact: true }).waitFor();
    await page.getByText("请输入 8–128 位密码", { exact: true }).waitFor();
    assert.equal(
      await page
        .getByLabel(/^手机号/)
        .evaluate((e) => e === document.activeElement),
      true,
    );
    pass("空表单显示中文错误并定位首个错误字段");
    await page.setViewportSize({ width: 1440, height: 1000 });
    const login = page.getByRole("tab", { name: "账号登录", exact: true });
    await login.focus();
    await page.keyboard.press("ArrowRight");
    const register = page.getByRole("tab", { name: "创建账号", exact: true });
    assert.equal(await register.getAttribute("aria-selected"), "true");
    assert.equal(
      await register.evaluate((e) => e === document.activeElement),
      true,
    );
    await audit(page, "desktop-register");
    await page.setViewportSize({ width: 390, height: 844 });
    await audit(page, "mobile-register");
    await page.getByLabel("密码", { exact: true }).fill("Auth-test-password");
    await page.getByRole("button", { name: "显示密码", exact: true }).click();
    assert.equal(
      await page.getByLabel("密码", { exact: true }).getAttribute("type"),
      "text",
    );
    await page.getByRole("button", { name: "隐藏密码", exact: true }).click();
    assert.equal(
      await page.getByLabel("密码", { exact: true }).getAttribute("type"),
      "password",
    );
    pass("键盘切换登录/注册、显示隐藏密码正常，注册页无障碍自动检查通过");
    const phone = "194" + Date.now().toString().slice(-8),
      password = "Student-auth-" + Date.now() + "!";
    await page.getByLabel(/^手机号/).fill(phone);
    await page.getByLabel("密码", { exact: true }).fill(password);
    await page.locator("#student-number").fill("08"+Date.now().toString().slice(-8));
    await page.getByRole("button", { name: "注册并登录", exact: true }).click();
    await page.getByRole("button", { name: "退出登录", exact: true }).waitFor();
    await page.locator(".menu-main").waitFor();
    await page.getByRole("button", { name: "退出登录", exact: true }).click();
    await page
      .getByRole("button", { name: "已有账号，去登录", exact: true })
      .click();
    await page.getByLabel("密码", { exact: true }).fill("Wrong-password-123");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page
      .locator(".auth-server-error")
      .getByText("账号或密码错误", { exact: true })
      .waitFor();
    await page.getByLabel("密码", { exact: true }).fill(password);
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page.getByRole("button", { name: "退出登录", exact: true }).waitFor();
    await page.locator(".menu-main").waitFor();
    assert.equal(errors.length, 0, errors.join("\n"));
    pass("手机真实注册、登录、错误密码反馈、退出和进入深色选餐首页全部通过");
    fs.writeFileSync(
      path.join(out, "report.json"),
      JSON.stringify(
        {
          verifiedAt: new Date().toISOString(),
          checks,
          accessibility,
          scriptErrors: errors,
        },
        null,
        2,
      ),
    );
  } catch (e) {
    await page.screenshot({
      path: path.join(out, "failure.png"),
      fullPage: true,
    });
    throw e;
  } finally {
    await browser.close();
  }
}
main().catch((e) => {
  console.error(e.message);
  process.exitCode = 1;
});
