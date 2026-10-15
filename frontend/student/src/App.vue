<script setup>
import { computed, onMounted, onUnmounted, ref } from "vue";
import { api, session } from "./api";

const user = ref(null),
  tab = ref("menu"),
  busy = ref(false),
  message = ref(""),
  error = ref("");
const registering = ref(false),
  phone = ref(""),
  password = ref("");
const canteens = ref([]),
  merchants = ref([]),
  canteen = ref(""),
  merchant = ref("");
const dishes = ref([]),
  sets = ref([]),
  query = ref(""),
  cart = ref([]),
  remark = ref("");
const orders = ref([]),
  page = ref(1),
  total = ref(0),
  detail = ref(null),
  selectedId = ref("");
const balance = ref(0),
  records = ref([]),
  recordPage = ref(1),
  flavors = ref({});
const statusNames = {
  1: "待付款",
  2: "待接单",
  3: "制作中",
  4: "待取餐",
  5: "已完成",
  6: "已取消",
};
const steps = ["待付款", "待接单", "制作中", "待取餐", "已完成"];
const cents = (value) => (Number(value || 0) / 100).toFixed(2);
const yuan = (value) => Number(value || 0).toFixed(2);
const cartTotal = computed(() =>
  cart.value.reduce((sum, item) => sum + Number(item.amount) * item.number, 0),
);
const merchantName = computed(
  () =>
    merchants.value.find((item) => String(item.id) === String(merchant.value))
      ?.name || "选择窗口",
);
const foods = computed(() =>
  [
    ...dishes.value.map((d) => ({ ...d, kind: "dish" })),
    ...sets.value.map((d) => ({ ...d, kind: "setmeal" })),
  ].filter((d) => d.name.includes(query.value.trim())),
);

