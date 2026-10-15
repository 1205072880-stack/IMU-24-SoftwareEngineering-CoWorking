const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const fs = require("node:fs"),
  path = require("node:path"),
  assert = require("node:assert/strict");
const root = path.resolve(__dirname, ".."),
  screenshots = path.join(root, "docs/liquid-glass/screenshots");
const checks = [],
  measurements = [];
function pass(test) {
  checks.push({ test, passed: true });
  console.log("PASS " + test);
}
async function values(panel) {
  return panel.evaluate((element) => {
    const css = getComputedStyle(element),
      light = getComputedStyle(element, "::before");
    return {
      x: parseFloat(css.getPropertyValue("--mx")),
      y: parseFloat(css.getPropertyValue("--my")),
      rx: parseFloat(css.getPropertyValue("--rx")),
      ry: parseFloat(css.getPropertyValue("--ry")),
      blur: css.backdropFilter,
      fill: css.backgroundImage,
      transform: css.transform,
      highlight: light.backgroundImage,
      decorationPointerEvents: light.pointerEvents,
    };
  });
}
async function main() {
  fs.mkdirSync(screenshots, { recursive: true });
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
  });
  await context.addInitScript(() => {
    const raf = window.requestAnimationFrame.bind(window),
      cancel = window.cancelAnimationFrame.bind(window);
    window.__pendingVisualFrames = new Set();
    window.requestAnimationFrame = (callback) => {
      let id = raf((time) => {
        window.__pendingVisualFrames.delete(id);
        callback(time);
      });
      window.__pendingVisualFrames.add(id);
      return id;
    };
    window.cancelAnimationFrame = (id) => {
      window.__pendingVisualFrames.delete(id);
      cancel(id);
    };
  });
  const page = await context.newPage(),
    errors = [],
    consoleErrors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  page.on("console", (event) => {
    if (event.type() === "error") consoleErrors.push(event.text());
  });
  try {
    await page.goto("http://127.0.0.1:3002");
    const panel = page.locator(".login-form.liquid-glass-panel");
    await panel.waitFor();
    const base = await values(panel);
    assert.match(base.blur, /blur\(28px\)/);
    assert.match(base.blur, /saturate\((1\.5|150%)\)/);
    assert.equal((base.fill.match(/linear-gradient/g) || []).length, 2);
    assert.equal(base.decorationPointerEvents, "none");
    const ambient = await page.locator(".ambient-orb").evaluateAll((elements) =>
      elements.map((element) => {
        const css = getComputedStyle(element);
        return {
          name: css.animationName,
          duration: css.animationDuration,
          blur: css.filter,
          rect: element.getBoundingClientRect().toJSON(),
          transform: css.transform,
        };
      }),
    );
    assert.equal(ambient.length, 2);
    const box = await panel.boundingBox();
    assert(
      ambient.some(
        (a) =>
          a.rect.left < box.x + box.width &&
          a.rect.right > box.x &&
          a.rect.top < box.y + box.height &&
          a.rect.bottom > box.y,
      ),
    );
    for (const orb of ambient) {
      assert.notEqual(orb.name, "none");
      assert(parseFloat(orb.duration) >= 14 && parseFloat(orb.duration) <= 20);
      assert.match(orb.blur, /blur/);
    }
    await page.waitForTimeout(1100);
    const later = await page
      .locator(".ambient-orb")
      .evaluateAll((elements) =>
        elements.map((element) => getComputedStyle(element).transform),
      );
    assert(ambient.some((a, i) => a.transform !== later[i]));
    measurements.push({ screen: "student", base, ambient });
    pass(
      "浏览器实际启用 blur(28px)/saturate(150%) 与双层透明渐变；两组光晕在移动且与卡片重叠",
    );
    // Pause at one real animation instant to make the pointer screenshots directly comparable.
    await page
      .locator(".ambient-orb")
      .evaluateAll((elements) =>
        elements.forEach((element) =>
          element.getAnimations().forEach((animation) => animation.pause()),
        ),
      );
    await page.screenshot({
      path: path.join(screenshots, "pointer-neutral.png"),
    });
    await page.mouse.move(box.x + box.width * 0.2, box.y + box.height * 0.25);
    await page.waitForTimeout(420);
    const left = await values(panel);
    assert(left.x < 0.3 && left.y < 0.35);
    assert(left.rx > 0.4 && left.ry < -0.5);
    assert(Math.abs(left.rx) <= 1.5 && Math.abs(left.ry) <= 1.5);
    await page.screenshot({ path: path.join(screenshots, "pointer-left.png") });
    await page.mouse.move(box.x + box.width * 0.8, box.y + box.height * 0.75);
    await page.waitForTimeout(420);
    const right = await values(panel);
    assert(right.x > 0.7 && right.y > 0.65);
    assert(right.rx < -0.4 && right.ry > 0.5);
    assert.notEqual(left.highlight, right.highlight);
    await page.screenshot({
      path: path.join(screenshots, "pointer-right.png"),
    });
    await panel.dispatchEvent("pointermove", {
      pointerType: "mouse",
      clientX: box.x + box.width * 2,
      clientY: box.y - box.height,
    });
    await page.waitForTimeout(420);
    const edge = await values(panel);
    assert(
      edge.x <= 1 &&
        edge.y >= 0 &&
        Math.abs(edge.rx) <= 1.5 &&
        Math.abs(edge.ry) <= 1.5,
    );
    measurements.push({ left, right, clamped: edge });
    pass(
      "真实鼠标移入使 --mx/--my/--rx/--ry 和径向高光同步变化；归一化坐标与 1.5° 上限有效",
    );
    await page.getByLabel("手机号", { exact: true }).focus();
    await page.mouse.move(box.x + box.width * 0.85, box.y + box.height * 0.8);
    await page.waitForTimeout(250);
    const focused = await values(panel);
    assert.equal(focused.rx, 0);
    assert.equal(focused.ry, 0);
    await page.getByLabel("手机号", { exact: true }).fill("123");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page.getByText("请输入正确的 11 位手机号", { exact: true }).waitFor();
    assert(
      await page
        .getByLabel("手机号", { exact: true })
        .evaluate((e) => e === document.activeElement),
    );
    await page.getByLabel("手机号", { exact: true }).evaluate((e) => e.blur());
    await page.mouse.move(10, 80);
    await page.waitForTimeout(460);
    const reset = await values(panel);
    assert(
      Math.abs(reset.x - 0.5) < 0.005 &&
        Math.abs(reset.y - 0.5) < 0.005 &&
        reset.rx === 0 &&
        reset.ry === 0,
    );
    pass("输入聚焦立即停止倾斜，表单校验不被装饰层阻断；鼠标离开回到中心");
    // Reduced motion resets JS state as well as CSS animation.
    await page.emulateMedia({ reducedMotion: "reduce" });
    await page.waitForTimeout(80);
    await page.mouse.move(box.x + 20, box.y + 20);
    await page.waitForTimeout(150);
    const reduced = await values(panel);
    assert.equal(reduced.rx, 0);
    assert.equal(reduced.ry, 0);
    assert.equal(reduced.transform, "none");
    assert(
      (
        await page
          .locator(".ambient-orb")
          .evaluateAll((es) => es.map((e) => getComputedStyle(e).animationName))
      ).every((name) => name === "none"),
    );
    assert.equal(
      await page.evaluate(() => window.__pendingVisualFrames.size),
      0,
    );
    pass(
      "prefers-reduced-motion 关闭背景动画、倾斜和鼠标 RAF，不仅缩短 CSS 动画时长",
    );
    await page.emulateMedia({ reducedMotion: "no-preference" });
    await page.setViewportSize({ width: 390, height: 844 });
    await page.waitForTimeout(200);
    assert(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    );
    await panel.dispatchEvent("pointermove", {
      pointerType: "touch",
      clientX: 0,
      clientY: 0,
    });
    await page.waitForTimeout(180);
    const touch = await values(panel);
    assert.equal(touch.rx, 0);
    assert.equal(touch.ry, 0);
    await page.getByRole("tab", { name: "创建账号", exact: true }).click();
    await page.getByRole("button", { name: "显示密码", exact: true }).click();
    assert.equal(
      await page.getByLabel("密码", { exact: true }).getAttribute("type"),
      "text",
    );
    await page.getByRole("button", { name: "隐藏密码", exact: true }).click();
    await page
      .getByLabel("手机号", { exact: true })
      .fill("191" + Date.now().toString().slice(-8));
    await page
      .getByLabel("密码", { exact: true })
      .fill("Glass-test-" + Date.now() + "!");
    await page.getByRole("button", { name: "注册并登录", exact: true }).click();
    await page.locator(".menu-main").waitFor();
    await page.waitForTimeout(450);
    assert.equal(
      await page.locator(".login-form.liquid-glass-panel").count(),
      0,
    );
    assert.equal(
      await page.evaluate(() => window.__pendingVisualFrames.size),
      0,
    );
    pass(
      "390×844 无溢出；触控不倾斜，显示密码/注册/进入选餐成功，组件卸载后无残留动画帧",
    );
    if (!process.argv.includes("--student-only")) {
      for (const [role, port] of [
        ["admin", 3000],
        ["merchant", 3001],
      ]) {
        const employee = await context.newPage();
        employee.on("pageerror", (e) => errors.push(e.message));
        await employee.goto(`http://127.0.0.1:${port}/login`);
        const card = employee.locator(".login-form-box.liquid-glass-panel");
        await card.waitFor();
        const css = await values(card);
        assert.match(css.blur, /blur\(28px\)/);
        await employee.getByPlaceholder("请输入账号").fill("invalid-account");
        await employee.getByPlaceholder("请输入密码").fill("invalid-password");
        await employee
          .getByRole("button", { name: "登 录", exact: true })
          .click();
        await employee.locator(".el-message--error").waitFor();
        assert.match(employee.url(), /\/login/);
        measurements.push({ role, css });
        await employee.close();
      }
      pass(
        "商家/管理员登录复用相同玻璃组件，真实错误账号反馈与登录路由保持正常",
      );
    }
    assert.equal(errors.length, 0, errors.join("\n"));
    assert.equal(consoleErrors.length, 0, JSON.stringify(consoleErrors));
    fs.mkdirSync(path.join(root, ".local/liquid-glass"), { recursive: true });
    fs.writeFileSync(
      path.join(root, ".local/liquid-glass/report.json"),
      JSON.stringify(
        {
          verifiedAt: new Date().toISOString(),
          checks,
          measurements,
          scriptErrors: errors,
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
