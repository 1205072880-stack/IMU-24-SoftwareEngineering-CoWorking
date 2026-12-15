<script setup>
import { computed, defineAsyncComponent, nextTick, onMounted, onUnmounted, ref } from "vue";
import { api, session } from "./api";
import CouponCheckout from "./components/CouponCheckout.vue";
import CouponWindowOffers from "./components/CouponWindowOffers.vue";
import { requestKey } from "../../shared/forum/forum-api";
import WalletTools from "./components/WalletTools.vue";
import StudentAssistant from "./components/StudentAssistant.vue";
import AppIcon from "./components/AppIcon.vue";
import CampusFilm from "./components/CampusFilm.vue";
import GlassConfirm from "./components/GlassConfirm.vue";
import ResponsiveBasket from "./components/ResponsiveBasket.vue";
import StudentGlassPanel from "./components/StudentGlassPanel.vue";
import LiquidGlassPanel from "../../shared/components/LiquidGlassPanel.vue";
import CampusLoginScene from "../../shared/components/CampusLoginScene.vue";
import "../../shared/campus-scene.css";
import "../../shared/graphite-tokens.css";
import "./styles/menu-pilot.css";
import "./styles/auth.css";
import "./styles/student-glass.css";

const ForumLauncher = defineAsyncComponent(() => import("../../shared/forum/ForumLauncher.vue"));
const StudentCoupons = defineAsyncComponent(() => import("./components/StudentCoupons.vue"));
const preferredCoupon = ref(null);
const couponWindowOnly = ref(false);
const couponPackOnly = ref(false);
const couponPricing = ref(null);
const couponBusy = ref(false);
let checkoutRequest;
let checkoutFingerprint;
function quoted(result, loading) {
  couponPricing.value = result;
  couponBusy.value = loading;
}

const user = ref(null),
  tab = ref("menu"),
  busy = ref(false),
  message = ref(""),
  error = ref("");
const registering = ref(false),
  phone = ref(""),
  studentNo = ref(""),
  password = ref("");
const passwordVisible = ref(false),
  formErrors = ref({ phone: "", password: "" });
const phoneInput = ref(null),
  passwordInput = ref(null),
  loginTab = ref(null),
  registerTab = ref(null);
async function selectAuthMode(register, focusTab = false) {
  if (busy.value) return;
  registering.value = register;
  formErrors.value = { phone: "", password: "" };
  error.value = "";
  passwordVisible.value = false;
  if (focusTab) {
    await nextTick();
    (register ? registerTab.value : loginTab.value)?.focus();
  }
}
async function validateAuth() {
  phone.value = phone.value.trim();
  formErrors.value = {
    phone: /^1\d{10}$/.test(phone.value) || (!registering.value && /^\d{10}$/.test(phone.value))
      ? "" : registering.value ? "请输入正确的 11 位手机号" : "请输入 10 位学号或 11 位手机号",
    password:
      password.value.length >= 8 && password.value.length <= 128
        ? ""
        : "请输入 8–128 位密码",
  };
  if (formErrors.value.phone || formErrors.value.password) {
    error.value = "";
    await nextTick();
    (formErrors.value.phone ? phoneInput.value : passwordInput.value)?.focus();
    return false;
  }
  if (registering.value && !/^\d{10}$/.test(studentNo.value)) {
    error.value = "请输入 10 位数字学号";
    document.getElementById("student-number")?.focus();
    return false;
  }
  return true;
}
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
const demoPhotos = {
  "答辩·宫保鸡丁饭": "0% 0%", "答辩·番茄鸡蛋饭": "50% 0%", "答辩·清炒时蔬": "100% 0%",
  "答辩·鸡丁饭配时蔬套餐": "0% 50%", "答辩·番茄鸡蛋面": "50% 50%", "答辩·红烧牛肉面": "100% 50%",
  "答辩·酸梅汤": "0% 100%",
};
const category = ref("");
function group(food) {
  if (food.kind === "setmeal") return "套餐";
  if (Object.hasOwn(demoPhotos, food.name)) {
    if (food.name.endsWith("饭")) return "米饭";
    if (food.name.endsWith("面")) return "面食";
    return food.name.endsWith("汤") ? "饮品" : "时蔬";
  }
  return food.categoryName || "单品";
}
const menu = computed(() => [
  ...dishes.value.map(d => ({ ...d, kind: "dish" })),
  ...sets.value.map(d => ({ ...d, kind: "setmeal" })),
]);
const categories = computed(() => ["", ...new Set(menu.value.map(group))]);
const foods = computed(() => menu.value.filter(food =>
  (!category.value || group(food) === category.value) &&
  (food.name + group(food)).includes(query.value.trim())
));
const studentMode = computed(() => Boolean(user.value));
// pilot now identifies the menu interaction scope; all authenticated pages share the student shell.
const pilot = computed(() => Boolean(user.value) && tab.value === "menu");
const basket = ref(null);
const clearConfirmation = ref(null),
  imageErrors = ref({});
