// 仅用于独立验收库。会创建测试账号与订单，并调整这些订单的出餐时间。
const assert = require("node:assert/strict");
const { chromium, request } = require("../.local/browser-tests/node_modules/playwright");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs");
const path = require("node:path");
const { randomUUID } = require("node:crypto");

const root = path.resolve(__dirname, "..");
const demo = JSON.parse(fs.readFileSync(path.join(root, ".local/defense-demo.json"), "utf8"));
const db = JSON.parse(fs.readFileSync(path.join(root, ".local/runtime.json"), "utf8").replace(/^\uFEFF/,""));
assert.equal(db.database, demo.database);
assert.match(db.database, /^campus_repair_\d{8}$/);
assert.equal(process.env.CAMPUS_TEST_DATABASE, db.database, "请显式指定独立测试库");
const out = path.join(root, ".local/campus-verification");
fs.mkdirSync(out, {recursive:true});
const sleep = ms => new Promise(resolve=>setTimeout(resolve,ms));
const sql = statement => execFileSync("python.exe", ["-X", "utf8", "-c",
  "import runpy,sys; m=runpy.run_path('scripts/prepare-local-db.py'); print(m['query'](sys.argv[1],m['DB']))",statement],
  {cwd:root,encoding:"utf8"}).trim();
const url = "http://127.0.0.1:";
const account = (role,index = 0) => demo.accounts.filter(a=>a.role===role)[index];
const api = token => request.newContext({baseURL:url+"8080",extraHTTPHeaders:token ? {Authorization:"Bearer "+token} : {}});
const btn = (page,name) => page.getByRole("button",{name,exact:true});
const snap = async (page,name) => {
  await page.waitForTimeout(500);
  await page.screenshot({path:path.join(out,name+".png"),animations:"disabled"});
};
async function expectResult(promise,ok = true) {
  const response = await promise;
  const data = await response.json();
  assert.equal(data.code,ok ? 1 : 0,response.url()+" "+data.msg);
  return data.data;
}
async function staff(role,index = 0) {
  const client=await api();
  await expectResult(client.post("/employee/login",{data:account(role,index)}));
  return client;
}
const errors = [];
async function open(browser,role,login) {
  const page = await browser.newPage({viewport:{width:1440,height:900}});
  page.setDefaultTimeout(9000);
  page.on("pageerror", e => errors.push(e.message));
  page.on("dialog", d=>d.accept());
  page.on("response",r=>{ if(r.status()>=400)errors.push(r.status()+" "+r.url()); });
  const student = role==="student";
  await page.goto(url+({admin:3000,merchant:3001,student:3002}[role]));
  if (student) {
    await page.getByLabel(/^手机号/).fill(login.phone);
    await page.getByLabel("密码",{exact:true}).fill(login.password);
    await btn(page,"登录").click();
    await page.getByLabel("食堂",{exact:true}).selectOption(demo.canteenId);
    await page.getByLabel("窗口",{exact:true}).selectOption(demo.shops[0].id);
    await page.locator(".food").first().waitFor();
  } else {
    await page.getByPlaceholder("请输入账号").fill(login.username);
    await page.getByPlaceholder("请输入密码").fill(login.password);
    await btn(page,"登 录").click();
    await page.waitForURL("**/dashboard");
  }
  await page.waitForLoadState("networkidle");
  return page;
}

