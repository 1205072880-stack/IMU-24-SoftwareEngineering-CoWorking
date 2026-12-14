/* End to end coupon checks against the configured local demonstration database. */
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const { randomUUID } = require("node:crypto");
const { spawnSync } = require("node:child_process");
const { chromium, request } = require("../.local/browser-tests/node_modules/playwright");
const AxeBuilder = require("../.local/browser-tests/node_modules/@axe-core/playwright").default;

const repo = path.resolve(__dirname, "..");
const local = (...segments) => path.join(repo, ".local", ...segments);
const read = (name) => JSON.parse(fs.readFileSync(local(name), "utf8").replace(/^\uFEFF/, ""));
const config = read("runtime.json");
const demo = read("defense-demo.json");
assert.match(config.database, /^campus_repair_\d{8}$/);
assert.equal(config.database, demo.database);

const origins = { admin: "http://127.0.0.1:3000", merchant: "http://127.0.0.1:3001", student: "http://127.0.0.1:3002" };
const url = (role, route) => origins[role] + "/api" + route;
const center = "/student/coupons";
const marketing = "/marketing/coupons";
const stamp = "验收券 " + Date.now().toString(36);
const outputs = local("coupons-verification");
fs.mkdirSync(outputs, { recursive: true });
const passed = [];
const errors = [];
const campaigns = new Set();
const pending = new Map();
const clients = [];
const savedNames = new Set();
const account = (role, index = 0) => demo.accounts.filter((a) => a.role === role)[index];
const button = (scope, name) => scope.getByRole("button", { name, exact: true });
const capture = (page, name) => page.screenshot({ path: path.join(outputs, name + ".png"), animations: "disabled" });

function pass(message) {
  passed.push(message);
  console.log("PASS " + message);
}
async function success(promise) {
  const response = await promise;
  const body = await response.json();
  assert.equal(response.status(), 200, response.url() + ": " + body.msg);
  assert.equal(body.code, 1, response.url() + ": " + body.msg);
  return body.data;
}
async function failure(promise, pattern, status = 200) {
  const response = await promise;
  const body = await response.json();
  assert.equal(response.status(), status, response.url() + ": " + body.msg);
  assert.equal(body.code, 0);
  assert.match(body.msg, pattern);
}
function formatLocal(date) {
  return new Date(date.getTime() - date.getTimezoneOffset() * 60000).toISOString().slice(0, 19).replace("T", " ");
}
function draft(name, properties = {}) {
  return {
    name: stamp + " " + name, description: "本机优惠券验收用，测试结束后下架。", method: "fixed", value: 100,
    minCents: 0, totalCount: 4, perUser: 1, claimStart: formatLocal(new Date(Date.now() - 3600000)),
    claimEnd: formatLocal(new Date(Date.now() + 86400000)), validDays: 2, audience: "all", stackable: true,
    scopes: {}, ...properties,
  };
}
function client(gateway, auth) {
  return request.newContext({ baseURL: origins[gateway], extraHTTPHeaders: auth ? { Authorization: "Bearer " + auth } : {} })
    .then((context) => { clients.push(context); return context; });
}
async function register(offset) {
  const anonymous = await client("student");
  const phone = "194" + (Date.now() + offset).toString().slice(-8);
  const password = "Coupon-local-" + randomUUID();
  const { token, user } = await success(anonymous.post("/api/userAuth/register", { data: { phone, password, studentNo:"08"+phone.slice(-8) } }));
  return { phone, password, id: user.id, api: await client("student", token) };
}
const claim = (student, id, key = randomUUID()) => student.api.post("/api" + center + "/" + id + "/claim", { data: { requestKey: key } });
const quote = (student, automatic = true, ticketIds = []) =>
  success(student.api.post("/api" + center + "/quote", { data: { automatic, ticketIds } }));
const info = (student, id) => success(student.api.get("/api/order/" + id));
const balance = async (student) => Number((await success(student.api.get("/api/payment/balance"))).balance);
const pay = (student, order) => student.api.post("/api/payment/balance", { data: { orderId: order } });
const cartAdd = (student, dishId, times = 1) => {
  return (async () => {
    for (let index = 0; index < times; index++) await success(student.api.post("/api/shoppingCart/add", { data: { dishId } }));
  })();
};
const mutate = (staff, role, id, action, reason = "") =>
  staff.post(url(role, marketing + "/" + id + "/action"), { data: { action, reason } });
