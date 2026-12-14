package com.java_project.reggie.controller;
import com.java_project.reggie.common.*;
import com.java_project.reggie.entity.User;
import com.java_project.reggie.service.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.util.*;
/** 钱包接口只允许本地余额支付，所有资金更新委托事务服务。 */
@RestController
@RequestMapping("/payment")
public class PaymentController {
 private final WalletService wallet;
 private final UserService users;
 private final JdbcTemplate jdbc;
 private final AuthHelper auth;
 public PaymentController(WalletService wallet,UserService users,JdbcTemplate jdbc,AuthHelper auth) { this.wallet=wallet;this.users=users;this.jdbc=jdbc;this.auth=auth; }
 @PostMapping("/pay")
 public R<Map<String,Object>> pay(@RequestBody Map<String,Object> p) {
  if(!"3".equals(String.valueOf(p.getOrDefault("payMethod",3)))) throw new CustomException("只支持钱包支付");
  return payment(wallet.pay(id(p,"orderId")));
 }
 @PostMapping("/balance")
 public R<Map<String,Object>> payByBalance(@RequestBody Map<String,Object> p) { return payment(wallet.pay(id(p,"orderId"))); }
 private R<Map<String,Object>> payment(Map<String,Object> result) {
  return Boolean.FALSE.equals(result.get("success")) ? R.error((String)result.get("message")) : R.success(result);
 }
 @GetMapping("/balance")
 public R<Map<String,Object>> getBalance() {
  if(!BaseContext.isStudent()) throw new CustomException("仅学生可以查看个人钱包");
  User u=users.getById(BaseContext.getThreadLocal());
  Map<String,Object> result=new HashMap<>();result.put("userId",u.getId());result.put("balance",u.getBalance());return R.success(result);
 }
 @GetMapping("/records")
 public R<List<Map<String,Object>>> records(@RequestParam(required=false) Long userId,@RequestParam(defaultValue="1") int page) {
  Long id=BaseContext.getThreadLocal();
  if(auth.isAdmin()) { if(userId==null) throw new CustomException("请指定用户ID"); id=userId; }
  else if(!BaseContext.isStudent() || (userId!=null && !userId.equals(id))) throw new CustomException("无权查询此钱包");
  if(page<1 || page>10000) throw new CustomException("页码无效");
  return R.success(jdbc.queryForList("SELECT b.id,b.user_id,b.amount,b.type,b.balance_before,b.balance_after,b.description,COALESCE(b.order_id,p.order_id) AS order_id,b.create_time FROM balance_record b LEFT JOIN coupon_partial_refund p ON p.ledger_id=b.id WHERE b.user_id=? ORDER BY b.create_time DESC,b.id DESC LIMIT 50 OFFSET ?",id,(page-1)*50));
 }
 @PostMapping("/simulate-recharge")
 public R<Map<String,Object>> simulateRecharge(@RequestBody Map<String,String> input) {
  return R.success(wallet.simulateRecharge(input.get("amount"),input.get("channel"),input.get("requestId")));
 }
 @PostMapping("/adjust")
 public R<Map<String,Object>> adjust(@RequestBody Map<String,Object> p) {
  return R.success(wallet.adjust(id(p,"userId"),new BigDecimal(String.valueOf(p.get("balance"))),string(p,"requestId"),string(p,"reason"),
      p.get("expectedBalance")==null?null:new BigDecimal(String.valueOf(p.get("expectedBalance")))));
 }
 @PostMapping("/refund/{id}")
 public R<Map<String,Object>> refund(@PathVariable Long id,@RequestBody Map<String,Object> p) { return R.success(wallet.refund(id,string(p,"reason"))); }
 @PostMapping("/refund/{id}/items")
 public R<Map<String,Object>> partialRefund(@PathVariable Long id,@RequestBody com.java_project.reggie.coupons.CouponModels.Refund request) {
  return R.success(wallet.partialRefund(id,request));
 }
 @PostMapping("/mock") public R<String> mockPay() { return R.error("第三方模拟支付已关闭"); }
 @PostMapping("/recharge") public R<String> recharge() { return R.error("自主充值已关闭"); }
 private Long id(Map<String,Object> p,String key) {
  try { return Long.valueOf(String.valueOf(p.get(key))); } catch(RuntimeException e) { throw new CustomException("ID参数无效"); }
 }
 private String string(Map<String,Object> p,String key) { return p.get(key)==null?null:String.valueOf(p.get(key)); }
}
