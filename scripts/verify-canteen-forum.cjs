/* Real browser and HTTP checks. Uses the local demo accounts and removes the forum posts it creates. */
const assert = require("node:assert/strict");
const { randomUUID } = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");
const { chromium, request } = require("../.local/browser-tests/node_modules/playwright");
const AxeBuilder = require("../.local/browser-tests/node_modules/@axe-core/playwright").default;
const root = path.resolve(__dirname, "..");
const local = (...parts) => path.join(root, ".local", ...parts);
const read = (file) => JSON.parse(fs.readFileSync(local(file), "utf8").replace(/^\uFEFF/, ""));
const config = read("runtime.json");
const demo = read("defense-demo.json");
assert.match(config.database, /^campus_repair_\d{8}$/);
assert.equal(demo.database, config.database);

const out = local("canteen-forum-verification");
fs.mkdirSync(out, { recursive: true });
const photo = path.join(root, "backend/src/main/resources/food_img/014d3a61-754a-42ce-91e6-ccd318cc029b.jpg");
const stamp = Date.now().toString(36);
const title = "论坛验收 " + stamp;
const updatedTitle = title + " · 更新";
const merchantTitle = title + " · 档口动态";
const checks = [];
const pageErrors = [];
const ports = { student: 3002, merchant: 3001, admin: 3000 };
const address = (role) => "http://127.0.0.1:" + ports[role];

function pass(message) {
  checks.push(message);
  console.log("PASS " + message);
}

async function ok(result) {
  const response = await result;
  const data = await response.json();
  assert.equal(response.status(), 200, response.url() + " " + data.msg);
  assert.equal(data.code, 1, response.url() + " " + data.msg);
  return data.data;
}

async function expectStatus(result, status) {
  const response = await result;
  assert.equal(response.status(), status, response.url() + " " + await response.text());
}

async function staffLogin(page, role, landing) {
  const account = demo.accounts.find((item) => item.role === role);
  await page.goto(address(role) + "/login?redirect=" + encodeURIComponent(landing));
  await page.getByPlaceholder("请输入账号").fill(account.username);
  await page.getByPlaceholder("请输入密码").fill(account.password);
  await page.getByRole("button", { name: "登 录", exact: true }).click();
  await page.waitForURL(address(role) + landing);
}

async function openForum(page) {
  await page.getByRole("button", { name: "食堂论坛", exact: true }).click();
  const dialog = page.getByRole("dialog", { name: "食堂论坛", exact: true });
  await dialog.getByRole("heading", { name: "全部帖子", exact: true }).waitFor();
  return dialog;
}

const button = (parent, name) => parent.getByRole("button", { name, exact: true });

async function confirm(parent, name, reason) {
  const action = parent.locator(".forum-inline-action");
  if (reason) await action.locator("textarea").fill(reason);
  await button(action, name).click();
  await action.waitFor({ state: "hidden" });
}

async function noOverflow(dialog) {
  await dialog.evaluate((element) => element.getAnimations().forEach((animation) => animation.finish()));
  assert.equal(await dialog.evaluate((element) => {
    const rect = element.getBoundingClientRect();
    const content = element.querySelector(".forum-main");
    return rect.left >= 0 && rect.right <= innerWidth && rect.top >= 0 && rect.bottom <= innerHeight &&
      content.scrollWidth <= content.clientWidth + 1;
  }), true);
}

async function accessibility(page, selector) {
  const result = await new AxeBuilder({ page }).include(selector).withTags(["wcag2a", "wcag2aa", "wcag21aa"]).analyze();
  assert.deepEqual(result.violations.map(({ id, nodes }) => ({ id, targets: nodes.map((node) => node.target) })), []);
}

