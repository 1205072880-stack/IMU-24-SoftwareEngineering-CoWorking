package com.java_project.reggie.service.impl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.java_project.reggie.common.*;
import com.java_project.reggie.coupons.CouponCheckoutService;
import com.java_project.reggie.coupons.CouponModels.Basket;
import com.java_project.reggie.coupons.CouponModels.Plan;
import com.java_project.reggie.coupons.CouponModels.Quote;
import com.java_project.reggie.coupons.CouponModels.Selection;
import com.java_project.reggie.entity.*;
import com.java_project.reggie.mapper.*;
import com.java_project.reggie.service.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
@Service
public class OrderServiceImpl extends ServiceImpl<OrderMapper,Orders> implements OrderService {
 @Autowired private ShoppingCartService carts;
 @Autowired private PricingService pricing;
 @Autowired private UserMapper users;
 @Autowired private AddressService addresses;
 @Autowired private OrderDtailService details;
 @Autowired private MerchantService merchants;
 @Autowired private CanteenService canteens;
 @Autowired private JdbcTemplate jdbc;
 @Autowired private CouponCheckoutService checkout;
 /** 第一步锁定购物车，第二步重新定价与验归属，第三步同事务保存订单明细。 */
 @Transactional(isolation = Isolation.READ_COMMITTED)
 public Orders submit(Orders input) {
  if(!BaseContext.isStudent()) throw new CustomException("仅学生可以下单");
  Long uid=BaseContext.getThreadLocal();User user=users.selectForUpdate(uid);
  if(user==null || !Integer.valueOf(1).equals(user.getStatus())) throw new CustomException("账户不可用");
  String requestId=input.getCheckoutRequestId();
  if(requestId!=null) {
   Long previous=checkout.previousOrder(uid,requestId);
   if(previous!=null) {
    Orders existing=getById(previous);
    checkout.confirmRetry(existing,input);
    existing.setCouponSummary(checkout.summary(existing));
    return existing;
   }
  }
  LambdaQueryWrapper<ShoppingCart> filter=cartFilter(uid);
  Orders order=new Orders(); order.setId(IdWorker.getId());order.setNumber(order.getId().toString());
  order.setUserId(uid);order.setOrderTime(LocalDateTime.now());order.setStatus(1);order.setPayMethod(3);
  order.setUserName(user.getName());order.setConsignee(user.getName());order.setPhone(user.getPhone());
  order.setDeliveryType(input.getDeliveryType()==null?1:input.getDeliveryType());
  if(order.getDeliveryType()!=1 && order.getDeliveryType()!=2) throw new CustomException("配送方式无效");
  order.setAddress("到店自取");order.setDeliveryFee(BigDecimal.ZERO);
  if(order.getDeliveryType()==2) {
   AddressBook a=input.getAddressBookId()==null?null:addresses.getById(input.getAddressBookId());
   if(a==null || !uid.equals(a.getUserId())) throw new CustomException("地址不属于当前用户");
   order.setAddressBookId(a.getId());order.setAddress(a.getDetail());order.setConsignee(a.getConsignee());order.setPhone(a.getPhone());order.setDeliveryFee(new BigDecimal("300"));
  }
  int type=input.getOrderType()==null?1:input.getOrderType();
  if(type!=1 && type!=2) throw new CustomException("订单类型无效");
  order.setOrderType(type);
  if(type==2) {
   LocalDateTime time=input.getScheduledTime();
   if(time==null || time.isBefore(LocalDateTime.now()) || time.isAfter(LocalDateTime.now().plusDays(7))) throw new CustomException("预约时间必须在未来7天内");
   order.setScheduledTime(time);
  }
  if(input.getRemark()!=null && input.getRemark().length()>100) throw new CustomException("备注最多100字");
  order.setRemark(input.getRemark());
  Basket basket=cartBasket(uid,order.getId());
  BigDecimal total=BigDecimal.valueOf(basket.getSubtotalCents());
  List<OrderDetail> lines=basket.getLines();
  order.setMerchantId(basket.getMerchantId());order.setCanteenId(basket.getCanteenId());
  Plan plan=checkout.prepare(uid,basket,Boolean.TRUE.equals(input.getCouponAutomatic()),input.getCouponTicketIds());
  Merchant merchant=merchants.getById(order.getMerchantId());order.setMerchantName(merchant.getName());
  Canteen canteen=canteens.getById(order.getCanteenId());if(canteen!=null) order.setCanteenName(canteen.getName());
  BigDecimal discount=BigDecimal.valueOf(plan.discount());
  if(input.getUserCouponId()!=null) {
   if(plan.discount()>0 || input.getCouponTicketIds()!=null || input.getCouponAutomatic()!=null)
    throw new CustomException("新旧优惠券不能混用");
   List<Map<String,Object>> coupons=jdbc.queryForList("SELECT uc.user_id,uc.status,CASE WHEN uc.expire_time>NOW() THEN 1 ELSE 0 END AS not_expired,c.amount,c.min_amount,c.status AS coupon_status,c.merchant_id AS coupon_merchant FROM user_coupon uc JOIN coupon c ON c.id=uc.coupon_id WHERE uc.id=? FOR UPDATE",input.getUserCouponId());
   if(coupons.size()!=1) throw new CustomException("优惠券不存在");
   Map<String,Object> c=coupons.get(0);
   if(!uid.toString().equals(String.valueOf(c.get("user_id"))) || !"0".equals(String.valueOf(c.get("status"))) || !"1".equals(String.valueOf(c.get("not_expired")))) throw new CustomException("优惠券不属于当前用户、已使用或已过期");
   if(!"1".equals(String.valueOf(c.get("coupon_status"))) || (c.get("coupon_merchant")!=null && !order.getMerchantId().toString().equals(c.get("coupon_merchant").toString()))) throw new CustomException("优惠券未启用或不适用此商家");
   if(total.compareTo((BigDecimal)c.get("min_amount"))<0) throw new CustomException("未达到优惠券门槛");
   discount=(BigDecimal)c.get("amount");if(discount==null || discount.signum()<0 || discount.stripTrailingZeros().scale()>0) throw new CustomException("优惠券金额配置错误");
   discount=discount.min(total);
   order.setUserCouponId(input.getUserCouponId());
  }
  order.setCouponAmount(discount);order.setAmount(total.add(order.getDeliveryFee()).subtract(discount).max(BigDecimal.ZERO));
  if(order.getAmount().compareTo(new BigDecimal("99999999"))>0) throw new CustomException("订单金额超出限制");
  if(input.getExpectedPayableCents()!=null && input.getExpectedPayableCents()!=order.getAmount().longValueExact())
   throw new CustomException("价格或优惠已变更，请重新确认结算金额");
  if(!save(order) || !details.saveBatch(lines)) throw new CustomException("订单保存失败");
  if(order.getUserCouponId()!=null && jdbc.update("UPDATE user_coupon SET status=1,used_time=NOW(),order_id=? WHERE id=? AND status=0 AND user_id=?",order.getId(),order.getUserCouponId(),uid)!=1) throw new CustomException("优惠券状态已变化");
  if(order.getUserCouponId()==null) checkout.record(order,basket,plan,requestId);
  carts.remove(filter);
  return order;
 }