const basketSurface = ref(null);
const menuLoading = ref(false),
  menuError = ref("");
async function resetFilters() {
  category.value = "";
  query.value = "";
  canteen.value = "";
  await run(loadMerchants);
}
const cartCount = computed(() =>
  cart.value.reduce((sum, item) => sum + item.number, 0),
);
async function showBasket() {
  await basketSurface.value?.open();
  basket.value?.element?.focus({ preventScroll: true });
}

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
  canteen.value = merchant.value = query.value = category.value = "";
  merchants.value = dishes.value = sets.value = [];
  preferredCoupon.value = couponPricing.value = null;
  checkoutRequest = checkoutFingerprint = undefined;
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
  if (busy.value || !(await validateAuth())) return;
  await run(async () => {
    const data = await api(
      "/userAuth/" + (registering.value ? "register" : "login"),
      "POST",
      { phone: phone.value, password: password.value, ...(registering.value ? {studentNo: studentNo.value} : {}) },
    );
    session.set(data.token);
    user.value = data.user;
    studentNo.value = "";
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
async function loadMerchants(target) {
  merchants.value = await api(
    "/merchant/list?status=1&pageSize=100" +
      (canteen.value ? "&canteenId=" + canteen.value : ""),
  );
  const preferred =
    target || cart.value[0]?.merchantId ||
    localStorage.getItem("campus.student.web.merchant");
  merchant.value =
    merchants.value.find((item) => String(item.id) === String(preferred))?.id ||
    merchants.value.find(item => item.name === "答辩·家常饭窗口")?.id ||
    merchants.value[0]?.id ||
    "";
  await loadMenu();
}
async function loadMenu() {
  category.value = "";
  query.value = "";
  dishes.value = [];
  sets.value = [];
  flavors.value = {};
  menuError.value = "";
  if (!merchant.value) return;
  menuLoading.value = true;
  try {
    localStorage.setItem("campus.student.web.merchant", merchant.value);
    const [dishList, setList] = await Promise.all([
      api("/dish/list?merchantId=" + merchant.value),
      api("/setmeal/list?status=1&merchantId=" + merchant.value),
    ]);
    dishes.value = dishList;
    sets.value = setList;
  } catch (e) {
    menuError.value = e.message || "餐品加载失败，请重试";
    throw e;
  } finally {
    menuLoading.value = false;
  }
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
  checkoutRequest = checkoutFingerprint = undefined;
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
  if (
    !(await clearConfirmation.value.open({
      title: "清空这一餐？",
      message: "购物车中的餐品会被移除。你可以保留当前选择，或清空后重新选餐。",
      confirmText: "清空购物车",
    }))
  )
    return;
  await run(async () => {
    await api("/shoppingCart/clean", "DELETE");
    await loadCart();
  });
}
// 下单提交券 ID 和当前试算金额，后端会重新验证价格、范围和券状态。
async function checkout() {
  await run(async () => {
    const quote = couponPricing.value;
    const body = {
      deliveryType: 1,
      orderType: 1,
      remark: remark.value,
      couponTicketIds: quote?.ids || [],
      expectedPayableCents: quote?.amount,
    };
    const fingerprint = JSON.stringify(body);
    if (fingerprint !== checkoutFingerprint) checkoutRequest = requestKey();
    checkoutFingerprint = fingerprint;
    let order;
    try {
      order = await api("/order/submit", "POST", { ...body, checkoutRequestId: checkoutRequest });
    } catch (problem) {
      if (problem.message.includes("价格或优惠已变更")) await loadCart();
      throw problem;
    }
    checkoutRequest = checkoutFingerprint = undefined;
    preferredCoupon.value = couponPricing.value = null;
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
function refreshCredit(value) {
  balance.value = value;
  recordPage.value = 1;
  run(loadWallet);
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
    try {
      await api("/payment/balance", "POST", { orderId: order.id });
    } catch (problem) {
      await Promise.allSettled([loadOrders(), loadWallet()]);
      throw problem;
    }
    message.value = "支付成功，请等待商家接单。";
    await Promise.all([loadOrders(), loadWallet()]);
  });
}
async function confirmPickup(order) {
  if (!window.confirm("已经拿到餐品了吗？确认后订单将完成。")) return;
  await run(async () => {
    try {
      await api("/order/pickup/" + order.id, "PUT");
      message.value = "取餐成功，订单已完成。";
    } finally {
      await loadOrders();
    }
  });
}
function pickupHint(order) {
  if (!order.completedTime) return "拿到餐品后，请点击确认取餐。";
  const ready = Date.parse(String(order.completedTime).replace(" ", "T"));
  const end = new Date(ready + 4 * 3600000);
  return "出餐后 4 小时自动完成" + (isNaN(ready) ? "" : " · " + end.toLocaleString("zh-CN", {hour12: false}));
}
async function locateDish(food) {
  await run(async () => {
    canteen.value = food.canteenId;
    await loadMerchants(food.merchantId);
    const match = dishes.value.find(item => String(item.id) === String(food.id));
    if (!match || String(merchant.value) !== String(food.merchantId)) {
      throw new Error("该餐品或窗口当前不可用，请重新获取推荐");
    }
    query.value = match.name;
    tab.value = "menu";
    await nextTick();
    document.querySelector(".food select, .food button")?.focus();
  });
}
async function cancel(order) {
  if (!window.confirm("确定取消这笔待付款订单吗？")) return;
  await run(async () => {
    await api("/order/cancel/" + order.id, "PUT");
    message.value = "订单已取消";
    await Promise.all([loadOrders(), loadWallet()]);
  });
}
async function navigate(value) {
  couponWindowOnly.value = false;
  couponPackOnly.value = false;
  tab.value = value;
  await run(async () => {
    if (value === "orders") await loadOrders();
    else if (value === "wallet") await loadWallet();
    else if (value === "menu") await Promise.all([loadCart(), loadWallet()]);
  });
}

const selectedMerchant = computed(() => merchants.value.find((item) => String(item.id) === String(merchant.value)));
const windowLabel = computed(() => {
  const number = String(selectedMerchant.value?.windowNumber || "").trim();
  if (!number || number.endsWith("窗口")) return number;
  return number.endsWith("号") ? number + "窗口" : number + " 号窗口";
});

function openCoupons(currentWindow = false, cardPack = false) {
  couponWindowOnly.value = currentWindow;
  couponPackOnly.value = cardPack;
  tab.value = "coupons";
}

async function useCoupon(ticket) {
  await run(async () => {
    const campaign = ticket.campaign;
    const scopes = campaign.scopes || {};
    const shop = campaign.merchantId || scopes.merchant?.[0];
    if (shop || scopes.canteen?.length) {
      canteen.value = scopes.canteen?.[0] || "";
      await loadMerchants();
      if (shop) {
        const match = merchants.value.find((item) => String(item.id) === String(shop));
        if (!match) throw new Error("优惠券指定窗口暂未营业");
        merchant.value = match.id;
        canteen.value = match.canteenId || canteen.value;
        await loadMenu();
      }
    }
    preferredCoupon.value = ticket;
    tab.value = "menu";
    await nextTick();
    document.getElementById("student-menu")?.focus({ preventScroll: true });
    message.value = "已选择优惠券，加购适用餐品后可在购物车查看试算结果。";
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
  // 第四步：只在订单页可见时轮询；同步商家出餐、退款和超时完成。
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
  <div
    class="app-shell"
    :class="{
      'pilot-mode graphite-theme': !user,
      'student-mode student-shell': studentMode,
      'auth-mode campus-scene-host': !user,
    }"
  >
    <CampusLoginScene v-if="!user" />
    <a v-if="pilot" class="skip-link" href="#student-menu">跳至选餐内容</a>
    <component
      :is="studentMode ? StudentGlassPanel : 'header'"
      as="header"
      material="shell"
      class="topbar glass-surface"
    >
      <a class="brand" href="/"
        ><span v-if="studentMode || !user" class="brand-mark"
          ><AppIcon name="meal" /></span
        >校园食堂 <span>学生订餐</span></a
      >
      <nav v-if="user" id="student-navigation" class="tabs" aria-label="学生功能">
        <button
          v-for="item in [
            { id: 'menu', name: '选餐' },
            { id: 'assistant', name: '智能点餐' },
            { id: 'orders', name: '我的订单' },
            { id: 'wallet', name: '我的钱包' },
            { id: 'coupons', name: '领券中心' },
          ]"
          :key="item.id"
          :class="{ active: tab === item.id }"
          :aria-current="tab === item.id ? 'page' : undefined"
          :disabled="busy"
          @click="navigate(item.id)"
        >
          <AppIcon v-if="studentMode" :name="item.id" />{{ item.name }}</button
        >
      </nav>
      <div v-if="user" class="account">
        <span class="avatar" aria-hidden="true">学生</span>
        <span>{{ user.name || user.phone }}<small v-if="user.studentNo" style="display:block;font-size:12px">{{ user.studentNo }}</small></span
        ><button class="text-button" :disabled="busy" @click="logout">
          退出登录
        </button>
      </div>
      <CampusFilm v-else />
    </component>
    <div v-if="error && user" role="alert" class="notice error">
      {{ error }} <span>如刚才操作超时，请刷新订单确认结果。</span>
    </div>
    <div v-if="message" role="status" class="notice success">{{ message }}</div>
    <main v-if="!user" class="login-layout auth-layout">
      <section class="scene-brand">
        <h1 class="scene-accessible">IMU · 校园订餐系统</h1>
        <p class="scene-accessible">
          浏览食堂与窗口，用校园钱包付款，凭订单号到窗口自取。
        </p>
      </section>
      <LiquidGlassPanel
        as="form"
        class="panel login-form"
        @submit.prevent="login"
        novalidate
        :aria-busy="busy"
        aria-labelledby="auth-heading"
      >
        <div
          class="auth-tabs"
          :class="{ 'is-register': registering }"
          role="tablist"
          aria-label="账号操作"
        >
          <button
            ref="loginTab"
            type="button"
            role="tab"
            id="auth-login-tab"
            aria-controls="auth-panel"
            :aria-selected="!registering"
            :tabindex="registering ? -1 : 0"
            :disabled="busy"
            @click="selectAuthMode(false)"
            @keydown.left.prevent="selectAuthMode(!registering, true)"
            @keydown.right.prevent="selectAuthMode(!registering, true)"
            @keydown.home.prevent="selectAuthMode(false, true)"
            @keydown.end.prevent="selectAuthMode(true, true)"
          >
            账号登录
          </button>
          <button
            ref="registerTab"
            type="button"
            role="tab"
            id="auth-register-tab"
            aria-controls="auth-panel"
            :aria-selected="registering"
            :tabindex="registering ? 0 : -1"
            :disabled="busy"
            @click="selectAuthMode(true)"
            @keydown.left.prevent="selectAuthMode(!registering, true)"
            @keydown.right.prevent="selectAuthMode(!registering, true)"
            @keydown.home.prevent="selectAuthMode(false, true)"
            @keydown.end.prevent="selectAuthMode(true, true)"
          >
            创建账号
          </button>
        </div>
        <div
          id="auth-panel"
          role="tabpanel"
          :aria-labelledby="
            registering ? 'auth-register-tab' : 'auth-login-tab'
          "
        >
          <span class="auth-form-symbol" aria-hidden="true"
            ><AppIcon :name="registering ? 'menu' : 'wallet'"
          /></span>
          <h2 id="auth-heading" :key="registering" class="auth-switch-heading">
            {{ registering ? "注册学生账号" : "登录学生账号" }}
          </h2>
          <p class="muted">
            {{
              registering
                ? "学号与手机号一一绑定，均可用于登录"
                : "支持学号或手机号登录"
            }}
          </p>
          <div v-if="error" role="alert" class="auth-server-error">
            {{ error }}
          </div>
          <div class="auth-field">
            <label for="auth-phone">{{ registering ? "手机号" : "手机号或学号" }}</label
            ><input
              ref="phoneInput"
              id="auth-phone"
              v-model="phone"
              type="tel"
              :pattern="registering ? '1[0-9]{10}' : '[0-9]{10}|1[0-9]{10}'"
              maxlength="11"
              autocomplete="username"
              inputmode="tel"
              :disabled="busy"
              :aria-invalid="!!formErrors.phone"
              :aria-describedby="
                formErrors.phone ? 'auth-phone-error' : undefined
              "
              @input="formErrors.phone = ''"
              required
              :placeholder="registering ? '请输入 11 位手机号' : '11 位手机号或 10 位学号'"
            />
            <p
              v-if="formErrors.phone"
              id="auth-phone-error"
              class="field-error"
              role="alert"
            >
              {{ formErrors.phone }}
            </p>
          </div>
          <div v-if="registering" class="auth-field">
            <label for="student-number">学号</label>
            <input id="student-number" v-model.trim="studentNo" maxlength="10" required inputmode="numeric" placeholder="请输入 10 位学号，保留开头的 0" />
          </div>
          <div class="auth-field">
            <label for="auth-password">密码</label>
            <div class="password-field">
              <input
                ref="passwordInput"
                id="auth-password"
                v-model="password"
                aria-label="密码"
                :type="passwordVisible ? 'text' : 'password'"
                minlength="8"
                maxlength="128"
                :autocomplete="
                  registering ? 'new-password' : 'current-password'
                "
                :disabled="busy"
                :aria-invalid="!!formErrors.password"
                :aria-describedby="
                  formErrors.password ? 'auth-password-error' : undefined
                "
                @input="formErrors.password = ''"
                required
                placeholder="至少 8 位字符"
              /><button
                class="password-reveal"
                type="button"
                :aria-label="passwordVisible ? '隐藏密码' : '显示密码'"
                :aria-pressed="passwordVisible"
                :disabled="busy"
                @click="passwordVisible = !passwordVisible"
              >
                <AppIcon :name="passwordVisible ? 'eyeOff' : 'eye'" />
              </button>
            </div>
            <p
              v-if="formErrors.password"
              id="auth-password-error"
              class="field-error"
              role="alert"
            >
              {{ formErrors.password }}
            </p>
          </div>
          <button class="primary wide auth-submit" :disabled="busy">
            <span v-if="busy" class="button-spinner" aria-hidden="true"></span
            >{{ busy ? "处理中…" : registering ? "注册并登录" : "登录"
            }}<AppIcon v-if="!busy" name="arrow" /></button
          ><button
            class="text-button wide"
            type="button"
            :disabled="busy"
            @click="selectAuthMode(!registering)"
          >
            {{ registering ? "已有账号，去登录" : "没有账号？注册" }}
          </button>
          <p class="muted small auth-balance-note">
            新账号余额为 0，可在「我的钱包」模拟充值。
          </p>
        </div>
      </LiquidGlassPanel>
    </main>
    <template v-else>
      <div v-if="!user.studentNo && tab !== 'wallet'" class="notice">
        旧账号还未绑定学号。<button class="text-button" @click="navigate('wallet')">前往钱包补绑</button>
      </div>
      <main
        v-if="tab === 'menu'"
        id="student-menu"
        class="menu-main student-main"
        tabindex="-1"
        :aria-busy="busy"
      >
        <section class="campus-banner">
          <div>
            <p><AppIcon name="pin" />{{ selectedMerchant?.canteenName || canteens.find(c => String(c.id) === String(selectedMerchant?.canteenId))?.name || "校园食堂" }}
              <span v-if="windowLabel"> · {{ windowLabel }}</span>
            </p>
            <h1>{{ merchantName }}</h1>
            <a v-if="selectedMerchant?.phone" :href="'tel:' + selectedMerchant.phone"><AppIcon name="phone" />联系商家 {{ selectedMerchant.phone }}</a>
            <p v-else><AppIcon name="bag" />窗口自取 · 凭订单号取餐</p>
          </div>
          <button class="wallet-tile" @click="navigate('wallet')" :disabled="busy">
            <span><AppIcon name="wallet" /> 钱包余额</span><strong>¥{{ yuan(balance) }}</strong>
          </button>
        </section>
        <div class="order-layout">
          <section>
            <StudentGlassPanel
              as="div"
              material="toolbar"
              class="filters"
              role="group"
              aria-label="餐品筛选"
            >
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
              ><label class="search-food"
                ><AppIcon name="search" /><input aria-label="搜索餐品或分类" v-model="query" placeholder="搜索餐品或分类"
              /></label>
              <button
                class="text-button reset-filters"
                :disabled="busy || (!query && !canteen && !category)"
                @click="resetFilters"
              >
                重置
              </button>
            </StudentGlassPanel>
            <div class="menu-section-title">
              <div class="menu-groups" aria-label="餐品分类" role="group">
                <button v-for="item in categories" :key="item" :aria-pressed="category === item" @click="category = item">{{ item || "全部" }}</button>
              </div>
              <div class="coupon-menu-actions">
                <button v-if="merchant" type="button" class="coupon-menu-link" @click="openCoupons(true)"><AppIcon name="coupons" />本窗口优惠</button>
                <span class="menu-count" aria-live="polite">{{ busy ? "正在更新…" : foods.length + " 款餐品" }}</span>
              </div>
            </div>
            <CouponWindowOffers v-if="merchant" :merchant="merchant" @open="openCoupons(true)" />
            <div v-if="menuLoading" class="menu-empty" role="status">
              <span class="loading-orbit" aria-hidden="true"></span>
              <h3>正在加载餐品</h3>
              <p>稍等，正在获取当前窗口的菜单。</p>
            </div>
            <div v-else-if="menuError" class="menu-empty" role="status">
              <span class="empty-emblem"><AppIcon name="meal" /></span>
              <h3>菜单暂时没能加载</h3>
              <p>{{ menuError }}</p>
              <button :disabled="busy" @click="run(loadMenu)">重新加载</button>
            </div>
            <div v-else-if="!foods.length" class="menu-empty" role="status">
              <span class="empty-emblem"><AppIcon name="meal" /></span>
              <h3>
                {{ query.trim() ? "没有找到这道餐品" : "这里还没有在售餐品" }}
              </h3>
              <p>
                {{
                  query.trim()
                    ? "试试其他关键词，或返回当前窗口的全部菜单。"
                    : "可以切换窗口查看，或稍后刷新菜单。"
                }}
              </p>
              <button v-if="query.trim()" @click="query = ''">清除搜索</button
              ><button v-else :disabled="busy" @click="run(loadMenu)">
                刷新菜单
              </button>
            </div>
            <div class="food-grid">
              <StudentGlassPanel
                as="article"
                material="content"
                v-for="food in foods"
                :key="food.kind + food.id"
                class="food panel"
              >
                <div class="food-image">
                  <img
                    v-if="food.image && !imageErrors[food.image]"
                    :src="
                      '/api/common/download?name=' +
                      encodeURIComponent(food.image)
                    "
                    :alt="food.name"
                    loading="lazy"
                    @error="imageErrors[food.image] = true"
                  /><span v-else-if="Object.hasOwn(demoPhotos, food.name)" role="img" :aria-label="food.name + '示意图'"
                    class="demo-photo" :style="{ backgroundPosition: demoPhotos[food.name] }"></span>
                  <span v-else class="food-placeholder"
                    ><AppIcon
                      :name="food.kind === 'setmeal' ? 'bag' : 'meal'"
                    /><small
                      >窗口现制 ·
                      {{ food.kind === "setmeal" ? "组合套餐" : "餐品" }}</small
                    ></span
                  >
                </div>
                <div class="food-body">
                  <h3>{{ food.name }}</h3>
                  <p v-if="food.description && !Object.hasOwn(demoPhotos, food.name)" class="muted description">{{ food.description }}</p>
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
                    <strong
                      ><span class="currency">¥</span
                      >{{ cents(food.price) }}</strong
                    ><button
                      :disabled="busy"
                      @click="add(food)"
                      :aria-label="'加入购物车：' + food.name"
                    >
                      <span aria-hidden="true">＋</span> 加入
                    </button>
                  </div>
                </div>
              </StudentGlassPanel>
            </div>
          </section>
          <ResponsiveBasket ref="basketSurface" :empty="!cart.length">
            <StudentGlassPanel
              as="aside"
              material="raised"
              ref="basket"
              class="panel basket"
              :class="{ 'is-empty': !cart.length }"
              id="student-basket"
              tabindex="-1"
              aria-label="购物车"
            >
              <div class="section-title">
                <h2>
                  <AppIcon name="bag" />购物车
                  <span class="cart-count">{{ cartCount }}</span>
                </h2>
                <button
                  class="text-button"
                  :disabled="busy || !cart.length"
                  @click="clearCart"
                >
                  清空
                </button>
              </div>
              <p class="muted small cart-subtitle">
                餐品做好后，凭订单号到窗口领取。
              </p>
              <div v-if="!cart.length" class="empty basket-empty">
                <span class="empty-icon"><AppIcon name="bag" /></span
                ><strong>购物车还是空的</strong>
                <p>选择餐品后，在这里结算。</p>
              </div>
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
              <template v-if="cart.length">
                <label
                  >订单备注<textarea
                    v-model="remark"
                    maxlength="100"
                    placeholder="例如：少放辣椒"
                    rows="2"
                  ></textarea>
                </label>
                <CouponCheckout :cart="cart" :preferred="preferredCoupon" :disabled="busy" @quote="quoted" />
                <p class="muted small">最终金额以下单时的窗口价格为准。</p>
                <button
                  class="primary wide"
                  :disabled="busy || !cart.length || couponBusy || !couponPricing"
                  @click="checkout"
                >
                  {{ busy ? "处理中…" : "提交订单" }}<AppIcon name="arrow" />
                </button>
              </template>
            </StudentGlassPanel>
          </ResponsiveBasket>
        </div>
      </main>
      <main
        v-else-if="tab === 'orders'"
        class="student-main orders-main"
        :aria-busy="busy"
      >
        <div class="heading section-title">
          <div>
            <p class="eyebrow">从下单到取餐</p>
            <h1>我的订单</h1>
          </div>
          <button :disabled="busy" @click="run(loadOrders)">刷新订单</button>
        </div>
        <div class="order-layout">
          <section>
            <StudentGlassPanel
              v-if="!orders.length"
              material="content"
              class="empty order-empty"
            >
              <span class="empty-emblem"><AppIcon name="orders" /></span>
              <h2>还没有订单</h2>
              <p>还没有订单，去选一份喜欢的餐吧。</p>
              <button @click="navigate('menu')">去选餐</button>
            </StudentGlassPanel>
            <StudentGlassPanel
              as="article"
              material="content"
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
              <p class="small muted" v-if="order.status === 4">{{ pickupHint(order) }}</p>
              <p class="small muted" v-if="order.status === 6 && order.refundStatus === 2">已退回钱包 ¥{{ cents(order.refundAmount) }} · {{ order.refundReason }}</p>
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
                    v-if="order.status === 4" class="primary" :disabled="busy" @click="confirmPickup(order)">确认取餐</button
                  ><button
                    v-if="order.status === 1"
                    class="primary"
                    :disabled="busy"
                    @click="pay(order)"
                  >
                    钱包支付</button
                  ><button
                    v-if="order.status === 1"
                    :disabled="busy"
                    @click="cancel(order)"
                  >
                    取消订单
                  </button>
                </div>
              </div>
            </StudentGlassPanel>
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
          <StudentGlassPanel
            as="aside"
            material="raised"
            class="panel order-detail"
          >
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
                <p class="small">拿到餐品后，请在左侧订单点击「确认取餐」。</p>
              </div>
              <p v-else-if="detail.status === 5" class="success notice">
                {{ detail.pickedUpTime || !detail.completedTime ? "已完成自取，祝用餐愉快。" : "出餐已满 4 小时，订单已自动完成。" }}
              </p>
              <p v-if="[2, 3, 4].includes(detail.status)" class="small muted">
                如需退款，请联系商家协商。
                <a v-if="detail.merchantPhone" :href="'tel:' + detail.merchantPhone"><AppIcon name="phone" /> {{ detail.merchantPhone }}</a>
              </p>
              <p v-if="detail.status === 6 && detail.refundStatus === 2" class="small muted">
                退款 ¥{{ cents(detail.refundAmount) }} · {{ detail.refundReason }}
              </p>
              <p class="order-number small">订单号 {{ detail.number }}</p>
              <p v-for="line in detail.orderDetails || []" :key="line.id">
                {{ line.name }} <small>{{ line.dishFlavor }}</small> × {{ line.number }}
                <span class="muted"
                  >¥{{ cents(line.amount * line.number) }}</span
                >
              </p>
              <template v-if="Number(detail.couponAmount)">
                <p v-if="Number(detail.couponSummary?.platform_cents)">平台优惠：−¥{{ cents(detail.couponSummary.platform_cents) }}</p>
                <p v-if="Number(detail.couponSummary?.merchant_cents)">商家优惠：−¥{{ cents(detail.couponSummary.merchant_cents) }}</p>
                <p v-if="detail.status === 1 && detail.couponSummary?.deadline">优惠保留至 {{ detail.couponSummary.deadline.slice(11,16) }}</p>
              </template>
              <p v-if="Number(detail.couponSummary?.partialRefundCents)">已部分退款：¥{{ cents(detail.couponSummary.partialRefundCents) }}</p>
              <p>订单金额：¥{{ cents(detail.amount) }}</p>
              <p v-if="detail.remark">备注：{{ detail.remark }}</p>
              <p class="small muted">
                订单页每 10 秒更新一次，也可以手动刷新。
              </p></template
            >
            <div v-else class="empty detail-empty">
              <AppIcon name="orders" />
              <p>选择一笔订单，查看进度和取餐信息。</p>
            </div>
          </StudentGlassPanel>
        </div>
      </main>
      <StudentAssistant v-else-if="tab === 'assistant'" :busy="busy" @select="locateDish" />
      <StudentCoupons v-else-if="tab === 'coupons'" :merchant="selectedMerchant" :start-scoped="couponWindowOnly" :start-pack="couponPackOnly" @use="useCoupon" />
      <main v-else class="student-main wallet-main" :aria-busy="busy">
        <div class="heading">
          <div>
            <p class="eyebrow">CAMPUS WALLET <span>每笔收支，都有记录</span></p>
            <h1>我的钱包</h1>
            <p class="muted">查看当前余额与真实交易明细。</p>
          </div>
          <div class="coupon-menu-actions">
            <button type="button" :disabled="busy" @click="openCoupons(false,true)">我的优惠券</button>
            <button :disabled="busy" @click="run(loadWallet)">刷新余额</button>
          </div>
        </div>
        <div class="wallet-layout">
          <StudentGlassPanel
            as="section"
            material="balance"
            class="balance-card"
          >
            <span>当前余额（元）</span><strong>¥{{ yuan(balance) }}</strong>
            <WalletTools :student="user" @bound="user = $event" @paid="refreshCredit" />
          </StudentGlassPanel>
          <StudentGlassPanel
            as="section"
            material="content"
            class="panel ledger"
          >
            <div class="ledger-heading">
              <h2>钱包明细</h2>
              <span>本页 {{ records.length }} 条记录</span>
            </div>
            <p v-if="!records.length" class="empty">暂无收支记录</p>
            <div
              v-for="record in records"
              :key="record.id"
              class="ledger-row"
              :class="{ income: Number(record.amount) > 0 }"
            >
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
                <p class="small muted">
                  余额 ¥{{ yuan(record.balance_after) }}
                </p>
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
          </StudentGlassPanel>
        </div>
      </main>
    </template>
    <button
      v-if="pilot"
      class="mobile-basket glass-surface"
      @click="showBasket"
    >
      <AppIcon name="bag" /><span
        >购物车 <small>{{ cartCount }} 份</small></span
      ><strong>¥{{ cents(cartTotal) }}</strong
      ><AppIcon name="arrow" />
    </button>
    <GlassConfirm v-if="pilot" ref="clearConfirmation" />
    <ForumLauncher v-if="user" role="student" :get-token="session.get" :basket-visible="pilot" />
    <footer>
      <span class="footer-caption"
        >校园食堂订餐系统 · 学生 Web 端 · 到店自取</span
      >
    </footer>
  </div>
</template>