// 第一步：统一处理操作状态；写操作完成前禁用按钮，避免重复提交。
async function run(action) {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  message.value = "";
  try {
    await action();
  } catch (e) {
    error.value = e.message || "网络异常，请重试";
  } finally {
    busy.value = false;
  }
}
function expired() {
  user.value = null;
  cart.value = [];
  orders.value = [];
  detail.value = null;
  records.value = [];
  selectedId.value = "";
  balance.value = 0;
  page.value = 1;
  recordPage.value = 1;
  tab.value = "menu";
  remark.value = "";
}
async function login() {
  await run(async () => {
    const data = await api(
      "/userAuth/" + (registering.value ? "register" : "login"),
      "POST",
      { phone: phone.value, password: password.value },
    );
    session.set(data.token);
    user.value = data.user;
    password.value = "";
    await loadHome();
  });
}
async function logout() {
  await run(async () => {
    await api("/userAuth/logout", "POST");
    session.clear();
    expired();
  });
}
async function loadHome() {
  canteens.value = await api("/canteen/list");
  await loadCart();
  await loadMerchants();
  await loadWallet();
}
async function loadMerchants() {
  merchants.value = await api(
    "/merchant/list?status=1&pageSize=100" +
      (canteen.value ? "&canteenId=" + canteen.value : ""),
  );
  const preferred =
    cart.value[0]?.merchantId ||
    localStorage.getItem("campus.student.web.merchant");
  merchant.value =
    merchants.value.find((item) => String(item.id) === String(preferred))?.id ||
    merchants.value[0]?.id ||
    "";
  await loadMenu();
}
async function loadMenu() {
  dishes.value = [];
  sets.value = [];
  flavors.value = {};
  if (!merchant.value) return;
  localStorage.setItem("campus.student.web.merchant", merchant.value);
  const [dishList, setList] = await Promise.all([
    api("/dish/list?merchantId=" + merchant.value),
    api("/setmeal/list?status=1&merchantId=" + merchant.value),
  ]);
  dishes.value = dishList;
  sets.value = setList;
}
function options(flavor) {
  try {
    const values = JSON.parse(flavor.value);
    return Array.isArray(values) ? values : [];
  } catch {
    return [];
  }
}
function chosenFlavor(food) {
  return (food.flavors || [])
    .map(
      (f) =>
        f.name +
        ":" +
        (flavors.value[food.id + ":" + f.name] || options(f)[0] || ""),
    )
    .join("；");
}
async function loadCart() {
  cart.value = await api("/shoppingCart/list");
}
async function add(food) {
  await run(async () => {
    if (
      cart.value.length &&
      String(cart.value[0].merchantId) !== String(merchant.value)
    ) {
      error.value =
        "购物车中还有其他窗口的餐品，请先下单或清空购物车再换窗口。";
      return;
    }
    const body =
      food.kind === "dish"
        ? { dishId: food.id, dishFlavor: chosenFlavor(food) }
        : { setmealId: food.id };
    await api("/shoppingCart/add", "POST", body);
    await loadCart();
  });
}
async function quantity(item, plus) {
  await run(async () => {
    const body = plus
      ? {
          ...(item.dishId
            ? { dishId: item.dishId }
            : { setmealId: item.setmealId }),
          dishFlavor: item.dishFlavor,
        }
      : { id: item.id };
    await api("/shoppingCart/" + (plus ? "add" : "sub"), "POST", body);
    await loadCart();
  });
}
async function clearCart() {
  if (!window.confirm("确定清空购物车吗？")) return;
  await run(async () => {
    await api("/shoppingCart/clean", "DELETE");
    await loadCart();
  });
}
// 第二步：下单只传取餐方式和备注，金额由服务端计算；使用返回的真实订单 ID。
async function checkout() {
  await run(async () => {
    const order = await api("/order/submit", "POST", {
      deliveryType: 1,
      orderType: 1,
      remark: remark.value,
    });
    selectedId.value = order.id;
    detail.value = order;
    cart.value = [];
    remark.value = "";
    page.value = 1;
    tab.value = "orders";
    message.value = "订单已创建，请确认金额后使用钱包支付。";
    await loadOrders();
  });
}
async function loadOrders() {
  const data = await api("/order/userPage?page=" + page.value + "&pageSize=10");
  orders.value = data.records;
  total.value = Number(data.total);
  if (selectedId.value) detail.value = await api("/order/" + selectedId.value);
}
async function selectOrder(order) {
  await run(async () => {
    selectedId.value = order.id;
    detail.value = await api("/order/" + order.id);
  });
}
async function loadWallet() {
  const [wallet, history] = await Promise.all([
    api("/payment/balance"),
    api("/payment/records?page=" + recordPage.value),
  ]);
  balance.value = wallet.balance;
  records.value = history;
}
// 第三步：支付结果以服务端为准；失败或超时后可刷新订单确认，再安全重试支付。
async function pay(order) {
  if (!window.confirm("确认使用钱包支付 ¥" + cents(order.amount) + "？"))
    return;
  await run(async () => {
    await api("/payment/balance", "POST", { orderId: order.id });
    message.value = "支付成功，请等待商家接单。";
    await Promise.all([loadOrders(), loadWallet()]);
  });
}
async function cancel(order) {
  if (!window.confirm("确定取消订单吗？待接单订单已付款项将退回钱包。")) return;
  await run(async () => {
    await api("/order/cancel/" + order.id, "PUT");
    message.value = "订单已取消";
    await Promise.all([loadOrders(), loadWallet()]);
  });
}
async function navigate(value) {
  tab.value = value;
  await run(async () => {
    if (value === "orders") await loadOrders();
    else if (value === "wallet") await loadWallet();
    else await loadCart();
  });
}
let timer;
onMounted(async () => {
  window.addEventListener("student-session-expired", expired);
  if (session.get())
    await run(async () => {
      user.value = await api("/userAuth/current");
      await loadHome();
    });
  // 第四步：只在订单页可见时轮询；商家确认交餐后，学生看到已完成。
  timer = setInterval(async () => {
    if (!user.value || tab.value !== "orders" || busy.value || document.hidden)
      return;
    busy.value = true;
    try {
      await loadOrders();
    } catch (e) {
      error.value = e.message;
    } finally {
      busy.value = false;
    }
  }, 10000);
});
onUnmounted(() => {
  clearInterval(timer);
  window.removeEventListener("student-session-expired", expired);
});
</script>