async function create(staff, role, data, publish = true) {
  const campaign = await success(staff.post(url(role, marketing), { data }));
  campaigns.add(campaign.id);
  if (publish) await success(mutate(staff, role, campaign.id, "publish"));
  return campaign;
}
async function submit(student, ids, expected, checkoutRequestId = randomUUID()) {
  const order = await success(student.api.post("/api/order/submit", {
    data: { deliveryType: 1, orderType: 1, couponTicketIds: ids, expectedPayableCents: expected, checkoutRequestId },
  }));
  pending.set(order.id, student);
  return order;
}
async function assertState(student, ticket, state) {
  const result = await success(student.api.get("/api" + center + "/pack", { params: { state, size: 50 } }));
  assert.equal(result.items.find((item) => item.id === ticket)?.state, state);
}
async function session(page, role, name) {
  await page.goto(origins[role] + "/login?redirect=/coupons");
  await page.getByPlaceholder("请输入账号").fill(name.username);
  await page.getByPlaceholder("请输入密码").fill(name.password);
  await button(page, "登 录").click();
  await page.waitForURL(origins[role] + "/coupons");
}
async function studentLogin(page, student) {
  await page.goto(origins.student);
  await page.getByLabel(/^手机号/).fill(student.phone);
  await page.getByLabel("密码", { exact: true }).fill(student.password);
  await button(page, "登录").click();
  await page.getByRole("button", { name: "领券中心", exact: true }).first().waitFor();
}
function row(page, name) {
  return page.locator(".coupon-campaigns .el-table__row").filter({ hasText: name });
}
async function uiPublish(page, name, type, amount, min) {
  await button(page, "新建优惠券").click();
  const dialog = page.getByRole("dialog", { name: "新建优惠券" });
  await dialog.getByLabel("活动名称").fill(name);
  await dialog.getByLabel("使用说明").fill("本机演示验收。");
  await dialog.getByLabel("优惠方式").selectOption(type);
  savedNames.add(name);
  await dialog.getByLabel(type === "rate" ? "折扣（折）" : "优惠金额（元）").fill(amount);
  if (min) await dialog.getByLabel("最低消费（元）").fill(min);
  await dialog.getByLabel("允许与另一主体的可叠加券合用").check();
  await button(dialog, "保存草稿").click();
  await dialog.waitFor({ state: "hidden" });
  await button(row(page, name), "发布").click();
  const publish = page.getByRole("dialog", { name: "发布活动" });
  await button(publish, "确认发布活动").click();
  await publish.waitFor({ state: "hidden" });
  await row(page, name).getByText("发放中", { exact: true }).waitFor();
}
async function poll(test, message, until = 37000) {
  const end = Date.now() + until;
  do {
    if (await test()) return;
    await new Promise(resolve => setTimeout(resolve, 400));
  } while (Date.now() < end);
  throw new Error(message);
}
function markDeadline(id) {
  assert.match(String(id), /^\d+$/);
  const mysql = config.mysqlExecutable || "C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe";
  const result = spawnSync(mysql, ["--host=127.0.0.1", "--user=" + config.username, config.database], {
    input: "UPDATE coupon_checkout SET deadline=NOW()-INTERVAL 1 SECOND WHERE order_id=" + id + ";",
    encoding: "utf8", env: { ...process.env, MYSQL_PWD: config.password }, windowsHide: true,
  });
  assert.equal(result.status, 0, "could not advance the test order deadline");
}

