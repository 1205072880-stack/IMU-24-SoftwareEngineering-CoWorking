<script setup>
import { ref } from "vue";
import { api } from "../api";
import { requestKey } from "../../../shared/forum/forum-api";
const props = defineProps({ student: Object });
const emit = defineEmits(["bound","paid"]);
const amount = ref("20"), channel = ref("wechat"), number = ref("");
const busy = ref(false), note = ref(""), confirm = ref(null);
let key, fingerprint;
async function bind() {
  if (busy.value || !window.confirm("确认绑定学号 " + number.value + "？绑定后不可自行更改。")) return;
  busy.value = true;
  try {
    emit("bound", await api("/userAuth/student-number","POST",{studentNo:number.value}));
    note.value = "绑定成功，下次可以用学号登录。";
  } catch(e) { note.value = e.message; } finally { busy.value = false; }
}
function review() {
  if (!/^\d{1,4}(\.\d{1,2})?$/.test(amount.value) || Number(amount.value)<=0 || Number(amount.value)>1000) {
    note.value = "请输入 0.01 至 1000 元，最多两位小数";
    return;
  }
  note.value = "";
  confirm.value.showModal();
}
async function pay() {
  if (busy.value) return;
  const sign = [props.student.id,channel.value,amount.value].join(":");
  if (sign !== fingerprint) { key=requestKey(); fingerprint=sign; }
  busy.value=true;
  try {
    const data=await api("/payment/simulate-recharge","POST",{channel:channel.value,amount:amount.value,requestId:key});
    fingerprint=null;
    note.value="已模拟充值 ¥"+Number(amount.value).toFixed(2);
    emit("paid",data.balance);
  } catch(e) { note.value=e.message; }
  finally { busy.value=false; confirm.value.close(); }
}
</script>
<template>
  <div class="wallet-tools">
    <form v-if="!student.studentNo" @submit.prevent="bind">
      <label>补绑学号<input v-model.trim="number" placeholder="10 位数字学号" pattern="[0-9]{10}" inputmode="numeric" maxlength="10" required /></label>
      <button :disabled="busy">确认绑定</button>
    </form>
    <form @submit.prevent="review">
      <label>模拟充值金额（元）<input v-model.trim="amount" inputmode="decimal" maxlength="7" required /></label>
      <div class="channels">
        <button type="button" v-for="(label,id) in {wechat:'微信支付',alipay:'支付宝'}" :key="id" :aria-pressed="channel===id" @click="channel=id">{{ label }}</button>
      </div>
      <button class="primary" :disabled="busy">模拟充值</button>
      <small>仅限课程演示，不会实际扣款。单笔最多 1000 元。</small>
    </form>
    <output aria-live="polite">{{ note }}</output>
    <dialog ref="confirm" @cancel="busy && $event.preventDefault()" aria-label="确认模拟充值">
      <h3>确认模拟充值</h3>
      <p>{{channel==='wechat'?'微信支付':'支付宝'}} · ¥{{ Number(amount).toFixed(2) }}</p>
      <p>仅增加校园钱包演示余额，不会真实扣款。</p>
      <div class="channels"><button :disabled="busy" @click="confirm.close()">取消</button>
      <button class="primary" :disabled="busy" @click="pay">{{busy?'处理中…':'确认充值'}}</button></div>
    </dialog>
  </div>
</template>
<style scoped>
.wallet-tools{margin-top:18px;text-align:left;font-size:14px;line-height:1.6}
.wallet-tools form,.wallet-tools label{display:grid;gap:9px}
.wallet-tools form{border-top:1px solid #abc5e369;padding-block:16px}
.wallet-tools .channels{display:flex;gap:8px}
.wallet-tools :is(input,button){width:100%;min-width:0;border-radius:10px;padding:10px;background:#fff;color:#163153;border:1px solid #ccd9ec;font:inherit}
.wallet-tools button[aria-pressed=true]{background:#e3eeff;color:#1948a0;box-shadow:inset 0 0 0 2px #3676dd}
.wallet-tools button.primary{background:#215ab9;color:white;border-color:#639dff}
.wallet-tools dialog{margin:auto;background:#fff;color:#193456;border:none;border-radius:20px;padding:26px;max-width:90vw}
.wallet-tools dialog::backdrop{background:#12274165;backdrop-filter:blur(5px)}
.wallet-tools dialog[open] p{margin:14px 0;color:#334962!important;text-shadow:none}
</style>
