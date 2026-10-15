const { chromium } = require("../.local/browser-tests/node_modules/playwright");
const fs = require("node:fs"),
  path = require("node:path");
const output = path.resolve(__dirname, "../docs/liquid-glass/screenshots");
const stage = process.argv[2] || "after";
if (!["before", "after"].includes(stage))
  throw Error("Expected before or after");
async function main() {
  fs.mkdirSync(output, { recursive: true });
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  try {
    const page = await browser.newPage({
      viewport: { width: 1440, height: 900 },
      reducedMotion: "reduce",
    });
    for (const [role, port] of [
      ["student", 3002],
      ["admin", 3000],
      ["merchant", 3001],
    ]) {
      await page.goto(
        `http://127.0.0.1:${port}/${role === "student" ? "" : "login"}`,
      );
      await page
        .locator(role === "student" ? ".login-form" : ".login-form-box")
        .waitFor();
      await page.screenshot({
        path: path.join(output, `${stage}-${role}-desktop.png`),
        fullPage: true,
      });
      if (role === "student") {
        await page.setViewportSize({ width: 390, height: 844 });
        await page.waitForTimeout(200);
        await page.screenshot({
          path: path.join(output, `${stage}-student-mobile.png`),
          fullPage: true,
        });
        await page.setViewportSize({ width: 1440, height: 900 });
        await page.waitForTimeout(200);
      }
    }
  } finally {
    await browser.close();
  }
  console.log("Captured " + stage + " actual entry pages");
}
main().catch((e) => {
  console.error(e);
  process.exitCode = 1;
});
