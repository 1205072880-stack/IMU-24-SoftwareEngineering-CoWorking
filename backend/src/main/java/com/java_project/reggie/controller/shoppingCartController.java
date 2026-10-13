package com.java_project.reggie.controller;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.java_project.reggie.common.*;
import com.java_project.reggie.entity.ShoppingCart;
import com.java_project.reggie.mapper.UserMapper;
import com.java_project.reggie.service.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.*;
@RestController
@RequestMapping("/shoppingCart")
public class shoppingCartController {
 private final ShoppingCartService carts;
 private final PricingService pricing;
 private final UserMapper users;
 public shoppingCartController(ShoppingCartService carts,PricingService pricing,UserMapper users) {this.carts=carts;this.pricing=pricing;this.users=users;}
 /** 第一步锁用户购物车；第二步服务器定价；第三步更新数量。 */
 @PostMapping("/add") @Transactional
 public R<ShoppingCart> add(@RequestBody ShoppingCart input) {
  lock(); ShoppingCart item=pricing.quote(input);
  List<ShoppingCart> existing=carts.list(mine());
  for(ShoppingCart old:existing) {
   if(!Objects.equals(item.getMerchantId(),old.getMerchantId())) throw new CustomException("请先清空其他商家的购物车");
   if(Objects.equals(item.getDishId(),old.getDishId()) && Objects.equals(item.getSetmealId(),old.getSetmealId()) && Objects.equals(item.getDishFlavor(),old.getDishFlavor())) {
    if(old.getNumber()==null || old.getNumber()>=99) throw new CustomException("商品数量最多99份");
    item.setId(old.getId());item.setUserId(BaseContext.getThreadLocal());item.setNumber(old.getNumber()+1);
    carts.updateById(item);return R.success(item);
   }
  }
  item.setUserId(BaseContext.getThreadLocal());item.setNumber(1);item.setCreateTime(LocalDateTime.now());carts.save(item);return R.success(item);
 }
 @GetMapping("/list")
 public R<List<ShoppingCart>> list() { requireStudent();return R.success(carts.list(mine().orderByAsc(ShoppingCart::getCreateTime))); }
 @PostMapping("/sub") @Transactional
 public R<ShoppingCart> sub(@RequestBody ShoppingCart input) {
  lock();
  List<ShoppingCart> list=carts.list(mine());
  for(ShoppingCart item:list) {
   boolean selected=input.getId()!=null ? input.getId().equals(item.getId()) :
    Objects.equals(input.getDishId(),item.getDishId()) && Objects.equals(input.getSetmealId(),item.getSetmealId()) && Objects.equals(input.getDishFlavor(),item.getDishFlavor());
   if(selected) {
    if(item.getNumber()<=1) carts.removeById(item.getId()); else {item.setNumber(item.getNumber()-1);carts.updateById(item);}
    return R.success(item);
   }
  }
  return R.error("购物车条目不存在");
 }
 @DeleteMapping("/clean") @Transactional
 public R<String> delete() { lock();carts.remove(mine());return R.success("购物车已清空"); }
 private void requireStudent() {if(!BaseContext.isStudent()) throw new CustomException("仅学生可以操作购物车");}
 private void lock() {requireStudent();if(users.selectForUpdate(BaseContext.getThreadLocal())==null) throw new CustomException("账户不存在");}
 private LambdaQueryWrapper<ShoppingCart> mine() {return new LambdaQueryWrapper<ShoppingCart>().eq(ShoppingCart::getUserId,BaseContext.getThreadLocal());}
}
