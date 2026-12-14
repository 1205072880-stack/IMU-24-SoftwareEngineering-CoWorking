package com.java_project.reggie.service;
import com.java_project.reggie.common.CustomException;
import com.java_project.reggie.entity.*;
import com.java_project.reggie.mapper.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.*;
/** 从数据库取得当前单价与归属，永远不相信购物车提交的 amount/merchantId。 */
@Service
public class PricingService {
 @org.springframework.beans.factory.annotation.Autowired private DishFlavorService options;
 private final DishMapper dishes;
 private final SetMealMapper setmeals;
 private final SetMealDishMapper components;
 private final MerchantService merchants;
 private final CanteenService canteens;
 public PricingService(DishMapper dishes,SetMealMapper setmeals,SetMealDishMapper components,MerchantService merchants,CanteenService canteens) {
  this.dishes=dishes;this.setmeals=setmeals;this.components=components;this.merchants=merchants;this.canteens=canteens;
 }
 /** 第一步校验商品类型；第二步查询现价；第三步生成仅含可信字段的快照。 */
 public ShoppingCart quote(ShoppingCart input) {
  if((input.getDishId()==null)==(input.getSetmealId()==null)) throw new CustomException("必须且只能选择一个菜品或套餐");
  ShoppingCart output=new ShoppingCart(); output.setDishId(input.getDishId());output.setSetmealId(input.getSetmealId());
  String flavor=input.getDishFlavor();
  if(flavor!=null && flavor.length()>50) throw new CustomException("口味描述过长");
  output.setDishFlavor(flavor);
  Long merchantId;
  if(input.getDishId()!=null) {
   Dish d=dishes.selectForUpdate(input.getDishId()); valid(d);
   if(flavor!=null && !flavor.isEmpty()) MenuOptions.verify(flavor,options.list(new LambdaQueryWrapper<DishFlavor>().eq(DishFlavor::getDishId,d.getId())));
   output.setName(d.getName());output.setImage(d.getImage());output.setAmount(d.getPrice());merchantId=d.getMerchantId();
  } else {
   Setmeal s=setmeals.selectForUpdate(input.getSetmealId());
   if(s==null || !Integer.valueOf(1).equals(s.getStatus()) || Integer.valueOf(1).equals(s.getIsDeleted())) throw new CustomException("套餐不存在或已下架");
   List<SetmealDish> parts=components.selectList(new LambdaQueryWrapper<SetmealDish>().eq(SetmealDish::getSetmealId,s.getId()).orderByAsc(SetmealDish::getDishId));
   if(parts.isEmpty()) throw new CustomException("套餐没有有效菜品");
   merchantId=null;
   for(SetmealDish part:parts) {
    Dish d=dishes.selectForUpdate(part.getDishId());valid(d);
    if(merchantId!=null && !merchantId.equals(d.getMerchantId())) throw new CustomException("套餐不能跨商家");
    merchantId=d.getMerchantId();
   }
   output.setName(s.getName());output.setImage(s.getImage());output.setAmount(s.getPrice());
  }
  Merchant m=merchantId==null?null:merchants.getById(merchantId);
  if(m==null || !Integer.valueOf(1).equals(m.getStatus())) throw new CustomException("商家不可用");
  if(m.getCanteenId()!=null) {
   Canteen canteen=canteens.getById(m.getCanteenId());
   if(canteen==null || !Integer.valueOf(1).equals(canteen.getStatus())) throw new CustomException("食堂已停业，暂不能下单");
  }
  BigDecimal price=output.getAmount();
  if(price==null || price.signum()<0 || price.stripTrailingZeros().scale()>0) throw new CustomException("商品价格必须为非负整数分");
  output.setMerchantId(merchantId);output.setCanteenId(m.getCanteenId());return output;
 }
 private void valid(Dish dish) {
  if(dish==null || !Integer.valueOf(1).equals(dish.getStatus()) || Integer.valueOf(1).equals(dish.getIsDeleted())) throw new CustomException("菜品不存在或已下架");
 }
}
