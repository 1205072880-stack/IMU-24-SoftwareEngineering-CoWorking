package com.java_project.reggie.config;
import com.java_project.reggie.common.BaseContext;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.Arrays;
/** 默认拒绝未审核的角色访问。按已解析的控制器方法授权，避免 URL 编码绕过。 */
@Component
public class AccessInterceptor implements HandlerInterceptor {
 @org.springframework.beans.factory.annotation.Autowired private com.java_project.reggie.common.AuthHelper auth;
 private boolean oneOf(String value,String... choices) { return Arrays.asList(choices).contains(value); }
 @Override
 public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) throws IOException {
  if(!(handler instanceof HandlerMethod)) return true;
  if(!request.getMethod().equals("GET") && !request.getMethod().equals("HEAD")) {
   String origin=request.getHeader("Origin");
   if(origin!=null) {
    try {
     java.net.URI uri=java.net.URI.create(origin);
     if(!java.util.Objects.equals(uri.getHost(),request.getServerName()) || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) return deny(response,403,"不允许跨站请求");
    } catch(IllegalArgumentException e) {return deny(response,403,"请求来源无效");}
   }
  }
  HandlerMethod h=(HandlerMethod)handler;
  String c=h.getBeanType().getSimpleName(), m=h.getMethod().getName();
  // 第一步：封闭旧版支付、免密及无校验充值入口，管理员也不能绕过。
  if((c.equals("PaymentController") && oneOf(m,"mockPay","recharge"))
    || (c.equals("UserController") && m.equals("sendMsg"))) return deny(response,403,"功能已禁用");
  // 第二步：只公开登录注册、目录只读和受限图片下载。
  if((c.equals("EmployeeController") && m.equals("login"))
    || (c.equals("UserController") && m.equals("login"))
    || (c.equals("UserAuthController") && oneOf(m,"login","register"))) return true;
  if(request.getMethod().equals("GET")) {
   if((c.equals("CommonController") && m.equals("download"))
    || (c.equals("CanteenController") && oneOf(m,"list","getById"))
    || (c.equals("DishFlavorController") && oneOf(m,"list","change"))
    || (c.equals("SetMealController") && m.equals("list"))
    || (c.equals("CategoryController") && m.equals("list"))
    || (c.equals("MerchantController") && oneOf(m,"list","getHotMerchants","getById","getRedList","getBlackList","getRatingStats"))
    || (c.equals("FoodCategoryController") && oneOf(m,"list","getById","getByCode"))
    || (c.equals("AnnouncementController") && m.equals("getActiveAnnouncements"))) return true;
  }
  if(BaseContext.getThreadLocal()==null) return deny(response,401,"NOTLOGIN");
  // 第三步：管理员、商家、学生的访问范围分开；资源归属由业务层二次校验。
  String role=BaseContext.getRole();
  if(c.equals("PaymentController") && m.equals("simulateRecharge")) return BaseContext.isStudent() || deny(response,403,"仅限学生模拟充值");
  if(c.equals("AIController") || (c.equals("OrderController") && m.equals("confirmPickup")))
   return BaseContext.isStudent() || deny(response,403,"仅限学生使用");
  if(c.equals("MerchantAccountController"))
   return ("employee".equals(BaseContext.getType()) && "admin".equals(role)) || deny(response,403,"仅管理员可管理商家");
  if(c.equals("ForumAdminController")) {
   return ("employee".equals(BaseContext.getType()) && "admin".equals(role))
    || deny(response,403,"需要论坛管理权限");
  }
  if(c.equals("ForumController")) {
   return BaseContext.isStudent() || ("employee".equals(BaseContext.getType()) && oneOf(role,"admin","merchant"))
    || deny(response,403,"此账号没有论坛访问权限");
  }
  if(c.equals("CouponStudentController")) {
   return BaseContext.isStudent() || deny(response,403,"需要学生账号");
  }
  if(c.equals("CouponMarketingController")) {
   if(!"employee".equals(BaseContext.getType())) return deny(response,403,"需要营销管理权限");
   if("admin".equals(role)) return true;
   return ("merchant".equals(role) && auth.getCurrentMerchantId()!=null && !m.equals("grant"))
    || deny(response,403,"无权访问此营销接口");
  }
  if("admin".equals(role)) return true;
  if(c.equals("CommonController") && m.equals("upload")) return true;
  if(c.equals("EmployeeController") && m.equals("logout") && "employee".equals(BaseContext.getType())) return true;
  if("merchant".equals(role)) {
   if(auth.getCurrentMerchantId()==null) return deny(response,403,"商家账号尚未绑定档口");
   if(c.equals("DishFlavorController") || c.equals("CategoryController") || c.equals("MerchantSettingsController")) return true;
   if(c.equals("OrderController") && oneOf(m,"page2","getById","updateOrderStatus")) return true;
   if(c.equals("MerchantController") && oneOf(m,"getByEmployeeId","update","updateStatus")) return true;
   if(c.equals("MealSalesController")) return true;
   if(c.equals("StatisticsController") && oneOf(m,"getMerchantOverview","getRevenueTrend","getTopDishes")) return true;
   if(c.equals("PaymentController") && oneOf(m,"refund","partialRefund")) return true;
  }
  if(BaseContext.isStudent()) {
   if(c.equals("UserAuthController") && oneOf(m,"getCurrentUser","logout","bindNumber")) return true;
   if(c.equals("UserController") && oneOf(m,"info","update","updateNickname")) return true;
   if(c.equals("shoppingCartController") || c.equals("AddressController")) return true;
   if(c.equals("OrderController") && oneOf(m,"submit","getById","page","cancelOrder","applyRefund")) return true;
   if(c.equals("PaymentController") && oneOf(m,"pay","payByBalance","getBalance","records")) return true;
   if(c.equals("FavoriteController")) return true;
  }
  return deny(response,403,"无权访问此接口");
 }
 private boolean deny(HttpServletResponse r,int status,String message) throws IOException {
  r.setStatus(status); r.setContentType("application/json;charset=UTF-8");
  r.getWriter().write("{\"code\":0,\"msg\":\""+message+"\"}"); return false;
 }
}
