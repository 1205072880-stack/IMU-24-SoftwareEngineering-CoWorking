package com.java_project.reggie.service;
import com.java_project.reggie.common.*;
import com.java_project.reggie.coupons.CouponCheckoutService;
import com.java_project.reggie.coupons.CouponRefundService;
import com.java_project.reggie.coupons.CouponModels.Refund;
import org.springframework.transaction.annotation.Isolation;
import com.java_project.reggie.entity.*;
import com.java_project.reggie.mapper.OrderMapper;
import com.java_project.reggie.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
/** 订单锁在前、账户锁在后；金额与流水在同一数据库事务提交。 */
@Service
public class WalletService {
 private final JdbcTemplate jdbc;
 private final OrderMapper orders;
 private final UserMapper users;
 private final AuthHelper auth;
 private final MerchantSettingsService settings;
 @org.springframework.beans.factory.annotation.Autowired private CouponCheckoutService coupons;
 @org.springframework.beans.factory.annotation.Autowired private CouponRefundService partials;
 public WalletService(JdbcTemplate jdbc,OrderMapper orders,UserMapper users,AuthHelper auth,MerchantSettingsService settings) {
  this.jdbc=jdbc; this.orders=orders; this.users=users; this.auth=auth; this.settings=settings;
 }
 /** 第一步锁订单验归属；第二步锁账户扣款；第三步更新订单和唯一流水。 */
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Map<String,Object> pay(Long id) {
  requireStudent();
  Orders o=lockOrder(id);
  if(!Objects.equals(o.getUserId(),BaseContext.getThreadLocal())) throw new CustomException("无权支付此订单");
  if(o.getStatus()>=2 && o.getStatus()<=5) {
   if(ledgerCount(id,2)!=1 || Integer.valueOf(2).equals(o.getRefundStatus())) throw new CustomException("订单付款记录异常或已退款");
   return result(o.getId(),o.getStatus(),users.selectById(o.getUserId()).getBalance());
  }
  if(o.getStatus()!=1) throw new CustomException("订单已取消或状态不允许支付");
  // 和停用窗口操作串行，防止待付款订单在停业后扣款。
  if(o.getMerchantId()!=null && !Integer.valueOf(1).equals(jdbc.queryForObject(
    "SELECT status FROM merchant WHERE id=? FOR UPDATE",Integer.class,o.getMerchantId())))
   throw new CustomException("窗口已停止营业，请取消订单");
  BigDecimal amount=yuan(o.getAmount());
  User u=lockUser(o.getUserId());
  String couponProblem=couponOrder(o)?coupons.paymentProblem(o):null;
  if(couponProblem!=null) return failPending(o,couponProblem+"，订单已取消");
  if(u.getBalance().compareTo(amount)<0) {
   if(couponOrder(o)) return failPending(o,"余额不足，订单已取消，未扣款");
   throw new CustomException("余额不足");
  }
  BigDecimal after=u.getBalance().subtract(amount);
  writeBalance(u.getId(),after);
  int status=2;
  MerchantSettings cfg=o.getMerchantId()==null?null:settings.getByMerchantId(o.getMerchantId());
  if(cfg!=null && Integer.valueOf(1).equals(cfg.getAutoAcceptOrder())) status=3;
  must(jdbc.update("UPDATE orders SET status=?,pay_method=3,checkout_time=NOW(),accepted_time=CASE WHEN ?=3 THEN NOW() ELSE NULL END WHERE id=? AND status=1",status,status,id));
  ledger(u,after,amount.negate(),2,id,"钱包支付",null);
  if(couponOrder(o)) coupons.redeem(o);
  // 第四步：提交成功后通知商家，回滚或重复付款不发送新单。
  final Map<String,Object> notification=new HashMap<>();
  notification.put("id",id.toString()); notification.put("number",o.getNumber()); notification.put("amount",o.getAmount()); notification.put("status",status);
  if(org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
   org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization() {
    @Override public void afterCommit() { com.java_project.reggie.websocket.OrderWebSocketHandler.sendNewOrderNotification(o.getMerchantId(),notification); }
   });
  }
  return result(id,status,after);
 }
 /** 学生只可取消未支付订单，付款后由窗口协商退款。 */
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void cancel(Long id) {
  requireStudent(); Orders o=lockOrder(id);
  if(!Objects.equals(o.getUserId(),BaseContext.getThreadLocal())) throw new CustomException("无权取消此订单");
  if(o.getStatus()==6) return;
  if(o.getStatus()!=1) throw new CustomException("已付款，请联系商家协商退款");
  releaseCoupon(o);
  must(jdbc.update("UPDATE orders SET status=6 WHERE id=?",id));
 }
 /** 商家/管理员退款；只有该商家的订单可以被操作，唯一退款流水保证幂等。 */
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Map<String,Object> refund(Long id,String reason) {
  Orders o=lockOrder(id); requireOperator(o);
  if(reason==null || reason.trim().isEmpty() || reason.length()>150) throw new CustomException("退款原因必须为1至150字");
  if(o.getStatus()==1) throw new CustomException("未支付订单不可退款");
  if(o.getStatus()==5 && !"admin".equals(BaseContext.getRole())) throw new CustomException("订单已完成，无法退款并取消");
  if(o.getStatus()==6) {
   if(!Integer.valueOf(2).equals(o.getRefundStatus())) throw new CustomException("订单已取消");
   return result(id,6,lockUser(o.getUserId()).getBalance());
  }
  BigDecimal balance=refundLocked(o,reason);
  releaseCoupon(o);
  must(jdbc.update("UPDATE orders SET status=6 WHERE id=?",id));
  return result(id,6,balance);
 }
 /** 退款申请只记录申请状态，资金在退款审核接口中原子回补。 */
 @Transactional
 public void requestRefund(Long id,String reason) {
  requireStudent(); Orders o=lockOrder(id);
  if(!Objects.equals(o.getUserId(),BaseContext.getThreadLocal())) throw new CustomException("无权操作此订单");
  if(o.getStatus()<2 || o.getStatus()>5 || ledgerCount(id,2)!=1) throw new CustomException("订单不可申请退款");
  if(Integer.valueOf(2).equals(o.getRefundStatus())) throw new CustomException("订单已退款");
  if(reason==null || reason.trim().isEmpty() || reason.length()>150) throw new CustomException("请填写退款原因");
  if(Integer.valueOf(1).equals(o.getRefundStatus())) return;
  must(jdbc.update("UPDATE orders SET refund_status=1,refund_reason=? WHERE id=?",reason,id));
 }
 /** 课程模拟，不访问第三方支付。相同用户的入账请求与余额变更串行处理。 */
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Map<String,Object> simulateRecharge(String value,String channel,String requestId) {
  requireStudent();
  if(value==null || !value.matches("[0-9]{1,4}(\\.[0-9]{1,2})?")) throw new CustomException("请输入有效的充值金额");
  BigDecimal amount=new BigDecimal(value);
  if(amount.signum()<=0 || amount.compareTo(new BigDecimal("1000"))>0) throw new CustomException("单笔模拟充值范围为 0.01 至 1000 元");
  if(!"wechat".equals(channel) && !"alipay".equals(channel)) throw new CustomException("请选择模拟充值方式");
  if(requestId==null || !requestId.matches("[a-zA-Z0-9_-]{8,64}")) throw new CustomException("充值请求编号无效");
  User u=lockUser(BaseContext.getThreadLocal());
  String key="demo:"+u.getId()+":"+requestId;
  String reason="模拟充值 · "+("wechat".equals(channel)?"微信支付":"支付宝");
  List<Map<String,Object>> rows=jdbc.queryForList("SELECT amount,description FROM balance_record WHERE request_key=?",key);
  if(!rows.isEmpty()) {
   if(amount.compareTo((BigDecimal)rows.get(0).get("amount"))!=0 || !reason.equals(rows.get(0).get("description")))
    throw new CustomException("充值请求编号已被使用");
   return result(null,null,u.getBalance());
  }
  BigDecimal after=u.getBalance().add(amount);
  if(after.compareTo(new BigDecimal("99999999.99"))>0) throw new CustomException("余额超出上限");
  writeBalance(u.getId(),after);
  ledger(u,after,amount,1,null,reason,key);
  return result(null,null,after);
 }
 /** 管理员用请求编号调整余额；重试同一编号不会重复覆盖后续消费。 */
 @Transactional
 public Map<String,Object> adjust(Long userId,BigDecimal target,String requestId,String reason,BigDecimal expectedBalance) {
  if(!auth.isAdmin()) throw new CustomException("仅管理员可以调整余额");
  if(target==null || target.signum()<0 || target.compareTo(new BigDecimal("99999999.99"))>0 || target.scale()>2) throw new CustomException("余额金额无效");
  if(requestId==null || !requestId.matches("[A-Za-z0-9_-]{8,64}") || reason==null || reason.trim().isEmpty() || reason.length()>150) throw new CustomException("需要8至64位请求编号和调整原因");
  String key="adjust:"+BaseContext.getThreadLocal()+":"+requestId;
  User u=lockUser(userId);
  List<Map<String,Object>> previous=jdbc.queryForList("SELECT user_id,balance_after,description FROM balance_record WHERE request_key=?",key);
  if(!previous.isEmpty()) {
   Map<String,Object> row=previous.get(0);
   if(!userId.toString().equals(row.get("user_id").toString()) || target.compareTo((BigDecimal)row.get("balance_after"))!=0 || !reason.equals(row.get("description"))) throw new CustomException("请求编号已用于不同的调整");
   return result(null,null,(BigDecimal)row.get("balance_after"));
  }
   if(expectedBalance!=null && u.getBalance().compareTo(expectedBalance)!=0) throw new CustomException("余额已发生变化，请刷新钱包后重新确认调整");
   BigDecimal after=target.setScale(2);
  writeBalance(userId,after); ledger(u,after,after.subtract(u.getBalance()),4,null,reason,key);
  return result(null,null,after);
 }
 /** 状态变更和取消退款共用订单锁，防止付款/接单/退款互相覆盖。 */
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public boolean transition(Long id,Integer target) {
  Orders o=lockOrder(id); requireOperator(o);
  if(target==null) throw new CustomException("缺少目标状态");
  int current=o.getStatus();
  if(target==5) throw new CustomException("请由学生本人确认取餐");
  if(current==target) return true;
  if(!((current==2 && (target==3 || target==6)) || (current==3 && (target==4 || target==6)))) throw new CustomException("订单状态流转非法");
  if(target==6) { refundLocked(o,"商家拒单或取消"); releaseCoupon(o); }
  must(jdbc.update("UPDATE orders SET status=?,accepted_time=CASE WHEN ?=3 THEN NOW() ELSE accepted_time END,completed_time=CASE WHEN ?=4 THEN NOW() ELSE completed_time END WHERE id=? AND status=?",target,target,target,id,current));
  return true;
 }

 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void confirmPickup(Long id) {
  requireStudent();
  Orders order=lockOrder(id);
  if(!Objects.equals(order.getUserId(),BaseContext.getThreadLocal())) throw new CustomException("无权确认此订单");
  if(order.getStatus()==5) return;
  if(order.getStatus()!=4) throw new CustomException("仅待取餐订单可以确认取餐");
  finishPickup(order,false);
 }

 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void completeExpiredPickup(Long id) {
  Orders order=lockOrder(id);
  if(order.getStatus()==4) finishPickup(order,true);
 }

 // 持有订单锁后再校验时间，和手动取餐、退款互斥。自动完成不伪造学生取餐时间。
 private void finishPickup(Orders order,boolean automatic) {
  String sql="UPDATE orders SET status=5,picked_up_time="+(automatic?"NULL":"NOW()")+" WHERE id=? AND status=4";
  if(automatic) sql+=" AND completed_time<=DATE_SUB(NOW(),INTERVAL 4 HOUR)";
  if(jdbc.update(sql,order.getId())==1)
   must(jdbc.update("UPDATE user SET exp=COALESCE(exp,0)+10 WHERE id=?",order.getUserId()));
 }

 /** 已持有订单锁后调用，统一按照实扣金额退款，不能信任客户端退款金额。 */
 private BigDecimal refundLocked(Orders o,String reason) {
  User u=lockUser(o.getUserId());
  if(ledgerCount(o.getId(),3)==1) return u.getBalance();
  BigDecimal original=paidAmount(o.getId());
  BigDecimal amount=original.subtract(BigDecimal.valueOf(partials.refunded(o.getId()),2));
  if(amount.signum()<0) throw new CustomException("累计退款超过实付金额");
  BigDecimal after=u.getBalance().add(amount);
  writeBalance(u.getId(),after); ledger(u,after,amount,3,o.getId(),reason,null);
  must(jdbc.update("UPDATE orders SET refund_status=2,refund_reason=?,refund_amount=?,refund_time=NOW() WHERE id=?",reason,original.movePointRight(2),o.getId()));
  return after;
 }
 private void releaseCoupon(Orders o) {
  if(couponOrder(o)) coupons.release(o);
  if(o.getUserCouponId()!=null) jdbc.update("UPDATE user_coupon SET status=0,used_time=NULL,order_id=NULL WHERE id=? AND order_id=? AND user_id=? AND status=1",o.getUserCouponId(),o.getId(),o.getUserId());
 }
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Map<String,Object> partialRefund(Long id,Refund request) {
  Orders order=lockOrder(id);
  requireOperator(order);
  User user=lockUser(order.getUserId());
  CouponRefundService.Partial plan=partials.prepare(order,request,paidAmount(id).movePointRight(2).longValueExact());
  Long refundId=plan.getPreviousId();
  if(refundId==null) {
   BigDecimal amount=BigDecimal.valueOf(plan.getCents(),2);
   BigDecimal balance=user.getBalance().add(amount);
   writeBalance(user.getId(),balance);
   long ledgerId=ledger(user,balance,amount,5,null,"订单 "+order.getNumber()+" 部分退款: "+plan.getReason(),null);
   refundId=partials.save(id,ledgerId,plan);
  }
  Map<String,Object> result=new LinkedHashMap<>();
  result.put("refundId",refundId);
  result.put("orderId",id);
  result.put("refundCents",plan.getCents());
  return result;
 }

 @Transactional(isolation=Isolation.READ_COMMITTED)
 public void expireCouponOrder(Long id) {
  Orders order=lockOrder(id);
  if(order.getStatus()!=1 || !couponOrder(order)) return;
  lockUser(order.getUserId());
  if(coupons.paymentProblem(order)!=null) failPending(order,"优惠券支付时限已过");
 }

 private Map<String,Object> failPending(Orders order,String reason) {
  releaseCoupon(order);
  must(jdbc.update("UPDATE orders SET status=6 WHERE id=? AND status=1",order.getId()));
  Map<String,Object> result=new LinkedHashMap<>();
  result.put("success",false);
  result.put("message",reason);
  return result;
 }

 private BigDecimal paidAmount(Long id) {
  List<BigDecimal> payments=jdbc.query("SELECT amount FROM balance_record WHERE order_id=? AND type=2",
   (rs,n)->rs.getBigDecimal(1),id);
  if(payments.size()!=1 || payments.get(0).signum()>0) throw new CustomException("缺少有效实扣流水");
  return payments.get(0).negate();
 }

 private boolean couponOrder(Orders order) {
  return order.getUserCouponId()==null && order.getCouponAmount()!=null && order.getCouponAmount().signum()>0;
 }

 private void requireStudent() { if(!BaseContext.isStudent()) throw new CustomException("仅学生可以操作个人钱包"); }
 private void requireOperator(Orders o) { if(!auth.canAccessMerchant(o.getMerchantId())) throw new CustomException("无权操作此订单"); }
 private Orders lockOrder(Long id) {
  if(id==null) throw new CustomException("缺少订单ID");
  Orders o=orders.selectForUpdate(id); if(o==null) throw new CustomException("订单不存在"); return o;
 }
 private User lockUser(Long id) {
  if(id==null) throw new CustomException("缺少用户ID");
  User u=users.selectForUpdate(id); if(u==null || u.getBalance()==null) throw new CustomException("账户不存在或余额异常"); return u;
 }
 private int ledgerCount(Long id,int type) { return jdbc.queryForObject("SELECT COUNT(*) FROM balance_record WHERE order_id=? AND type=?",Integer.class,id,type); }
 private BigDecimal yuan(BigDecimal cents) {
  if(cents==null || cents.signum()<0 || cents.stripTrailingZeros().scale()>0) throw new CustomException("订单金额必须为非负整数分");
  return cents.divide(new BigDecimal("100"),2,RoundingMode.UNNECESSARY);
 }
 private void writeBalance(Long id,BigDecimal value) { must(jdbc.update("UPDATE user SET balance=? WHERE id=?",value,id)); }
 private void must(int rows) { if(rows!=1) throw new CustomException("数据已变化，请重试"); }
 private long ledger(User before,BigDecimal after,BigDecimal delta,int type,Long orderId,String reason,String key) {
  long id=IdWorker.getId();
  must(jdbc.update("INSERT INTO balance_record (id,user_id,amount,type,balance_before,balance_after,description,order_id,operator_id,operator_type,request_key) VALUES (?,?,?,?,?,?,?,?,?,?,?)",id,before.getId(),delta,type,before.getBalance(),after,reason,orderId,BaseContext.getThreadLocal(),BaseContext.getType(),key));
  return id;
 }
 private Map<String,Object> result(Long id,Integer status,BigDecimal balance) {
  Map<String,Object> r=new HashMap<>(); r.put("orderId",id); r.put("status",status); r.put("balance",balance); r.put("success",true); return r;
 }
}
