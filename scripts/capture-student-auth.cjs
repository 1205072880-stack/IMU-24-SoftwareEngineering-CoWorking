const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const fs = require("node:fs"),
  path = require("node:path");
const stage = process.argv[2] || "after";
if (!["before", "after"].includes(stage)) throw Error("Invalid stage");
const out = path.resolve(__dirname, "../docs/ui-pilot/screenshots");
fs.mkdirSync(out, { recursive: true });
(async () => {
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  try {
    const page = await browser.newPage({
      viewport: { width: 1440, height: 1000 },
      reducedMotion: "reduce",
    });
    await page.goto("http://127.0.0.1:3002");
    await page.getByRole("button", { name: "登录", exact: true }).waitFor();
    await page.screenshot({
      path: path.join(out, stage + "-auth-desktop.png"),
      fullPage: true,
    });
    await page
      .getByRole("button", { name: "没有账号？注册", exact: true })
      .click();
    await page.screenshot({
      path: path.join(out, stage + "-register-desktop.png"),
      fullPage: true,
    });
    await page.setViewportSize({ width: 390, height: 844 });
    await page.waitForTimeout(200);
    await page.screenshot({
      path: path.join(out, stage + "-auth-mobile.png"),
      fullPage: true,
    });
    console.log("Captured " + stage + " login/register screenshots");
  } finally {
    await browser.close();
  }
})().catch((e) => {
  console.error(e.message);
  process.exitCode = 1;
});
