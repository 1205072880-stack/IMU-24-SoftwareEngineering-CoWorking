/* 本地浏览器验收：只允许校园订餐独立测试库；不模拟业务接口。 */
const {
  chromium,
  request,
} = require("../.local/browser-tests/node_modules/playwright");
const fs = require("node:fs");
const path = require("node:path");
const assert = require("node:assert/strict");
const root = path.resolve(__dirname, "..");
const config = JSON.parse(
  fs
    .readFileSync(path.join(root, ".local/runtime.json"), "utf8")
    .replace(/^\uFEFF/, ""),
);
assert.match(config.database, /^campus_repair_\d{8}$/);
const out = path.join(root, ".local/student-web-verification");
const demo = JSON.parse(fs.readFileSync(path.join(root, '.local/defense-demo.json'), 'utf8'));
assert.equal(demo.database, config.database);
const demoMerchant = demo.accounts.find(a => a.role === 'merchant');
const demoAdmin = demo.accounts.find(a => a.role === 'admin');
assert.ok(demoAdmin, '缺少本机演示管理员账号');
fs.mkdirSync(out, { recursive: true });
const results = [];
function pass(name) {
  results.push({ test: name, passed: true });
  console.log("PASS " + name);
}
async function data(response) {
  assert.equal(response.status(), 200);
  const result = await response.json();
  assert.equal(result.code, 1, result.msg);
  return result.data;
}
async function waitFor(check, message) {
  for (let i = 0; i < 60; i++) {
    if (await check()) return;
    await new Promise((r) => setTimeout(r, 300));
  }
  throw new Error(message);
}
async function main() {
  const admin = await request.newContext({ baseURL: "http://127.0.0.1:8080" });
  await data(
    await admin.post("/employee/login", {
      data: {
        username: process.env.TEST_ADMIN_USERNAME || demoAdmin.username,
        password: process.env.TEST_ADMIN_PASSWORD || demoAdmin.password,
      },
    }),
  );
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const context = await browser.newContext({
    viewport: { width: 1440, height: 1050 },
  });
  const student = await context.newPage();
  const errors = [];
  student.on("pageerror", (e) => errors.push(e.message));
  student.on("dialog", (dialog) => dialog.accept());
  let credential;
  try {
    // 第一步：通过网页注册并重新登录，验证持久登录。
    await student.goto("http://127.0.0.1:3002");
    await student.screenshot({
      path: path.join(out, "01-login.png"),
      fullPage: true,
    });
    const phone = "19" + Date.now().toString().slice(-9);
    const password = "Student-web-" + Date.now().toString(36) + "!";
    credential = { phone, password, note: "仅本机隔离验收库的学生演示账号" };
    fs.writeFileSync(
      path.join(root, ".local/student-demo.json"),
      JSON.stringify(credential, null, 2),
    );
    await student
      .getByRole("button", { name: "没有账号？注册", exact: true })
      .click();
    await student.getByLabel("手机号", { exact: true }).fill(phone);
    await student.getByLabel("密码", { exact: true }).fill(password);
    await student
      .getByRole("button", { name: "注册并登录", exact: true })
      .click();
    await student
      .getByRole("button", { name: "退出登录", exact: true })
      .waitFor();
    await student
      .getByRole("button", { name: "退出登录", exact: true })
      .click();
    await student
      .getByRole("button", { name: "已有账号，去登录", exact: true })
      .click();
    await student.getByLabel("密码", { exact: true }).fill(password);
    await student.getByRole("button", { name: "登录", exact: true }).click();
    await student
      .getByRole("button", { name: "退出登录", exact: true })
      .waitFor();
    await student.reload();
    await student
      .getByRole("button", { name: "退出登录", exact: true })
      .waitFor();
    pass("网页注册、退出、登录和刷新恢复登录");
    const token = await student.evaluate(() =>
      localStorage.getItem("campus.student.web.token"),
    );
    const studentApi = await request.newContext({
      baseURL: "http://127.0.0.1:3002/api/",
      extraHTTPHeaders: { Authorization: "Bearer " + token },
    });
    const user = await data(await studentApi.get("userAuth/current"));
    // 与商家使用同一浏览器上下文，检验学生 JWT 不被商家 Cookie 干扰。
    const merchant = await context.newPage();
    await merchant.goto("http://127.0.0.1:3001/login");
    await merchant.getByPlaceholder("请输入账号").fill(demoMerchant.username);
    await merchant
      .getByPlaceholder("请输入密码")
      .fill(process.env.TEST_MERCHANT_PASSWORD || demoMerchant.password);
    await merchant.getByRole("button", { name: "登 录", exact: true }).click();
    await merchant.waitForURL("**/dashboard");
    const employee = await merchant.evaluate(() =>
      JSON.parse(localStorage.getItem("userInfo")),
    );
    const shop = await data(
      await context.request.get(
        "http://127.0.0.1:3001/api/merchant/byEmployee/" + employee.id,
      ),
    );
    await student
      .getByLabel("窗口", { exact: true })
      .selectOption(String(shop.id));
    await student
      .getByRole("button", { name: /^加入购物车：/ })
      .first()
      .waitFor();
    await student.screenshot({
      path: path.join(out, "02-menu-desktop.png"),
      fullPage: true,
    });
    await student.setViewportSize({ width: 390, height: 844 });
    assert(
      await student.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
      "手机页面横向溢出",
    );
    await student.screenshot({
      path: path.join(out, "03-menu-mobile.png"),
      fullPage: true,
    });
    await student.setViewportSize({ width: 1440, height: 1050 });
    // 第二步：购物车数量、刷新保留、真实下单、余额不足不扣款。
    await student
      .getByRole("button", { name: /^加入购物车：/ })
      .first()
      .click();
    await student
      .getByRole("button", { name: /^增加：/ })
      .first()
      .click();
    await student
      .getByRole("button", { name: /^减少：/ })
      .first()
      .click();
    await student.reload();
    await student
      .getByRole("button", { name: "提交订单", exact: true })
      .waitFor();
    assert.equal(
      (await data(await studentApi.get("shoppingCart/list")))[0].number,
      1,
    );
    await student
      .getByPlaceholder("例如：少放辣椒")
      .fill("学生 Web 自取验收，请核对订单号");
    await student
      .getByRole("button", { name: "提交订单", exact: true })
      .click();
    await student.locator(".order-card").first().waitFor();
    const orderId = await student
      .locator(".order-card")
      .first()
      .getAttribute("data-order-id");
    let order = await data(await studentApi.get("order/" + orderId));
    assert.equal(order.deliveryType, 1);
    assert.equal(Number(order.deliveryFee), 0);
    assert.equal(order.status, 1);
    assert.equal(
      order.amount,
      order.orderDetails.reduce(
        (sum, line) => sum + Number(line.amount) * line.number,
        0,
      ),
    );
    assert.equal(
      (await data(await studentApi.get("shoppingCart/list"))).length,
      0,
    );
    await student
      .getByRole("button", { name: "钱包支付", exact: true })
      .click();
    await student.getByRole("alert").filter({ hasText: "余额不足" }).waitFor();
    assert.equal(
      Number((await data(await studentApi.get("payment/balance"))).balance),
      0,
    );
    assert.equal(
      (await data(await studentApi.get("order/" + orderId))).status,
      1,
    );
    pass("选餐、数量增减、购物车持久化、服务端定价和余额不足保护");
    await data(
      await admin.post("/payment/adjust", {
        data: {
          userId: user.id,
          balance: 1000,
          requestId: "student-web-" + Date.now(),
          reason: "学生 Web 独立测试账号验收余额",
        },
      }),
    );
    await student
      .getByRole("button", { name: "钱包支付", exact: true })
      .click();
    await waitFor(
      async () =>
        (await data(await studentApi.get("order/" + orderId))).status >= 2,
      "付款后状态未更新",
    );
    await data(await studentApi.post("payment/balance", { data: { orderId } }));
    const wallet = await data(await studentApi.get("payment/balance"));
    assert.equal(Number(wallet.balance), 1000 - Number(order.amount) / 100);
    const ledger = await data(await studentApi.get("payment/records"));
    assert.equal(
      ledger.filter((r) => String(r.order_id) === orderId && r.type === 2)
        .length,
      1,
    );
    pass("钱包真实扣款、重复支付幂等、只生成一笔扣款流水");
    // 第三步：商家 Web 接单、出餐、核验订单号后完成自取。
    await merchant.goto("http://127.0.0.1:3001/order");
    await merchant.getByPlaceholder("搜索订单号").fill(orderId);
    await merchant.getByRole("button", { name: "查询", exact: true }).click();
    let row = merchant
      .locator(".el-table__row")
      .filter({ hasText: orderId })
      .first();
    await row.waitFor();
    order = await data(await studentApi.get("order/" + orderId));
    if (order.status === 2)
      await row.getByRole("button", { name: "接单", exact: true }).click();
    await waitFor(
      async () =>
        (await data(await studentApi.get("order/" + orderId))).status === 3,
      "商家未接单",
    );
    await row.getByRole("button", { name: "出餐完成", exact: true }).click();
    await waitFor(
      async () =>
        (await data(await studentApi.get("order/" + orderId))).status === 4,
      "商家未出餐",
    );
    await student.bringToFront();
    await student
      .getByRole("button", { name: "刷新订单", exact: true })
      .click();
    await student
      .getByText("餐已做好，请到窗口取餐", { exact: true })
      .waitFor();
    assert.equal(await student.locator(".pickup b").textContent(), orderId);
    await student.screenshot({
      path: path.join(out, "04-ready-for-pickup.png"),
      fullPage: true,
    });
    await merchant.bringToFront();
    await row.getByRole("button", { name: "确认已取餐", exact: true }).click();
    await merchant
      .getByRole("button", { name: "已交餐，确认完成", exact: true })
      .click();
    await waitFor(
      async () =>
        (await data(await studentApi.get("order/" + orderId))).status === 5,
      "自取未完成",
    );
    await student.bringToFront();
    // 不手动刷新，验证学生订单页自动同步。
    await student
      .getByText("已完成自取，祝用餐愉快。", { exact: true })
      .waitFor({ timeout: 25000 });
    await student.screenshot({
      path: path.join(out, "05-completed.png"),
      fullPage: true,
    });
    pass("商家 Web 接单、出餐、核对取餐和学生自动同步完成状态");
    await student
      .getByRole("button", { name: "我的钱包", exact: true })
      .click();
    await student.getByText("钱包支付", { exact: true }).waitFor();
    assert.equal(errors.length, 0, errors.join("\n"));
    pass("钱包页面展示真实流水，学生页面无未捕获脚本错误");
    // 第四步：取消未付款订单不扣款，权限不足不清除合法登录状态。
    await student.getByRole("button", { name: "选餐", exact: true }).click();
    await student
      .getByRole("button", { name: /^加入购物车：/ })
      .first()
      .click();
    await student
      .getByRole("button", { name: "提交订单", exact: true })
      .click();
    const cancelButton = student
      .getByRole("button", { name: "取消订单", exact: true })
      .first();
    await cancelButton.waitFor();
    const cancelledId = await student
      .locator(".order-card")
      .first()
      .getAttribute("data-order-id");
    await cancelButton.click();
    await waitFor(
      async () =>
        (await data(await studentApi.get("order/" + cancelledId))).status === 6,
      "取消订单未生效",
    );
    assert.equal(
      Number((await data(await studentApi.get("payment/balance"))).balance),
      Number(wallet.balance),
    );
    const denied = await student.evaluate(async () => {
      const { api, session } = await import("/src/api.js");
      const before = session.get();
      try {
        await api("/employee/page?page=1&pageSize=10");
        return false;
      } catch {
        return before === session.get();
      }
    });
    assert.equal(denied, true);
    await student
      .getByRole("button", { name: "退出登录", exact: true })
      .waitFor();
    pass("未付款取消不扣款、403 拒绝越权并保留正常学生登录");
    // 第五步：通过真实商家网页拒单，核对自动退款和重复处理保护。
    async function paidFixture() {
      await data(await studentApi.post('shoppingCart/add', { data: { dishId: order.orderDetails[0].dishId } }));
      const created = await data(await studentApi.post('order/submit', { data: { deliveryType: 1, orderType: 1, remark: '拒单与批量接单验收' } }));
      await data(await studentApi.post('payment/balance', { data: { orderId: created.id } }));
      return created.id;
    }
    const refundedId = await paidFixture();
    await merchant.goto('http://127.0.0.1:3001/order');
    await merchant.getByPlaceholder('搜索订单号').fill(refundedId);
    await merchant.getByRole('button', {name:'查询', exact:true}).click();
    const refundRow = merchant.locator('.el-table__row').filter({hasText:refundedId}).first();
    await refundRow.getByRole('button', {name:'拒单', exact:true}).click();
    await merchant.getByRole('button', {name:'确认拒单并退款', exact:true}).click();
    await waitFor(async () => (await data(await studentApi.get('order/'+refundedId))).status===6, '拒单未生效');
    await data(await context.request.put('http://127.0.0.1:3001/api/order', {data:{id:refundedId,status:6}}));
    assert.equal(Number((await data(await studentApi.get('payment/balance'))).balance), Number(wallet.balance));
    const refunds = await data(await studentApi.get('payment/records'));
    assert.equal(refunds.filter(r=>String(r.order_id)===refundedId && r.type===3).length,1);
    pass('商家网页拒单后自动原额退款，重复处理只退一次');
    const batchIds = [await paidFixture(), await paidFixture()];
    await merchant.goto('http://127.0.0.1:3001/order');
    for (const id of batchIds) {
      await merchant.locator('.el-table__row').filter({hasText:id}).locator('.el-checkbox').click();
    }
    await merchant.getByRole('button', {name:'批量接单',exact:true}).click();
    await waitFor(async () => (await Promise.all(batchIds.map(async id=>(await data(await studentApi.get('order/'+id))).status))).every(s=>s===3), '批量接单状态未更新');
    pass('商家网页批量接单仅处理所选订单，订单进入制作中');
    for (const id of batchIds) {
      await data(await context.request.put('http://127.0.0.1:3001/api/order', {data:{id,status:6}}));
    }
    assert.equal(Number((await data(await studentApi.get('payment/balance'))).balance), Number(wallet.balance));
    fs.writeFileSync(
      path.join(out, "report.json"),
      JSON.stringify(
        {
          verifiedAt: new Date().toISOString(),
          database: config.database,
          orderId,
          balance: wallet.balance,
          results,
        },
        null,
        2,
      ),
    );
    await studentApi.dispose();
  } catch (error) {
    await student
      .screenshot({ path: path.join(out, "failure.png"), fullPage: true })
      .catch(() => {});
    console.error("FAIL " + error.message);
    throw error;
  } finally {
    await browser.close();
    await admin.dispose();
  }
}
main().catch(() => {
  process.exitCode = 1;
});