<template>
  <div class="app-shell">
    <header class="topbar">
      <a class="brand" href="/">校园食堂 <span>学生订餐</span></a>
      <div v-if="user" class="account">
        <span>{{ user.name || user.phone }}</span
        ><button class="text-button" :disabled="busy" @click="logout">
          退出登录
        </button>
      </div>
      <span v-else class="tag">Web · 到店自取</span>
    </header>
    <div v-if="error" role="alert" class="notice error">
      {{ error }} <span>如刚才操作超时，请刷新订单确认结果。</span>
    </div>
    <div v-if="message" role="status" class="notice success">{{ message }}</div>
    <main v-if="!user" class="login-layout">
      <section class="intro">
        <p class="eyebrow">今天，想吃点什么？</p>
        <h1>先选好餐，<br />再去食堂。</h1>
        <p>
          浏览食堂窗口，在线下单，用校园钱包付款。<br />出餐后凭订单号到窗口自取。
        </p>
        <div class="intro-steps">
          <span>01 选餐</span><span>02 钱包支付</span><span>03 窗口自取</span>
        </div>
      </section>
      <form class="panel login-form" @submit.prevent="login">
        <h2>{{ registering ? "注册学生账号" : "登录学生账号" }}</h2>
        <p class="muted">
          {{
            registering
              ? "使用手机号和密码创建账号"
              : "登录后继续选餐，查看订单与钱包"
          }}
        </p>
        <label
          >手机号<input
            v-model="phone"
            aria-label="手机号"
            type="tel"
            pattern="1[0-9]{10}"
            maxlength="11"
            autocomplete="username"
            required
            placeholder="请输入 11 位手机号" /></label
        ><label
          >密码<input
            v-model="password"
            aria-label="密码"
            type="password"
            minlength="8"
            maxlength="128"
            :autocomplete="registering ? 'new-password' : 'current-password'"
            required
            placeholder="至少 8 位字符" /></label
        ><button class="primary wide" :disabled="busy">
          {{ busy ? "处理中…" : registering ? "注册并登录" : "登录" }}</button
        ><button
          class="text-button wide"
          type="button"
          :disabled="busy"
          @click="registering = !registering"
        >
          {{ registering ? "已有账号，去登录" : "没有账号？注册" }}
        </button>
        <p class="muted small">
          新账号钱包余额为 0。课程演示余额由管理员配置。
        </p>
      </form>
    </main>
    <template v-else>
      <nav class="tabs" aria-label="学生功能">
        <button
          v-for="item in [
            { id: 'menu', name: '选餐' },
            { id: 'orders', name: '我的订单' },
            { id: 'wallet', name: '我的钱包' },
          ]"
          :key="item.id"
          :class="{ active: tab === item.id }"
          :disabled="busy"
          @click="navigate(item.id)"
        >
          {{ item.name }}</button
        ><span class="wallet-summary">钱包 ¥{{ yuan(balance) }}</span>
      </nav>
      <main v-if="tab === 'menu'">
        <section class="heading">
          <div>
            <p class="eyebrow">校园里的这一餐</p>
            <h1>选好餐，到窗口取。</h1>
            <p class="muted">一次订单对应一个窗口，全程到店自取。</p>
          </div>
        </section>
        <div class="order-layout">
          <section>
            <div class="filters panel">
              <label
                >食堂<select
                  aria-label="食堂"
                  v-model="canteen"
                  :disabled="busy"
                  @change="run(loadMerchants)"
                >
                  <option value="">全部食堂</option>
                  <option v-for="c in canteens" :key="c.id" :value="c.id">
                    {{ c.name }}
                  </option>
                </select></label
              ><label
                >窗口<select
                  aria-label="窗口"
                  v-model="merchant"
                  :disabled="busy"
                  @change="run(loadMenu)"
                >
                  <option v-if="!merchants.length" value="">
                    暂无营业窗口
                  </option>
                  <option v-for="m in merchants" :key="m.id" :value="m.id">
                    {{ m.name }}
                  </option>
                </select></label
              ><label
                >搜索餐品<input v-model="query" placeholder="在当前窗口搜索"
              /></label>
            </div>
            <h2>{{ merchantName }}</h2>
            <p v-if="!foods.length" class="empty panel">
              {{ busy ? "正在加载餐品…" : "当前没有符合条件的在售餐品。" }}
            </p>
            <div class="food-grid">
              <article
                v-for="food in foods"
                :key="food.kind + food.id"
                class="food panel"
              >
                <div class="food-image">
                  <img
                    v-if="food.image"
                    :src="
                      '/api/common/download?name=' +
                      encodeURIComponent(food.image)
                    "
                    :alt="food.name"
                    loading="lazy"
                    @error="$event.target.style.display = 'none'"
                  /><span v-else>校园好味</span>
                </div>
                <div class="food-body">
                  <span class="tag">{{
                    food.kind === "setmeal"
                      ? "套餐"
                      : food.categoryName || "现制餐品"
                  }}</span>
                  <h3>{{ food.name }}</h3>
                  <p class="muted description">
                    {{
                      food.description || "下单后由窗口制作，请留意订单进度。"
                    }}
                  </p>
                  <label
                    v-for="f in food.flavors || []"
                    :key="f.name"
                    class="flavor"
                    >{{ f.name
                    }}<select
                      v-if="options(f).length"
                      v-model="flavors[food.id + ':' + f.name]"
                    >
                      <option :value="undefined">{{ options(f)[0] }}</option>
                      <option
                        v-for="v in options(f).slice(1)"
                        :key="v"
                        :value="v"
                      >
                        {{ v }}
                      </option>
                    </select></label
                  >
                  <div class="food-action">
                    <strong>¥{{ cents(food.price) }}</strong
                    ><button
                      :disabled="busy"
                      @click="add(food)"
                      :aria-label="'加入购物车：' + food.name"
                    >
                      ＋ 加入
                    </button>
                  </div>
                </div>
              </article>
            </div>
          </section>
          <aside class="panel basket">
            <div class="section-title">
              <h2>购物车</h2>
              <button
                class="text-button"
                :disabled="busy || !cart.length"
                @click="clearCart"
              >
                清空
              </button>
            </div>
            <p class="muted small">到店自取 · 不收取配送费</p>
            <p v-if="!cart.length" class="empty">选几道喜欢的餐品吧</p>
            <div v-for="item in cart" :key="item.id" class="cart-line">
              <strong>{{ item.name }}</strong
              ><small>{{ item.dishFlavor }}</small>
              <div class="section-title">
                <span>¥{{ cents(item.amount * item.number) }}</span>
                <div class="quantity">
                  <button
                    :disabled="busy"
                    :aria-label="'减少：' + item.name"
                    @click="quantity(item, false)"
                  >
                    −</button
                  ><span>{{ item.number }}</span
                  ><button
                    :disabled="busy || item.number >= 99"
                    :aria-label="'增加：' + item.name"
                    @click="quantity(item, true)"
                  >
                    ＋
                  </button>
                </div>
              </div>
            </div>
            <label
              >订单备注<textarea
                v-model="remark"
                maxlength="100"
                placeholder="例如：少放辣椒"
                rows="2"
              ></textarea>
            </label>
            <div class="section-title total">
              <span>预计合计</span><strong>¥{{ cents(cartTotal) }}</strong>
            </div>
            <p class="muted small">最终金额以下单时的窗口价格为准。</p>
            <button
              class="primary wide"
              :disabled="busy || !cart.length"
              @click="checkout"
            >
              提交订单
            </button>
          </aside>
        </div>
      </main>
      <main v-else-if="tab === 'orders'">
        <div class="heading section-title">
          <div>
            <p class="eyebrow">从下单到取餐</p>
            <h1>我的订单</h1>
          </div>
          <button :disabled="busy" @click="run(loadOrders)">刷新订单</button>
        </div>
        <div class="order-layout">
          <section>
            <p v-if="!orders.length" class="empty panel">
              还没有订单，去选一份喜欢的餐吧。
            </p>
            <article
              v-for="order in orders"
              :key="order.id"
              :data-order-id="order.id"
              class="panel order-card"
              :class="{ selected: String(selectedId) === String(order.id) }"
            >
              <div class="section-title">
                <h2>{{ order.merchantName || "食堂窗口" }}</h2>
                <span class="tag" :class="{ ready: order.status === 4 }">{{
                  statusNames[order.status] || "状态待更新"
                }}</span>
              </div>
              <p class="small muted">{{ order.orderTime }} · 到店自取</p>
              <p class="order-number">订单号 {{ order.number }}</p>
              <p>
                {{
                  (order.orderDetails || [])
                    .map((d) => d.name + " × " + d.number)
                    .join("、")
                }}
              </p>
              <div class="section-title">
                <strong>¥{{ cents(order.amount) }}</strong>
                <div class="actions">
                  <button :disabled="busy" @click="selectOrder(order)">
                    查看详情</button
                  ><button
                    v-if="order.status === 1"
                    class="primary"
                    :disabled="busy"
                    @click="pay(order)"
                  >
                    钱包支付</button
                  ><button
                    v-if="[1, 2].includes(order.status)"
                    :disabled="busy"
                    @click="cancel(order)"
                  >
                    取消订单
                  </button>
                </div>
              </div>
            </article>
            <div class="pagination">
              <button
                :disabled="busy || page <= 1"
                @click="
                  page--;
                  run(loadOrders);
                "
              >
                上一页</button
              ><span>第 {{ page }} 页</span
              ><button
                :disabled="busy || page * 10 >= total"
                @click="
                  page++;
                  run(loadOrders);
                "
              >
                下一页
              </button>
            </div>
          </section>
          <aside class="panel order-detail">
            <template v-if="detail"
              ><h2>订单进度</h2>
              <ol class="progress" v-if="detail.status !== 6">
                <li
                  v-for="(step, i) in steps"
                  :key="step"
                  :class="{ done: detail.status >= i + 1 }"
                >
                  {{ step }}
                </li>
              </ol>
              <p v-else class="muted">订单已取消</p>
              <div v-if="detail.status === 4" class="pickup">
                <strong>餐已做好，请到窗口取餐</strong>
                <p>{{ detail.canteenName }} · {{ detail.merchantName }}</p>
                <p>向商家出示下方完整订单号：</p>
                <b class="order-number">{{ detail.number }}</b>
                <p class="small">商家核对并交餐后，确认自取完成。</p>
              </div>
              <p v-else-if="detail.status === 5" class="success notice">
                已完成自取，祝用餐愉快。
              </p>
              <p class="order-number small">订单号 {{ detail.number }}</p>
              <p v-for="line in detail.orderDetails || []" :key="line.id">
                {{ line.name }} × {{ line.number }}
                <span class="muted"
                  >¥{{ cents(line.amount * line.number) }}</span
                >
              </p>
              <p>订单金额：¥{{ cents(detail.amount) }}</p>
              <p v-if="detail.remark">备注：{{ detail.remark }}</p>
              <p class="small muted">
                订单页每 10 秒更新一次，也可以手动刷新。
              </p></template
            >
            <p v-else class="empty">选择一笔订单，查看进度和取餐信息。</p>
          </aside>
        </div>
      </main>
      <main v-else>
        <div class="heading">
          <p class="eyebrow">每笔收支，都有记录</p>
          <h1>我的钱包</h1>
        </div>
        <section class="balance-card">
          <span>当前余额（元）</span><strong>¥{{ yuan(balance) }}</strong>
          <p>余额不足时请联系管理员。当前系统不提供在线充值。</p>
          <button :disabled="busy" @click="run(loadWallet)">刷新余额</button>
        </section>
        <section class="panel ledger">
          <h2>钱包明细</h2>
          <p v-if="!records.length" class="empty">暂无收支记录</p>
          <div v-for="record in records" :key="record.id" class="ledger-row">
            <div>
              <strong>{{ record.description }}</strong>
              <p class="small muted">
                {{ record.create_time
                }}<span v-if="record.order_id">
                  · 订单 {{ record.order_id }}</span
                >
              </p>
            </div>
            <div>
              <strong
                >{{ Number(record.amount) > 0 ? "+" : ""
                }}{{ yuan(record.amount) }}</strong
              >
              <p class="small muted">余额 ¥{{ yuan(record.balance_after) }}</p>
            </div>
          </div>
          <div class="pagination">
            <button
              :disabled="busy || recordPage <= 1"
              @click="
                recordPage--;
                run(loadWallet);
              "
            >
              上一页</button
            ><span>第 {{ recordPage }} 页</span
            ><button
              :disabled="busy || records.length < 50"
              @click="
                recordPage++;
                run(loadWallet);
              "
            >
              下一页
            </button>
          </div>
        </section>
      </main>
    </template>
    <footer>校园食堂订餐系统 · 学生 Web 端 · 到店自取</footer>
  </div>
</template>