async function main() {
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  let adminContext, merchantContext;
    try {
    adminContext = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    merchantContext = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const studentContext = await browser.newContext({ viewport: { width: 1440, height: 900 } });
    const [admin, merchant, studentPage] = await Promise.all([adminContext.newPage(), merchantContext.newPage(), studentContext.newPage()]);
    for (const page of [admin, merchant, studentPage]) {
      page.setDefaultTimeout(12000);
      page.on("pageerror", error => errors.push(error.message));
    }
    await Promise.all([session(admin,"admin",account("admin")), session(merchant,"merchant",account("merchant"))]);
    const aa = adminContext.request;
    const ma = merchantContext.request;
    const other = await client("merchant");
    await success(other.post("/api/employee/login", { data: { username: account("merchant",1).username, password: account("merchant",1).password } }));
    const initial = await success(aa.get(url("admin", marketing + "/stats")));
    assert.equal(initial.trend.length, 14);
    assert.match(initial.trend[0].day, /^\d{4}-\d{2}-\d{2}$/);
    const [student, rival, poor] = await Promise.all([register(0), register(27), register(59)]);
    const catalog = await success(student.api.get("/api/dish/list?merchantId=" + demo.shops[0].id));
    const chicken = catalog.find(item => item.name.includes("宫保鸡丁饭"));
    const eggs = catalog.find(item => item.name.includes("番茄鸡蛋饭"));
    assert(chicken && eggs);
    await failure(student.api.get("/api" + marketing), /管理权限/,403);
    await failure(ma.get(url("merchant",center + "/center")), /学生账号/,403);

    const names = { platform: stamp + " 平台满减", merchant: stamp + " 商家八折" };
    await uiPublish(admin, names.platform, "threshold", "5", "30");
    await uiPublish(merchant, names.merchant, "rate", "8");
    const lookup = async (api, role, name) => {
      const data = await success(api.get(url(role,marketing), { params: { q: name } }));
      const entry = data.items.find(item => item.name === name);
      assert(entry);
      campaigns.add(entry.id);
      return entry;
    };
    const platform = await lookup(aa,"admin",names.platform);
    const shop = await lookup(ma,"merchant",names.merchant);
    assert.equal(platform.issuer,"platform");
    assert.equal(shop.merchantId,demo.shops[0].id);
    await failure(other.get("/api" + marketing + "/" + shop.id),/无权/);
    await failure(ma.post(url("merchant",marketing + "/" + platform.id + "/grant"),{data:{userId:student.id,requestKey:randomUUID()}}),/无权/,403);
    await failure(ma.put(url("merchant",marketing + "/" + shop.id),{ data:draft("非法编辑",{version:shop.version}) }),/仅草稿或未开始/);
    await capture(admin,"admin-marketing");
    await capture(merchant,"merchant-marketing");
    const scheduledDraft = draft("未来活动",{claimStart:formatLocal(new Date(Date.now()+3600000))});
    const scheduled = await create(ma,"merchant",scheduledDraft);
    const latestScheduled = await success(ma.get(url("merchant",marketing+"/"+scheduled.id)));
    const editedScheduled = await success(ma.put(url("merchant",marketing+"/"+scheduled.id),{data:{
      ...scheduledDraft,version:latestScheduled.version,value:225,
    }}));
    assert.equal(editedScheduled.value,225);
    assert.equal(editedScheduled.activity,"upcoming");
    pass("真实后台建券发布、可编辑未开始活动、规则及商家归属隔离，真实统计可读");

    const restricted = await create(aa,"admin",draft("指定学生",{audience:"targeted",scopes:{student:[student.id]},value:175}));
    const grantRequest = { userId:student.id, requestKey:randomUUID() };
    const grant = await success(aa.post(url("admin",marketing+"/"+restricted.id+"/grant"),{data:grantRequest}));
    assert.equal((await success(aa.post(url("admin",marketing+"/"+restricted.id+"/grant"),{data:grantRequest}))).id,grant.id);
    assert.equal(grant.campaign.scopes.student,undefined);
    const visibleToRival = await success(rival.api.get("/api"+center+"/center",{params:{size:50}}));
    assert(!visibleToRival.items.some(c=>c.id===restricted.id));
    await failure(claim(rival,restricted.id),/适用人群/);

    const stock = await create(aa,"admin",draft("并发库存",{totalCount:1}));
    const outcomes = await Promise.all([claim(student,stock.id),claim(rival,stock.id),claim(poor,stock.id)]);
    const bodies = await Promise.all(outcomes.map(outcome=>outcome.json()));
    assert.equal(bodies.filter(body=>body.code===1).length,1);
    assert.equal((await success(aa.get(url("admin",marketing+"/"+stock.id)))).issuedCount,1);
    const retry = await create(aa,"admin",draft("同人重试",{perUser:2,value:20}));
    const sameKey = randomUUID();
    const copies = await Promise.all([claim(student,retry.id,sameKey).then(success),claim(student,retry.id,sameKey).then(success)]);
    assert.equal(copies[0].id,copies[1].id);
    await success(claim(student,retry.id));
    await failure(claim(student,retry.id),/每人限领/);
    pass("定向券保护学生名单，定向发放幂等，同一活动并发库存和限领准确");

    await studentLogin(studentPage,student);
    await studentPage.getByLabel("食堂",{exact:true}).selectOption(demo.canteenId);
    await studentPage.getByLabel("窗口",{exact:true}).selectOption(demo.shops[0].id);
    await studentPage.locator(".coupon-window-offers").getByText(names.merchant,{exact:true}).waitFor();
    await studentPage.getByRole("button",{name:"领券中心",exact:true}).first().click();
    const pCard = studentPage.locator(".coupon-ticket").filter({hasText:names.platform});
    const mCard = studentPage.locator(".coupon-ticket").filter({hasText:names.merchant});
    await button(pCard,"立即领取").click();
    await button(pCard,"已领取").waitFor();
    await button(mCard,"立即领取").click();
    await button(mCard,"已领取").waitFor();
    await capture(studentPage,"student-coupon-center");
    const axe = await new AxeBuilder({ page:studentPage }).include(".student-coupons").withTags(["wcag2a","wcag2aa","wcag21aa"]).analyze();
    assert.deepEqual(axe.violations.map(item=>[item.id,item.nodes.map(node=>node.target)]),[]);
    await button(studentPage,"我的卡包").click();
    await studentPage.locator(".coupon-ticket").filter({hasText:names.platform}).getByRole("button",{name:"立即使用"}).waitFor();
    await capture(studentPage,"student-card-pack");
    const pack = (await success(student.api.get("/api"+center+"/pack",{params:{size:50}}))).items;
    const pId = pack.find(ticket=>ticket.campaign.id===platform.id).id;
    const mId = pack.find(ticket=>ticket.campaign.id===shop.id).id;
    const wrongShop=await create(other,"merchant",draft("其他窗口",{value:400}));
    const wrongId=(await success(claim(student,wrongShop.id))).id;
    await success(mutate(ma,"merchant",shop.id,"pause"));
    await failure(claim(rival,shop.id),/未开放/);
    await cartAdd(student,chicken.id);
    const single = await quote(student);
    assert.match(single.options.find(item=>item.ticket.id===pId).reason,/再消费/);
    assert.match(single.options.find(item=>item.ticket.id===wrongId).reason,/不适用/);
    await cartAdd(student,chicken.id);
    const best=await quote(student);
    assert.equal(Number(best.selected.platformCents),500);
    assert.equal(Number(best.selected.merchantCents),540);
    assert.equal(Number(best.selected.payableCents),2160);
    assert.equal(Number((await quote(student,false,[])).selected.payableCents),3200);
    const newUser = await create(aa,"admin",draft("首单",{audience:"new",value:125,stackable:false}));
    const newTicket = await success(claim(student,newUser.id));
    assert.match((await quote(student,false,[newTicket.id,mId])).selectionError,/未同时允许/);
    pass("学生浏览和领取，窗口券限制准确，暂停不影响已领券，叠加与手动不使用试算准确");

    await success(aa.post(url("admin","/payment/adjust"),{data:{userId:student.id,balance:"100.00",reason:"优惠券验收",requestId:"coupons-"+stamp.replace(/[^a-z0-9-]/g,""),expectedBalance:"0.00"}}));
    await studentPage.reload();
    // The browser uses the cart already populated through the real API.
    const basket = studentPage.getByRole("complementary",{name:"购物车"});
    await studentPage.getByLabel("食堂",{exact:true}).selectOption(demo.canteenId);
    await studentPage.getByLabel("窗口",{exact:true}).selectOption(demo.shops[0].id);
    await basket.locator(".coupon-payable").getByText("¥21.60",{exact:true}).waitFor();
    await basket.locator(".coupon-checkout-trigger").click();
    const choose = studentPage.getByRole("dialog",{name:"选择订单优惠"});
    await button(choose,"不使用优惠券").click();
    await choose.getByText("¥32.00",{exact:true}).waitFor();
    await button(choose,"推荐最省").click();
    await choose.getByText("¥21.60",{exact:true}).waitFor();
    await capture(studentPage,"student-checkout");
    const dialogAxe=await new AxeBuilder({page:studentPage}).include(".coupon-dialog[open]").withTags(["wcag2a","wcag2aa","wcag21aa"]).analyze();
    assert.deepEqual(dialogAxe.violations.map(item=>[item.id,item.nodes.map(node=>node.target)]),[]);
    await button(choose,"确认优惠").click();
    await choose.waitFor({state:"hidden"});
    const response = studentPage.waitForResponse((reply)=>reply.url().endsWith("/api/order/submit")&&reply.request().method()==="POST");
    await button(studentPage,"提交订单").click();
    const result=await response;
    const body=await result.json();
    assert.equal(body.code,1,body.msg);
    const order=body.data;
    pending.set(order.id,student);
    assert.equal(Number(order.amount),2160);
    const submitted=result.request().postDataJSON();
    const repeated=await success(student.api.post("/api/order/submit",{data:submitted}));
    assert.equal(repeated.id,order.id);
    await failure(student.api.post("/api/order/submit",{data:{...submitted,couponTicketIds:[]}}),/不同的优惠券组合/);
    await assertState(student,pId,"locked");
    await cartAdd(student,chicken.id,2);
    await failure(student.api.post("/api/order/submit",{data:{couponTicketIds:[pId,mId]}}),/已被待付款订单锁定/);
    await success(student.api.delete("/api/shoppingCart/clean"));
    const payButton=button(studentPage,"钱包支付").first();
    studentPage.once("dialog",dialog=>dialog.accept());
    await payButton.click();
    await poll(async()=>Number((await info(student,order.id)).status)===2,"优惠支付状态未更新",10000);
    await success(pay(student,order.id));
    assert.equal(await balance(student),78.4);
    await assertState(student,pId,"used");
    await failure(claim(student,newUser.id),/适用人群/);
    await assertState(student,newTicket.id,"void");
    pass("浏览器结算、确认推荐、真实钱包支付、重复下单和重复付款幂等，已锁定券不能跨订单复用");

    const orderDetails=await info(student,order.id);
    const line=orderDetails.orderDetails.find(item=>item.dishId===chicken.id);
    const partialPath="/payment/refund/"+order.id+"/items";
    const partialRequest={requestKey:randomUUID(),reason:"退一份餐",quantities:{[line.id]:1}};
    await failure(other.post("/api"+partialPath,{data:partialRequest}),/无权/);
    const part=await success(ma.post(url("merchant",partialPath),{data:partialRequest}));
    assert.equal(Number(part.refundCents),1080);
    assert.equal((await success(ma.post(url("merchant",partialPath),{data:partialRequest}))).refundId,part.refundId);
    assert.equal(await balance(student),89.2);
    await assertState(student,pId,"used");
    const stats=await success(aa.get(url("admin",marketing+"/stats")));
    await Promise.all([button(admin,"刷新").click(),button(merchant,"刷新").click()]);
    const netValue = "¥" + (Number(stats.orderCents)/100).toLocaleString("zh-CN",{minimumFractionDigits:2,maximumFractionDigits:2});
    await admin.locator(".coupon-metrics article").filter({hasText:"用券订单净额"}).getByText(netValue,{exact:true}).waitFor();
    await capture(admin,"admin-marketing");
    await capture(merchant,"merchant-marketing");
    assert.equal(Number(stats.platformCents)-Number(initial.platformCents),250);
    assert.equal(Number(stats.merchantCents)-Number(initial.merchantCents),270);
    await success(ma.post(url("merchant","/payment/refund/"+order.id),{data:{reason:"返还剩余实付"}}));
    await success(ma.post(url("merchant","/payment/refund/"+order.id),{data:{reason:"返还剩余实付"}}));
    assert.equal(await balance(student),100);
    await assertState(student,pId,"available");
    await assertState(student,mId,"available");
    assert.equal(Number((await info(student,order.id)).refundAmount),2160);
    pending.delete(order.id);
    const ledger=await success(student.api.get("/api/payment/records"));
    assert.equal(ledger.filter(row=>row.order_id===order.id&&[3,5].includes(row.type)).length,2);
    pass("部分退款按原分摊退回，统计显示净额，后续全退只退余额差额并返还有效券");

    const free = await create(aa,"admin",draft("零元",{value:99999,stackable:false}));
    const freeTicket=(await success(claim(poor,free.id))).id;
    await cartAdd(poor,chicken.id);
    const zero=await submit(poor,[freeTicket],0);
    await success(pay(poor,zero.id));
    assert.equal(await balance(poor),0);
    await failure(poor.api.put("/api/order/cancel/"+zero.id),/商家/);
    await success(ma.post(url("merchant","/payment/refund/"+zero.id),{data:{reason:"零元订单协商取消"}}));
    pending.delete(zero.id);
    await assertState(poor,freeTicket,"available");

    const poorTicket=(await success(claim(poor,wrongShop.id))).id;
    await cartAdd(poor,chicken.id);
    const poorQuote=await quote(poor,false,[poorTicket]);
    assert.match(poorQuote.selectionError,/不适用/);
    const lockedCoupon = (await success(claim(poor,platform.id))).id;
    await cartAdd(poor,chicken.id);
    const failed = await submit(poor,[lockedCoupon],2700);
    await failure(pay(poor,failed.id),/余额不足/);
    assert.equal((await info(poor,failed.id)).status,6);
    await assertState(poor,lockedCoupon,"available");
    pending.delete(failed.id);

    await cartAdd(poor,chicken.id,2);
    const timed=await submit(poor,[lockedCoupon],2700);
    markDeadline(timed.id);
    await poll(async()=>Number((await info(poor,timed.id)).status)===6,"超时订单未自动关闭");
    await assertState(poor,lockedCoupon,"available");
    pending.delete(timed.id);
    pass("优惠封顶到零元可真实钱包确认，余额不足释放，超时定时任务自动取消订单");

    const voided=await create(aa,"admin",draft("作废测试",{value:100,stackable:false}));
    const voidTicket=(await success(claim(student,voided.id))).id;
    await cartAdd(student,eggs.id);
    const invalidated=await submit(student,[voidTicket],1100);
    await success(mutate(aa,"admin",voided.id,"void","验收违规作废"));
    await failure(pay(student,invalidated.id),/已作废|已取消/);
    await assertState(student,voidTicket,"void");
    pending.delete(invalidated.id);
    await success(mutate(other,"merchant",wrongShop.id,"pause"));
    await success(mutate(aa,"admin",wrongShop.id,"pause","监管暂停验收"));
    await failure(mutate(other,"merchant",wrongShop.id,"resume"),/不能恢复/);
    const logs=await success(aa.get(url("admin",marketing+"/"+wrongShop.id+"/history?kind=log")));
    assert(logs.items.some(item=>item.action==="pause"&&item.reason==="监管暂停验收"));
    assert.deepEqual(errors,[]);
    pass("作废后旧订单不可付款，监管暂停不能被商家恢复，操作日志已落库，三端无未捕获错误");
    fs.writeFileSync(path.join(outputs,"report.json"),JSON.stringify({passed},null,2));
  } finally {
    const aa = adminContext?.request;
    if (aa) {
      for (const [id,student] of pending) {
        const response=await student.api.put("/api/order/cancel/"+id).catch(()=>null);
        if (!response || (await response.json().catch(()=>({}))).code!==1) {
          await aa.post(url("admin","/payment/refund/"+id),{data:{reason:"优惠券验收清理"}}).catch(()=>{});
        }
      }
      if (savedNames.size) {
        const response=await aa.get(url("admin",marketing),{params:{q:stamp,size:50}}).catch(()=>null);
        const data = await response?.json().catch(()=>null);
        for (const item of data?.data?.items || []) if (savedNames.has(item.name)) campaigns.add(item.id);
      }
      for (const id of campaigns) await mutate(aa,"admin",id,"offline","本机验收活动结束").catch(()=>{});
    }
    await browser.close();
    await Promise.all(clients.map(context=>context.dispose()));
  }
}
main().catch(error=>{ console.error(error.stack); process.exitCode=1; });