async function main(browser) {
  const admin=await staff("admin"), merchant=await staff("merchant"), other=await staff("merchant",1);
  const anon=await api();
  const stamp = Date.now().toString().slice(-8);
  const person={studentNo:"08"+stamp,phone:"193"+stamp,password:randomUUID()};
  const student=await expectResult(anon.post("/userAuth/register",{data:person}));
  const user=await api(student.token);
  const second=await api((await expectResult(anon.post("/userAuth/login",{data:account("student")}))).token);
  const uid=student.user.id;
  assert.match(uid,/^\d+$/);
  await expectResult(admin.post("/payment/adjust",{data:{userId:uid,balance:300,expectedBalance:0,requestId:randomUUID(),reason:"独立流程验收"}}));
  assert.equal(sql("SELECT COUNT(*) FROM user WHERE id="+uid),"1");
  for (const c of [user,merchant]) assert.equal((await c.get("/merchant-accounts")).status(),403);
  for (const c of [admin,merchant]) assert.equal((await c.post("/ai/chat",{data:{message:"米饭"}})).status(),403);
  assert.equal((await anon.get("/merchant-accounts")).status(),401);
  const a=await open(browser,"admin",account("admin"));
  await snap(a,"admin");
  await a.goto(url+"3000/merchant");
  await a.locator(".merchant-accounts .el-table__row").first().waitFor();
  await a.getByPlaceholder("窗口、登录名、联系人或手机号").fill("答辩演示食堂");
  await btn(a,"查询").click();
  await snap(a,"accounts");
  await a.getByPlaceholder("窗口、登录名、联系人或手机号").fill("");
  await btn(a,"查询").click();
  await btn(a,"新增商家").click();
  const dialog=a.getByRole("dialog",{name:"新增商家"});
  await dialog.locator(".el-select").click();
  await a.locator(".el-select-dropdown__item").filter({hasText:"答辩演示食堂"}).last().click();
  const details = ["校园验收窗口"+stamp,"T"+stamp,"测试联系人",person.phone,"check"+stamp,randomUUID()];
  const fields=dialog.locator(".el-form-item:not(:first-child) input");
  for(let i=0;i<details.length;i++) await fields.nth(i).fill(details[i]);
  const create=a.waitForResponse(r=>r.url().endsWith("/merchant-accounts") && r.request().method()==="POST");
  await btn(dialog,"保存").click();
  await expectResult(create);
  await dialog.waitFor({state:"hidden"});
  const search = async ()=>(await expectResult(admin.get("/merchant-accounts?query="+details[4]))).records[0];
  const shop=await search();
  assert.equal(shop.name,details[0]);
  assert.equal(shop.password,undefined);
  const endpoint="/merchant-accounts/"+shop.merchantId;
  const client=await api();
  const login = () => client.post("/employee/login",{data:{username:details[4],password:details[5]}});
  const first=await expectResult(login());
  assert.equal(first.role,"merchant");
  assert.equal(String(first.merchantId),shop.merchantId);
  await expectResult(admin.put(endpoint,{data:{...shop,contact:"更新联系人"}}));
  assert.equal((await search()).contact,"更新联系人");
  await expectResult(admin.put(endpoint+"/status",{data:{enabled:false}}));
  assert.equal((await client.get("/order/page")).status(),401);
  await expectResult(login(),false);
  await expectResult(admin.put(endpoint+"/status",{data:{enabled:true,open:true}}));
  await expectResult(login());
  const newSecret=randomUUID();
  await expectResult(admin.put(endpoint+"/password",{data:{password:newSecret}}));
  assert.equal((await client.get("/order/page")).status(),401);
  await expectResult(login(),false);
  details[5]=newSecret;
  await expectResult(login());
  const free=(await expectResult(admin.get("/merchant-accounts?state=unbound"))).records[0];
  if(free) {
    const bind={...free,username:"bind"+stamp,phone:person.phone,contact:"验收联系人",password:randomUUID(),windowNumber:"B"+stamp};
    await expectResult(admin.post("/merchant-accounts",{data:bind}));
    await expectResult(admin.post("/merchant-accounts",{data:{...bind,username:"again"+stamp}}),false);
  }
  console.log("PASS 账号创建、编辑、启停、重置密码、会话失效、权限与重复绑定保护");
  await a.goto(url+"3000/forum");
  await a.locator(".forum-admin-filters").waitFor();
  const positions=await a.locator(".forum-admin-filters input,.forum-admin-filters select").evaluateAll(all=>all.map(x=>x.getBoundingClientRect().top));
  assert.equal(positions.length,4);
  assert(Math.max(...positions)-Math.min(...positions)<3);
  await snap(a,"forum");
  console.log("PASS 论坛搜索与三个筛选位于同一行");
  const s=await open(browser,"student",person);
  await snap(s,"menu");
  await btn(s,"米饭").click();
  assert.equal(await s.locator(".food").count(),2);
  await btn(s,"智能点餐").click();
  await s.getByLabel("点餐偏好").fill("想吃牛肉面，20元以内");
  await btn(s,"发送").click();
  await s.getByText(/本地菜单匹配|AI 解析偏好/).waitFor();
  await snap(s,"assistant");
  await s.locator(".suggestions button").filter({hasText:"红烧牛肉面"}).first().click();
  await s.locator(".food h3").filter({hasText:"红烧牛肉面"}).waitFor();
  assert.equal(await s.getByLabel("窗口",{exact:true}).inputValue(),demo.shops[1].id);
  assert.equal((await expectResult(user.get("/ai/history"))).length,2);
  const cheap=await expectResult(user.post("/ai/chat",{data:{message:"15元以内，清淡不辣"}}));
  assert(cheap.dishes.length && cheap.dishes.every(d=>Number(d.price)<=1500&&!d.name.includes("宫保")));
  console.log("PASS 真实在售菜品推荐、口味预算、会话和跨窗口定位");
  const createOrder=async state=>{
    await expectResult(user.post("/shoppingCart/add",{data:{dishId:demo.shops[0].dishIds[0]}}));
    const id=(await expectResult(user.post("/order/submit",{data:{deliveryType:1,orderType:1,remark:"独立验收 "+stamp}}))).id;
    assert.match(id,/^\d+$/);
    await expectResult(user.post("/payment/balance",{data:{orderId:id}}));
    for(let status=3;status<=state;status++)await expectResult(merchant.put("/order",{data:{id,status}}));
    return id;
  };
  const order=id=>expectResult(user.get("/order/"+id));
  const collect=(client,id)=>client.put("/order/pickup/"+id);
  const refund=(client,id)=>client.post("/payment/refund/"+id,{data:{reason:"双方协商取消"}});
  const initial=Number(sql("SELECT exp FROM user WHERE id="+uid));
  const overdue=await createOrder(4);
  const early=await createOrder(4);
  sql("UPDATE orders SET completed_time=DATE_SUB(NOW(),INTERVAL IF(id="+overdue+",241,238) MINUTE) WHERE id IN ("+overdue+","+early+") AND user_id="+uid+" AND status=4");
  await expectResult(merchant.put("/order",{data:{id:early,status:5}}),false);
  assert.equal((await collect(merchant,early)).status(),403);
  await expectResult(collect(second,early),false);
  await expectResult(refund(other,early),false);
  await expectResult(admin.put("/merchant-accounts/"+demo.shops[0].id+"/status",{data:{enabled:false}}),false);
  const m=await open(browser,"merchant",account("merchant"));
  await snap(m,"merchant");
  await m.goto(url+"3001/order");
  await m.getByPlaceholder("搜索订单号").fill(early);
  await btn(m,"查询").click();
  const row=m.locator(".el-table__row").filter({hasText:early}).first();
  await row.waitFor();
  await snap(m,"refund");
  for(let i=0;i<37 && (await order(overdue)).status===4;i++)await sleep(1000);
  assert.equal((await order(overdue)).status,5);
  assert.equal((await order(early)).status,4);
  await expectResult(collect(user,overdue));
  await expectResult(refund(merchant,overdue),false);
  assert.equal(Number(sql("SELECT exp FROM user WHERE id="+uid)),initial+10);
  console.log("PASS 到时完成、未满四小时不完成、重复确认仅加一次经验、他人不能确认或退款");
  await btn(row,"退款并取消订单").click();
  await m.getByPlaceholder("请填写退款原因，学生可见").fill("双方协商取消");
  const response=m.waitForResponse(r=>r.url().endsWith("/payment/refund/"+early));
  await btn(m,"确认退款并取消").click();
  await expectResult(response);
  await expectResult(refund(merchant,early));
  await expectResult(collect(user,early),false);
  assert.equal((await order(early)).status,6);
  assert.equal(sql("SELECT count(*) FROM balance_record WHERE type=3 AND order_id="+early),"1");
  for(const status of [2,3]) {
    const id=await createOrder(status);
    await expectResult(user.put("/order/cancel/"+id),false);
    await expectResult(collect(user,id),false);
    await expectResult(refund(merchant,id));
    assert.equal((await order(id)).status,6);
  }
  assert.equal(Number((await expectResult(user.get("/payment/balance"))).balance),284);
  await btn(s,"我的订单").click();
  await s.getByText(/已退回钱包.*双方协商取消/).first().waitFor();
  await snap(s,"orders");
  const race=await createOrder(4);
  const result=await Promise.all([collect(user,race),refund(merchant,race)]);
  const codes=await Promise.all(result.map(async r=>(await r.json()).code));
  assert.equal(codes[0]+codes[1],1);
  const complete=(await order(race)).status===5;
  assert.equal(Number((await expectResult(user.get("/payment/balance"))).balance),complete?268:284);
  assert.equal(Number(sql("SELECT exp FROM user WHERE id="+uid)),initial+(complete?20:10));
  assert.deepEqual(errors,[]);
  console.log("PASS 三阶段退款、流水幂等、退款和取餐并发互斥，浏览器无异常");
}
(async()=>{
  const browser = await chromium.launch({channel:"msedge",headless:true});
  try {await main(browser);}
  catch(e) {
    for (const [i,c] of browser.contexts().entries()) await snap(c.pages()[0],"failure-"+i).catch(()=>{});
    throw e;
  } finally { await browser.close(); }
})().catch(e=>{console.error(e.message);process.exitCode=1});