 @Override
 @Transactional(isolation = Isolation.READ_COMMITTED)
 public Quote quoteCoupons(Selection selection) {
  if(!BaseContext.isStudent()) throw new CustomException("仅学生可以试算购物车");
  Long uid=BaseContext.getThreadLocal();
  if(users.selectForUpdate(uid)==null) throw new CustomException("账户不存在");
  return checkout.quote(uid,cartBasket(uid,null),selection);
 }

 private LambdaQueryWrapper<ShoppingCart> cartFilter(Long uid) {
  return new LambdaQueryWrapper<ShoppingCart>().eq(ShoppingCart::getUserId,uid)
   .orderByAsc(ShoppingCart::getDishId).orderByAsc(ShoppingCart::getSetmealId).orderByAsc(ShoppingCart::getId);
 }

 private Basket cartBasket(Long uid,Long orderId) {
  List<ShoppingCart> items=carts.list(cartFilter(uid));
  if(items.isEmpty()) throw new CustomException("购物车为空");
  Long merchantId=null,canteenId=null;
  long total=0;
  List<OrderDetail> lines=new ArrayList<>();
  for(ShoppingCart item:items) {
   if(item.getNumber()==null || item.getNumber()<1 || item.getNumber()>99) throw new CustomException("购物车数量无效");
   ShoppingCart quote=pricing.quote(item);
   if(merchantId!=null && !merchantId.equals(quote.getMerchantId())) throw new CustomException("一个订单不能跨商家");
   merchantId=quote.getMerchantId();canteenId=quote.getCanteenId();
   if(quote.getAmount().compareTo(BigDecimal.valueOf(99999999))>0) throw new CustomException("商品金额超出限制");
   total+=quote.getAmount().longValueExact()*item.getNumber();
   if(total>99999999) throw new CustomException("商品总金额超出限制");
   OrderDetail line=new OrderDetail();line.setId(orderId==null?item.getId():IdWorker.getId());line.setOrderId(orderId);
   line.setDishId(quote.getDishId());line.setSetmealId(quote.getSetmealId());line.setName(quote.getName());
   line.setImage(quote.getImage());line.setDishFlavor(quote.getDishFlavor());line.setNumber(item.getNumber());line.setAmount(quote.getAmount());
   lines.add(line);
  }
  return new Basket(merchantId,canteenId,lines,total);
 }
 /** 旧接口保留，但拒绝不受保护的通用状态修改；使用 WalletService.transition。 */
 public boolean updateOrderStatus(Long id,Integer status) { throw new CustomException("请使用受保护的订单状态服务"); }
}
