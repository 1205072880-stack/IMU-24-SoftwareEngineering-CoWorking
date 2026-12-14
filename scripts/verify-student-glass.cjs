/* Actual APIs and a new isolated student. No mocked meals, orders or wallet records. */
const {
  chromium,
  request,
} = require("../.local/browser-tests/node_modules/playwright");
const AxeBuilder =
  require("../.local/browser-tests/node_modules/@axe-core/playwright").default;
const fs = require("node:fs"),
  path = require("node:path"),
  assert = require("node:assert/strict"),
  crypto = require("node:crypto");
const root = path.resolve(__dirname, ".."),
  shots = path.join(root, "docs/student-glass/screenshots"),
  results = [],
  measurements = [];
const demo = JSON.parse(
  fs.readFileSync(path.join(root, ".local/defense-demo.json"), "utf8"),
);
const pass = (test) => {
  results.push({ test, passed: true });
  console.log("PASS " + test);
};
async function data(r) {
  assert.equal(r.status(), 200);
  const body = await r.json();
  assert.equal(body.code, 1, body.msg);
  return body.data;
}
async function main() {
  fs.mkdirSync(shots, { recursive: true });
  assert.match(demo.database, /^campus_repair_\d{8}$/);
  const hash = (file) =>
    crypto.createHash("sha256").update(fs.readFileSync(file)).digest("hex");
  assert.equal(
    hash(
      path.join(root, "封面用图片/内蒙古大学校园订餐系统背景_2560x1440.png"),
    ),
    hash(path.join(root, "frontend/student/public/images/imu-campus-bg.png")),
  );
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
    reducedMotion: "reduce",
  });
  const page = await context.newPage(),
    errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  page.on("dialog", (dialog) => dialog.accept());
  const admin = await request.newContext({ baseURL: "http://127.0.0.1:8080" });
  try {
    await page.goto("http://127.0.0.1:3002");
    await page.locator(".scene-bg").evaluate((e) => e.decode());
    await page.waitForTimeout(250);
    const login = await page.screenshot({
      path: path.join(shots, "login-regression.png"),
    });
    assert(
      login.equals(fs.readFileSync(path.join(shots, "before-login.png"))),
      "Login pixels changed",
    );
    pass("指定背景文件完整保留；登录主页前后截图逐字节一致");
    await page
      .getByRole("button", { name: "没有账号？注册", exact: true })
      .click();
    await page
      .getByLabel(/^手机号/)
      .fill("190" + Date.now().toString().slice(-8));
    await page
      .getByLabel("密码", { exact: true })
      .fill("Student-glass-" + Date.now() + "!");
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
    assert.equal(await page.locator(".campus-login-scene").count(), 0);
    const wallpaper = await page.locator(".student-wallpaper").evaluate((e) => {
      const s = getComputedStyle(e);
      return {
        image: s.backgroundImage,
        size: s.backgroundSize,
        position: s.position,
        opacity: s.opacity,
        filter: s.filter,
        animation: s.animationName,
        transform: s.transform,
      };
    });
    assert.match(wallpaper.image, /\/images\/imu-campus-bg\.png/);
    assert.equal(wallpaper.size, "cover");
    assert.equal(wallpaper.position, "fixed");
    assert.equal(wallpaper.opacity, "1");
    assert.equal(wallpaper.filter, "none");
    assert.equal(wallpaper.animation, "none");
    assert.equal(wallpaper.transform, "none");
    const materials = await page.locator(".student-glass").evaluateAll((es) =>
      es.map((e) => {
        const s = getComputedStyle(e);
        return {
          material: e.dataset.material,
          blur: s.backdropFilter,
          fill: s.getPropertyValue("--sg-fill-a").trim(),
          edge: getComputedStyle(e, "::after").maskComposite,
          tilt: e.dataset.glassTilt,
        };
      }),
    );
    assert(new Set(materials.map((m) => m.fill)).size >= 4);
    assert(
      materials.every((m) => m.tilt === "false" && m.blur.includes("blur")),
    );
    measurements.push({ wallpaper, materials });
    pass(
      "登录后仅静态校园图，无涟漪/流线；导航、工具栏、内容、结算四种材质各有透明度与模糊强度",
    );
    await page.emulateMedia({ reducedMotion: "no-preference" });
    const card = page.locator(".food").first(),
      box = await card.boundingBox();
    await page.mouse.move(box.x + box.width * 0.12, box.y + box.height * 0.2);
    await page.waitForTimeout(380);
    const left = await card.evaluate((e) => {
      const s = getComputedStyle(e);
      return {
        x: s.getPropertyValue("--mx"),
        y: s.getPropertyValue("--my"),
        rx: s.getPropertyValue("--rx"),
        ry: s.getPropertyValue("--ry"),
        highlight: getComputedStyle(e, "::before").backgroundImage,
      };
    });
    await page.screenshot({ path: path.join(shots, "pointer-left.png") });
    await page.mouse.move(box.x + box.width * 0.85, box.y + box.height * 0.75);
    await page.waitForTimeout(380);
    const right = await card.evaluate((e) => {
      const s = getComputedStyle(e);
      return {
        x: s.getPropertyValue("--mx"),
        y: s.getPropertyValue("--my"),
        rx: s.getPropertyValue("--rx"),
        ry: s.getPropertyValue("--ry"),
        highlight: getComputedStyle(e, "::before").backgroundImage,
      };
    });
    assert(Number(left.x) < 0.3 && Number(right.x) > 0.7);
    assert.notEqual(left.highlight, right.highlight);
    assert.equal(parseFloat(right.rx), 0);
    assert.equal(parseFloat(right.ry), 0);
    measurements.push({ left, right });
    await page.screenshot({ path: path.join(shots, "pointer-right.png") });
    assert.equal(
      await page
        .locator(".student-main")
        .evaluate((e) => e.getAnimations().length),
      0,
      "Entry animation must release the backdrop root",
    );
    await page.evaluate(() => scrollTo(0, 500));
    await page.mouse.move(0, 80);
    await page.waitForTimeout(450);
    const rect = await page.locator(".student-wallpaper").boundingBox();
    assert.equal(rect.y, 0);
    assert.equal(rect.height, 900);
    const blurred = await page.screenshot({
      path: path.join(shots, "menu-scrolled.png"),
    });
    const comparison = await page.addStyleTag({
      content:
        ".student-mode .food{backdrop-filter:none!important;-webkit-backdrop-filter:none!important}",
    });
    const plain = await page.screenshot();
    assert(
      !blurred.equals(plain),
      "Backdrop blur must visibly change the rendered card",
    );
    await comparison.evaluate((e) => e.remove());
    await page.evaluate(() => scrollTo(0, 0));
    pass(
      "鼠标高光实际移动且业务面板不倾斜；滚动后背景仍固定铺满，无自动动画或视差",
    );
    await page.emulateMedia({ reducedMotion: "reduce" });
    for (const width of [1920, 1440, 1180, 980, 390]) {
      await page.setViewportSize({ width, height: 900 });
      await page.waitForTimeout(180);
      assert(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
        "Overflow " + width,
      );
    }
    await page.setViewportSize({ width: 1440, height: 900 });
    const audit = async (name) => {
      const a = await new AxeBuilder({ page })
        .withTags(["wcag2a", "wcag2aa"])
        .analyze();
      assert.equal(
        a.violations.length,
        0,
        JSON.stringify(
          a.violations.map((v) => ({
            id: v.id,
            nodes: v.nodes.map((n) => n.target),
          })),
        ),
      );
      pass(name + " WCAG A/AA 自动检查通过");
    };
    await audit("选餐页");
    const token = await page.evaluate(() =>
      localStorage.getItem("campus.student.web.token"),
    );
    const api = await request.newContext({
      baseURL: "http://127.0.0.1:8080",
      extraHTTPHeaders: { Authorization: "Bearer " + token },
    });
    const user = await data(await api.get("/userAuth/current"));
    await data(
      await admin.post("/employee/login", {
        data: demo.accounts.find((a) => a.role === "admin"),
      }),
    );
    await data(
      await admin.post("/payment/adjust", {
        data: {
          userId: user.id,
          balance: 100,
          requestId: "student-glass-" + Date.now(),
          reason: "学生玻璃界面独立验收账号余额",
        },
      }),
    );
    await add.click();
    await page
      .getByRole("button", { name: "增加：答辩·宫保鸡丁饭", exact: true })
      .click();
    await page
      .getByLabel("订单备注", { exact: true })
      .fill("界面验收，少放辣椒");
    await page.waitForFunction(
      () => document.querySelector(".total strong")?.textContent === "¥32.00",
    );
    await page.screenshot({ path: path.join(shots, "cart.png") });
    await page.getByRole("button", { name: "提交订单", exact: true }).click();
    await page
      .getByRole("heading", { name: "我的订单", exact: true })
      .waitFor();
    const order = page.locator(".order-card").first();
    await order.getByRole("button", { name: "钱包支付", exact: true }).click();
    await page
      .getByText("支付成功，请等待商家接单。", { exact: true })
      .waitFor();
    assert.equal(
      Number((await data(await api.get("/payment/balance"))).balance),
      68,
    );
    await audit("订单页");
    await page.screenshot({ path: path.join(shots, "orders-paid.png") });
    await page.getByRole("button", { name: "我的钱包", exact: true }).click();
    await page
      .getByRole("heading", { name: "我的钱包", exact: true })
      .waitFor();
    assert.equal(
      await page.locator(".balance-card>strong").innerText(),
      "¥68.00",
    );
    assert((await page.locator(".ledger-row").count()) >= 2);
    await audit("钱包页");
    await page.screenshot({
      path: path.join(shots, "wallet-real-transactions.png"),
    });
    pass(
      "真实加购、数量、备注、下单和钱包支付正确；订单与钱包展示同一笔实际交易，金额 100→68 元",
    );
    await page.setViewportSize({ width: 980, height: 900 });
    await page.waitForTimeout(160);
    assert(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    );
    await page.screenshot({ path: path.join(shots, "wallet-980.png") });
    await page.setViewportSize({ width: 390, height: 844 });
    await page.getByRole("button", { name: "展开导航", exact: true }).click();
    await page.getByRole("button", { name: "我的订单", exact: true }).click();
    await page
      .getByRole("heading", { name: "我的订单", exact: true })
      .waitFor();
    assert(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    );
    await page.getByRole("button", { name: "展开导航", exact: true }).click();
    await page.getByRole("button", { name: "选餐", exact: true }).click();
    await page.getByRole("button", { name: /^购物车 0 份/ }).click();
    await page.getByRole("button", { name: "关闭购物车", exact: true }).click();
    assert.equal(
      await page
        .locator(".student-main")
        .evaluate((e) => getComputedStyle(e).animationName),
      "none",
    );
    pass("订单/钱包窄窗口导航与购物车抽屉可用，减少动态效果有效");
    // Clean up this test account's paid order through the existing student cancel API.
    const list = await data(
      await api.get("/order/userPage?page=1&pageSize=10"),
    );
    for (const record of list.records)
      if (record.status === 2)
        await data(await api.put("/order/cancel/" + record.id));
    await api.dispose();
    assert.equal(errors.length, 0, errors.join("\n"));
    const local = path.join(root, ".local/student-glass");
    fs.mkdirSync(local, { recursive: true });
    fs.writeFileSync(
      path.join(local, "report.json"),
      JSON.stringify(
        {
          verifiedAt: new Date().toISOString(),
          results,
          measurements,
          scriptErrors: errors,
        },
        null,
        2,
      ),
    );
  } finally {
    await admin.dispose();
    await browser.close();
  }
}
main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