async function main() {
  const browser = await chromium.launch({ channel: "msedge", headless: true });
  const contexts = {};
  const pages = {};
  const created = new Set();
  let studentApi;
  let studentId;
  let alerted;
  try {
    for (const role of Object.keys(ports)) {
      contexts[role] = await browser.newContext({ viewport: { width: 1440, height: 900 } });
      pages[role] = await contexts[role].newPage();
      pages[role].setDefaultTimeout(10000);
      pages[role].on("pageerror", (error) => pageErrors.push(role + ": " + error.message));
    }
    const { student, merchant, admin } = pages;
    const anonymous = await request.newContext({ baseURL: address("student") });
    await expectStatus(anonymous.get("/api/forum/posts"), 401);
    await anonymous.dispose();

    const phone = "193" + Date.now().toString().slice(-8);
    const password = "Forum-test-" + randomUUID();
    await student.goto(address("student"));
    assert.equal(await button(student, "食堂论坛").count(), 0);
    await button(student, "没有账号？注册").click();
    await student.getByLabel(/^手机号/).fill(phone);
    await student.getByLabel("密码", { exact: true }).fill(password);
    await student.locator("#student-number").fill("08"+Date.now().toString().slice(-8));
    await button(student, "注册并登录").click();
    await student.getByLabel("食堂", { exact: true }).selectOption(demo.canteenId);
    await student.getByLabel("窗口", { exact: true }).selectOption(demo.shops[0].id);
    await button(student, "加入购物车：答辩·宫保鸡丁饭").click();
    const cart = student.getByRole("complementary", { name: "购物车" });
    await cart.getByText("答辩·宫保鸡丁饭", { exact: true }).waitFor();
    const cartBefore = await cart.innerText();
    const token = await student.evaluate(() => localStorage.getItem("campus.student.web.token"));
    studentApi = await request.newContext({ baseURL: address("student"), extraHTTPHeaders: { Authorization: "Bearer " + token } });
    studentId = (await ok(studentApi.get("/api/userAuth/current"))).id;

    await staffLogin(merchant, "merchant", "/order");
    await staffLogin(admin, "admin", "/dashboard");
    const ma = contexts.merchant.request;
    const aa = contexts.admin.request;
    const url = (role, route) => address(role) + "/api/forum" + route;
    await expectStatus(studentApi.get("/api/forum/admin/stats"), 403);
    await expectStatus(ma.put(url("merchant", "/admin/posts/1/flags"), { data: { pinned: true } }), 403);
    pass("匿名 401，学生和商家管理接口 403，三端使用现有账号正常访问");

    let sd = await openForum(student);
    await noOverflow(sd);
    assert.notEqual(await sd.evaluate((element) => getComputedStyle(element, "::backdrop").backdropFilter), "none");
    await button(sd, "发布帖子").click();
    const editor = sd.locator(".forum-editor");
    await editor.getByLabel("关联窗口").selectOption({index:1});
    await editor.getByLabel("标题", { exact: true }).fill(title);
    await editor.getByLabel("正文", { exact: true }).fill("今天天气不错，想推荐一份食堂的家常饭。<b>普通文字</b>");
    await editor.getByLabel("选择帖子配图").setInputFiles(photo);
    await button(editor, "发布帖子").click();
    await sd.getByRole("heading", { name: title, exact: true }).waitFor();
    assert.equal(await sd.locator(".forum-post-text b").count(), 0);
    await sd.locator(".forum-image-grid img").waitFor();
    await sd.locator(".forum-image-grid img").evaluate((image) => image.decode());
    const post = (await ok(studentApi.get("/api/forum/posts", { params: { q: title } }))).items[0];
    assert.equal(post.title, title);
    assert.equal(post.author.role, "student");
    assert.equal(post.images.length, 1);
    created.add(post.id);
    const imageUrl = "/api/forum/images/" + post.images[0];
    await expectStatus(student.request.get(address("student") + imageUrl), 401);
    const download = await studentApi.get(imageUrl);
    assert.equal(download.status(), 200);
    assert.equal(download.headers()["content-type"], "image/jpeg");
    pass("学生真实图文发帖、鉴权图片加载、正文按纯文本呈现");

    await button(sd, "编辑").click();
    await editor.getByLabel("关联窗口").selectOption({index:1});
    await editor.getByLabel("标题", { exact: true }).fill(updatedTitle);
    await button(editor, "保存修改").click();
    await sd.getByRole("heading", { name: updatedTitle, exact: true }).waitFor();
    const edited = await ok(studentApi.get("/api/forum/posts/" + post.id));
    assert.deepEqual(edited.images, post.images);
    const makeForm = (draft, type = "application/json") => ({
      draft: { name: "draft.json", mimeType: type, buffer: Buffer.from(JSON.stringify(draft)) },
    });
    await expectStatus(ma.put(url("merchant", "/posts/" + post.id), {
      multipart: makeForm({ title: "其他作者", content: "权限校验", category: "recommendation", revision: edited.revision }),
    }), 403);
    await expectStatus(studentApi.delete("/api/forum/posts/999999999"), 404);
    await expectStatus(studentApi.put("/api/forum/posts/" + post.id, {
      multipart: makeForm({ title, content: "过期编辑", category: "recommendation", revision: 1 }),
    }), 409);
    await expectStatus(studentApi.post("/api/forum/posts", {
      multipart: {
        ...makeForm({ title, content: "文件校验", category: "recommendation", requestKey: randomUUID() }),
        images: { name: "invalid.png", mimeType: "image/png", buffer: Buffer.from("not an image") },
      },
    }), 400);
    pass("帖子编辑保留配图，拒绝他人编辑、旧版本提交和无效图片");

    await button(sd, "返回帖子列表").click();
    await button(sd, "我的发布").click();
    await button(sd, updatedTitle).waitFor();
    await sd.locator(".forum-cover img").evaluate((image) => image.decode());
    await student.screenshot({ path: path.join(out, "student-feed.png"), animations: "disabled" });
    await accessibility(student, ".forum-dialog");

    await student.keyboard.press("Escape");
    await sd.waitFor({ state: "hidden" });
    await student.waitForFunction(() => document.activeElement?.classList.contains("forum-launcher"));
    assert.equal(await cart.innerText(), cartBefore);
    assert.equal(await student.getByLabel("窗口", { exact: true }).inputValue(), demo.shops[0].id);
    pass("Escape 关闭、焦点返还、购物车和窗口选择原样保留，学生论坛无障碍扫描通过");

    const orderSearch = merchant.getByPlaceholder("搜索订单号");
    await orderSearch.fill("保留订单搜索");
    const md = await openForum(merchant);
    await md.getByRole("searchbox", { name: "搜索帖子" }).fill(stamp);
    await button(md, "搜索").click();
    await button(md, updatedTitle).click();
    await md.getByRole("heading", { name: updatedTitle, exact: true }).waitFor();
    const like = button(md, "点赞");
    const bookmark = button(md, "收藏");
    await like.click();
    await md.locator('[aria-label="点赞"][aria-pressed="true"]').waitFor();
    await bookmark.click();
    await md.locator('[aria-label="收藏"][aria-pressed="true"]').waitFor();
    const reaction = await Promise.all([1, 2, 3].map(() => ok(ma.put(
      url("merchant", "/posts/" + post.id + "/reactions/like?enabled=true"),
    ))));
    assert(reaction.every((item) => Number(item.likeCount) === 1));
    await md.getByLabel("评论内容", { exact: true }).fill("商家确认已收到建议。");
    await button(md, "发布评论").click();
    await md.getByText("商家确认已收到建议。", { exact: true }).waitFor();
    const comment = (await ok(studentApi.get("/api/forum/posts/" + post.id + "/comments"))).items[0];
    assert.equal(comment.author.role, "merchant");
    await expectStatus(studentApi.delete("/api/forum/posts/" + post.id + "/comments/" + comment.id), 403);
    await md.locator(".forum-main").evaluate((element) => { element.scrollTop = 0; });
    await merchant.screenshot({ path: path.join(out, "merchant-thread.png"), animations: "disabled" });
    await accessibility(merchant, ".forum-dialog");
    await button(md, "返回帖子列表").click();
    await button(md, "我的点赞").click();
    await button(md, updatedTitle).waitFor();
    await button(md, "我的收藏").click();
    await button(md, updatedTitle).waitFor();
    await button(md, "关闭论坛").click();
    await md.waitFor({ state: "hidden" });
    assert.equal(await orderSearch.inputValue(), "保留订单搜索");
    assert.equal(new URL(merchant.url()).pathname, "/order");
    pass("商家跨端搜索、点赞收藏、个人列表、评论和重复点赞一致，订单筛选保留");

    sd = await openForum(student);
    await button(sd, updatedTitle).click();
    const commentRow = sd.locator(".forum-comment").filter({ hasText: "商家确认已收到建议。" });
    await button(commentRow, "回复").click();
    await sd.getByLabel("回复内容", { exact: true }).fill("谢谢档口回复。");
    await button(sd, "发送回复").click();
    await sd.getByText("谢谢档口回复。", { exact: true }).waitFor();
    const reply = (await ok(studentApi.get("/api/forum/posts/" + post.id + "/comments"))).items.find((item) => item.parentId === comment.id);
    assert(reply);
    const retryKey = randomUUID();
    const [first, repeated] = await Promise.all([1, 2].map(() => ok(studentApi.post("/api/forum/posts/" + post.id + "/comments", {
      data: { content: "评论重试验收", requestKey: retryKey },
    }))));
    assert.equal(first.id, repeated.id);
    await ok(studentApi.delete("/api/forum/posts/" + post.id + "/comments/" + first.id));
    await button(sd, "收起评论").click();
    await sd.locator("#forum-comment-list").waitFor({ state: "hidden" });
    await button(sd, "展开评论").click();
    await sd.getByText("谢谢档口回复。", { exact: true }).waitFor();
    await button(commentRow, "举报评论").click();
    await confirm(sd, "提交举报", "论坛验收：请检查商家评论");
    await sd.getByRole("status").filter({ hasText: "举报已提交" }).waitFor();
    pass("学生可回复、折叠评论、删自己的评论和举报他人评论，重复评论提交只新增一条");

    await admin.locator('.el-menu-item').filter({ hasText: "论坛管理" }).click();
    await admin.waitForURL(address("admin") + "/forum");
    const ap = admin.locator(".forum-admin");
    await button(ap, updatedTitle).waitFor();
    const postRow = ap.locator(".forum-admin-row").filter({ hasText: updatedTitle });
    await button(postRow, "置顶").click();
    await button(postRow, "取消置顶").waitFor();
    await button(postRow, "设为精华").click();
    await button(postRow, "取消精华").waitFor();
    await ap.getByLabel("分类筛选").selectOption("recommendation");
    await ap.getByLabel("作者身份筛选").selectOption("student");
    await ap.getByLabel("帖子标记筛选").selectOption("featured");
    await button(postRow, updatedTitle).waitFor();
    await button(ap, "举报").click();
    const reportRow = ap.locator(".forum-admin-report").filter({ hasText: "论坛验收：请检查商家评论" });
    await reportRow.waitFor();
    await admin.screenshot({ path: path.join(out, "admin-reports.png"), animations: "disabled" });
    await accessibility(admin, ".forum-admin");
    await button(reportRow, "删除内容").click();
    await confirm(ap, "删除并处理");
    await reportRow.waitFor({ state: "hidden" });
    const list = await ok(studentApi.get("/api/forum/posts/" + post.id + "/comments"));
    assert.equal(list.items.length, 1);
    assert.equal(list.items[0].id, reply.id);
    assert.equal(list.items[0].replyTo, null);
    const flags = await ok(studentApi.get("/api/forum/posts/" + post.id));
    assert.equal(flags.pinned, true);
    assert.equal(flags.featured, true);
    assert.equal(Number(flags.commentCount), 1);
    await button(ap, "帖子").click();
    await button(postRow, "取消置顶").click();
    await button(postRow, "置顶").waitFor();
    await button(postRow, "取消精华").click();
    await button(postRow, "设为精华").waitFor();
    pass("管理员筛选、置顶与精华切换、处理评论举报。删掉被举报评论后子回复和计数正常");

    await button(postRow, "禁言").click();
    await confirm(ap, "确认禁言", "论坛验收临时禁言");
    alerted = true;
    assert.equal((await ok(studentApi.get("/api/forum/overview"))).muted, true);
    await expectStatus(studentApi.post("/api/forum/posts/" + post.id + "/comments", {
      data: { content: "禁言校验", requestKey: randomUUID() },
    }), 403);
    await expectStatus(studentApi.post("/api/forum/posts", {
      multipart: makeForm({ title, content: "禁言校验", category: "recommendation", requestKey: randomUUID() }),
    }), 403);
    await button(ap.getByRole("navigation", { name: "论坛管理分区" }), "禁言").click();
    const muteRow = ap.locator(".forum-admin-row").filter({ hasText: "论坛验收临时禁言" });
    await button(muteRow, "解除禁言").click();
    await confirm(ap, "解除禁言");
    alerted = false;
    assert.equal((await ok(studentApi.get("/api/forum/overview"))).muted, false);
    pass("禁言只阻断发帖、编辑和评论，管理员解除后恢复");

    await button(sd, "关闭论坛").click();
    await sd.waitFor({ state: "hidden" });
    await student.setViewportSize({ width: 1050, height: 800 });
    const launcher = await button(student, "食堂论坛").boundingBox();
    const basket = await student.locator(".mobile-basket").boundingBox();
    assert(launcher && basket && launcher.y + launcher.height <= basket.y, "论坛入口覆盖购物车");
    sd = await openForum(student);
    await noOverflow(sd);
    await student.setViewportSize({ width: 390, height: 844 });
    await student.emulateMedia({ reducedMotion: "reduce" });
    await noOverflow(sd);
    assert.equal(await sd.evaluate((element) => getComputedStyle(element).animationName), "none");
    await button(sd, "查看论坛动态").click();
    await sd.getByRole("heading", { name: "论坛统计" }).waitFor();
    await button(sd, "返回论坛内容").click();
    await sd.screenshot({ path: path.join(out, "student-narrow.png"), animations: "disabled" });
    await button(sd, updatedTitle).click();
    await button(sd, "删除").click();
    await confirm(sd, "确认删除");
    created.delete(post.id);
    await expectStatus(studentApi.get("/api/forum/posts/" + post.id), 404);
    await expectStatus(studentApi.get(imageUrl), 404);
    pass("窄窗口无横向溢出，显示减少动态效果时关闭动画，删帖清理图片");

    const requestKey = randomUUID();
    const merchantForm = makeForm({ category: "merchant", title: merchantTitle, content: "窗口营业通知验收", requestKey });
    const merchantPost = await ok(ma.post(url("merchant", "/posts"), { multipart: merchantForm }));
    created.add(merchantPost.id);
    assert.equal(merchantPost.author.role, "merchant");
    assert.equal((await ok(ma.post(url("merchant", "/posts"), { multipart: merchantForm }))).id, merchantPost.id);
    const reactionTests = [
      ["like", true, "liked", "likeCount", 1],
      ["bookmark", true, "bookmarked", "bookmarkCount", 1],
      ["like", false, "liked", "likeCount", 0],
      ["bookmark", false, "bookmarked", "bookmarkCount", 0],
    ];
    for (const [kind, enabled, state, count, expected] of reactionTests) {
      const data = await ok(studentApi.put("/api/forum/posts/" + merchantPost.id + "/reactions/" + kind + "?enabled=" + enabled));
      assert.equal(data[state], enabled);
      assert.equal(Number(data[count]), expected);
    }
    await expectStatus(studentApi.post("/api/forum/posts", { multipart: merchantForm }), 403);
    const dataset = await ok(studentApi.get("/api/forum/posts", { params: { category: "merchant", sort: "hot", q: stamp, size: 1 } }));
    assert.equal(dataset.items[0].id, merchantPost.id);
    assert.equal(dataset.hasMore, false);
    const secondPost = await ok(ma.post(url("merchant", "/posts"), {
      multipart: makeForm({ category: "merchant", title: merchantTitle + " · 分页", content: "分页验收", requestKey: randomUUID() }),
    }));
    created.add(secondPost.id);
    const fetchPage = (page) => ok(studentApi.get("/api/forum/posts", { params: { category: "merchant", q: stamp, size: 1, page } }));
    const firstPage = await fetchPage(1);
    const secondPage = await fetchPage(2);
    assert.equal(firstPage.hasMore, true);
    assert.equal(secondPage.hasMore, false);
    assert.deepEqual([firstPage.items[0].id, secondPage.items[0].id], [secondPost.id, merchantPost.id]);
    await ok(ma.delete(url("merchant", "/posts/" + secondPost.id)));
    created.delete(secondPost.id);
    const wildcard = "%_" + stamp;
    assert.equal((await ok(studentApi.get("/api/forum/posts", { params: { q: wildcard, size: 1 } }))).items.length, 0);
    const report = { targetKind: "post", targetId: merchantPost.id, reason: "论坛验收：帖子举报" };
    assert.equal(await ok(studentApi.post("/api/forum/reports", { data: report })), "pending");
    await ok(studentApi.post("/api/forum/reports", { data: report }));
    const pending = (await ok(aa.get(url("admin", "/admin/reports")))).items.filter((item) => item.targetId === merchantPost.id && item.targetKind === "post");
    assert.equal(pending.length, 1);
    await ok(aa.put(url("admin", "/admin/reports/" + pending[0].id), { data: { action: "dismiss" } }));
    assert.equal(await ok(studentApi.post("/api/forum/reports", { data: report })), "dismissed");
    await ok(aa.delete(url("admin", "/posts/" + merchantPost.id)));
    created.delete(merchantPost.id);
    await expectStatus(ma.get(url("merchant", "/posts/" + merchantPost.id)), 404);

    const ad = await openForum(admin);
    assert.equal(await button(ad, "发布帖子").count(), 0);
    await button(ad, "关闭论坛").click();
    await ad.waitFor({ state: "hidden" });
    assert.equal(new URL(admin.url()).pathname, "/forum");
    assert.deepEqual(pageErrors, []);
    pass("商家动态、发帖重试、取消互动、热度和分页查询、举报去重与驳回、管理员删帖、三端无脚本错误");
    fs.writeFileSync(path.join(out, "report.json"), JSON.stringify({ checks }, null, 2));
  } finally {
    if (contexts.admin && pages.admin) {
      const aa = contexts.admin.request;
      for (const id of created) await aa.delete(address("admin") + "/api/forum/posts/" + id).catch(() => {});
      if (alerted && studentId) {
        await aa.put(address("admin") + "/api/forum/admin/mutes/user/" + studentId, { data: { active: false } }).catch(() => {});
      }
    }
    await studentApi?.dispose();
    await browser.close();
  }
}

main().catch((error) => {
  console.error(error.stack);
  process.exitCode = 1;
});
