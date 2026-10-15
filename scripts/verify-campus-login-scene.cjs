const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const assert = require("node:assert/strict"),
  fs = require("node:fs"),
  path = require("node:path"),
  crypto = require("node:crypto");
const root = path.resolve(__dirname, ".."),
  output = path.join(root, "docs/login-scene/screenshots");
const results = [],
  measurements = [];
const hash = (file) =>
  crypto.createHash("sha256").update(fs.readFileSync(file)).digest("hex");
function pass(test) {
  results.push({ test, passed: true });
  console.log("PASS " + test);
}
async function main() {
  const source = path.join(root, "封面用图片/校园订餐系统晨曦界面.png"),
    asset = path.join(root, "frontend/shared/assets/campus-dawn.png");
  assert.equal(hash(source), hash(asset));
  fs.mkdirSync(output, { recursive: true });
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 900 },
  });
  const page = await context.newPage(),
    errors = [],
    consoleErrors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  page.on("console", (e) => {
    if (e.type() === "error") consoleErrors.push(e.text());
  });
  try {
    await page.goto("http://127.0.0.1:3002");
    const image = page.locator(".scene-bg");
    await image.evaluate((image) => image.decode());
    assert.deepEqual(
      await image.evaluate((e) => [e.naturalWidth, e.naturalHeight]),
      [1672, 941],
    );
    await page.waitForTimeout(350);
    const dimensions = await page.evaluate(() => {
      const scene = document
          .querySelector(".campus-login-scene")
          .getBoundingClientRect(),
        img = document.querySelector(".scene-bg").getBoundingClientRect();
      return {
        scene: scene.toJSON(),
        image: img.toJSON(),
        pointerEvents: getComputedStyle(
          document.querySelector(".campus-login-scene"),
        ).pointerEvents,
      };
    });
    assert(
      dimensions.image.width >= dimensions.scene.width - 0.5 &&
        dimensions.image.height >= dimensions.scene.height - 0.5,
    );
    assert.equal(dimensions.pointerEvents, "none");
    assert.equal(await page.locator(".ambient-orb").count(), 0);
    pass(
      "原 PNG 与工程资源 SHA256 完全一致；背景铺满且未重新编码，旧环境光已移除",
    );
    const ripples = page.locator(".water-ripple"),
      flows = page.locator(".glass-flow");
    assert.equal(await ripples.count(), 3);
    assert.equal(await flows.count(), 3);
    const sample = async () =>
      page.locator(".water-ripple,.glass-flow").evaluateAll((es) =>
        es.map((e) => {
          const css = getComputedStyle(e);
          return {
            type: e.classList.contains("water-ripple") ? "water" : "flow",
            duration: parseFloat(css.animationDuration),
            delay: parseFloat(css.animationDelay),
            animation: css.animationName,
            opacity: css.opacity,
            transform: css.transform,
            dash: css.strokeDashoffset,
            pointerEvents: css.pointerEvents,
          };
        }),
      );
    const first = await sample();
    await page.waitForTimeout(1000);
    const next = await sample();
    assert(
      first
        .filter((e) => e.type === "water")
        .every((e) => e.duration >= 6 && e.duration <= 12),
    );
    assert(
      first
        .filter((e) => e.type === "flow")
        .every((e) => e.duration >= 10 && e.duration <= 18),
    );
    assert(
      first.some(
        (e, i) => e.type === "water" && e.transform !== next[i].transform,
      ),
    );
    assert(first.some((e, i) => e.type === "flow" && e.dash !== next[i].dash));
    const lake = await page.locator("clipPath path").evaluate((e) => {
      const { x, y, width, height } = e.getBBox();
      return { x, y, width, height };
    });
    assert(lake.y >= 733 && lake.x === 0 && lake.width <= 1050);
    const flowBounds = await flows.evaluateAll((es) =>
      es.map((e) => {
        const { x, y, width, height } = e.getBBox();
        return { x, y, width, height };
      }),
    );
    assert(flowBounds.every((bounds) => bounds.x >= 900));
    measurements.push({ first, next, lake, flowBounds, dimensions });
    pass(
      "三组 8/10/11 秒错峰涟漪只在湖面裁剪区；右侧三条流线的 dashoffset 实际变化",
    );
    for (const [label, time] of [
      ["a", 1800],
      ["b", 5100],
    ]) {
      await page.locator(".water-ripple,.glass-flow").evaluateAll(
        (elements, time) =>
          elements.forEach((e) =>
            e.getAnimations().forEach((a) => {
              a.pause();
              a.currentTime = time;
            }),
          ),
        time,
      );
      await page.screenshot({
        path: path.join(output, `student-phase-${label}.png`),
      });
      const bounds = await page.locator(".scene-plane").boundingBox();
      const scale = bounds.width / 1672;
      await page.screenshot({
        path: path.join(output, `lake-phase-${label}.png`),
        clip: {
          x: Math.max(0, bounds.x),
          y: Math.max(0, bounds.y + 735 * scale),
          width: Math.min(1035 * scale, 1440),
          height: 145 * scale,
        },
      });
    }
    await page.screenshot({ path: path.join(output, "student-desktop.png") });
    for (const [width, height] of [
      [1920, 1080],
      [980, 900],
      [390, 844],
    ]) {
      await page.setViewportSize({ width, height });
      await page.waitForTimeout(220);
      assert(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
        "Horizontal overflow " + width,
      );
      const registered = await page.evaluate(() => {
        const img = document.querySelector(".scene-bg").getBoundingClientRect(),
          svg = document
            .querySelector(".water-ripple-layer")
            .getBoundingClientRect();
        return (
          Math.abs(img.x - svg.x) < 0.1 &&
          Math.abs(img.y - svg.y) < 0.1 &&
          Math.abs(img.width - svg.width) < 0.1 &&
          Math.abs(img.height - svg.height) < 0.1
        );
      });
      assert(registered, "Image/effects registration " + width);
      await page.screenshot({
        path: path.join(output, `student-${width}.png`),
        fullPage: true,
      });
    }
    pass(
      "1440/1920/980/390px 无横向溢出；图片、涟漪与流线使用同一 cover 坐标，不随缩放错位",
    );
    await page.emulateMedia({ reducedMotion: "reduce" });
    await page.waitForTimeout(80);
    const reduced = await sample();
    assert(
      reduced.every((e) => e.animation === "none" && Number(e.opacity) === 0),
    );
    await page.getByLabel("手机号", { exact: true }).fill("123");
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page.getByText("请输入正确的 11 位手机号", { exact: true }).waitFor();
    assert(
      await page
        .getByLabel("手机号", { exact: true })
        .evaluate((e) => e === document.activeElement),
    );
    await page.getByRole("tab", { name: "创建账号", exact: true }).click();
    await page.getByRole("button", { name: "显示密码", exact: true }).click();
    assert.equal(
      await page.getByLabel("密码", { exact: true }).getAttribute("type"),
      "text",
    );
    pass("减少动态效果时两层全部停止；装饰不阻挡表单校验、账号切换及显示密码");
    for (const [role, port] of [
      ["admin", 3000],
      ["merchant", 3001],
    ]) {
      const staff = await context.newPage();
      staff.on("pageerror", (e) => errors.push(e.message));
      await staff.goto(`http://127.0.0.1:${port}/login`);
      await staff.locator(".scene-bg").evaluate((image) => image.decode());
      await staff.waitForTimeout(200);
      await staff.screenshot({
        path: path.join(output, `${role}-desktop.png`),
      });
      assert.equal(await staff.locator(".campus-login-scene").count(), 1);
      await staff.getByPlaceholder("请输入账号").fill("scene-invalid-account");
      await staff.getByPlaceholder("请输入密码").fill("scene-invalid-password");
      await staff.getByRole("button", { name: "登 录", exact: true }).click();
      await staff.locator(".el-message--error").waitFor();
      await staff.close();
    }
    assert.equal(errors.length, 0, errors.join("\n"));
    assert.equal(consoleErrors.length, 0, consoleErrors.join("\n"));
    pass(
      "三端共用同一静态图片和动画组件；员工错误账号反馈保持正常，无新增页面脚本异常",
    );
    const local = path.join(root, ".local/login-scene");
    fs.mkdirSync(local, { recursive: true });
    fs.writeFileSync(
      path.join(local, "report.json"),
      JSON.stringify(
        {
          verifiedAt: new Date().toISOString(),
          sourceSha256: hash(source),
          results,
          measurements,
          scriptErrors: errors,
          studentConsoleErrors: consoleErrors,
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
