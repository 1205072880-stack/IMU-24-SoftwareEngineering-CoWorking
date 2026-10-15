const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const fs = require("node:fs"),
  path = require("node:path");
const root = path.resolve(__dirname, ".."),
  stage = process.argv[2] || "after";
if (!["before", "after"].includes(stage))
  throw Error("Expected before or after");
const output = path.join(root, "docs/student-glass/screenshots");
async function main() {
  fs.mkdirSync(output, { recursive: true });
  const demo = JSON.parse(
    fs.readFileSync(path.join(root, ".local/defense-demo.json"), "utf8"),
  );
  const account = demo.accounts.find((a) => a.name === "答辩·正常余额学生");
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  try {
    const context = await browser.newContext({
      viewport: { width: 1440, height: 900 },
      reducedMotion: "reduce",
    });
    const page = await context.newPage();
    await page.goto("http://127.0.0.1:3002");
    await page.locator(".scene-bg").evaluate((e) => e.decode());
    await page.waitForTimeout(250);
    await page.screenshot({ path: path.join(output, `${stage}-login.png`) });
    await page.getByLabel("手机号", { exact: true }).fill(account.phone);
    await page.getByLabel("密码", { exact: true }).fill(account.password);
    await page.getByRole("button", { name: "登录", exact: true }).click();
    await page.getByLabel("食堂", { exact: true }).selectOption(demo.canteenId);
    await page
      .getByLabel("窗口", { exact: true })
      .selectOption(demo.shops[0].id);
    await page
      .getByRole("button", { name: "加入购物车：答辩·宫保鸡丁饭", exact: true })
      .waitFor();
    await page.mouse.move(0, 70);
    await page.screenshot({
      path: path.join(output, `${stage}-menu.png`),
      fullPage: false,
    });
    if (stage === "after") {
      await page.setViewportSize({ width: 1920, height: 1080 });
      await page.waitForTimeout(180);
      await page.screenshot({ path: path.join(output, "after-menu-1920.png") });
      await page.setViewportSize({ width: 1440, height: 900 });
      await page.waitForTimeout(180);
    }
    for (const [tab, title] of [
      ["我的订单", "我的订单"],
      ["我的钱包", "我的钱包"],
    ]) {
      await page.getByRole("button", { name: tab, exact: true }).click();
      await page.getByRole("heading", { name: title, exact: true }).waitFor();
      await page.screenshot({
        path: path.join(
          output,
          `${stage}-${tab === "我的订单" ? "orders" : "wallet"}.png`,
        ),
        fullPage: false,
      });
    }
  } finally {
    await browser.close();
  }
  console.log(
    "Captured " + stage + " login/menu/orders/wallet using real existing data",
  );
}
main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
