// 截图只使用现有独立演示账号；读取真实接口，不修改余额或订单。
const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const fs = require("node:fs"),
  path = require("node:path");
const root = path.resolve(__dirname, "..");
const demo = JSON.parse(
  fs.readFileSync(path.join(root, ".local/defense-demo.json"), "utf8"),
);
const account = demo.accounts.find((a) => a.name === "答辩·正常余额学生");
const stage = process.argv[2] || "after";
if (!["before", "after"].includes(stage))
  throw Error("stage must be before or after");
const output = path.join(root, "docs/ui-pilot/screenshots");
fs.mkdirSync(output, { recursive: true });
async function main() {
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  try {
    const context = await browser.newContext({
      viewport: { width: 1440, height: 1080 },
      reducedMotion: "reduce",
    });
    const page = await context.newPage();
    await page.goto("http://127.0.0.1:3002");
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
    await page.screenshot({
      path: path.join(output, stage + "-desktop.png"),
      fullPage: true,
    });
    await page.setViewportSize({ width: 390, height: 844 });
    await page.waitForTimeout(350);
    await page.screenshot({ path: path.join(output, stage + "-mobile.png") });
    await page.screenshot({
      path: path.join(output, stage + "-mobile-full.png"),
      fullPage: true,
    });
    console.log("Captured " + stage + " desktop/mobile");
  } finally {
    await browser.close();
  }
}
main().catch((e) => {
  console.error(e.message);
  process.exitCode = 1;
});
