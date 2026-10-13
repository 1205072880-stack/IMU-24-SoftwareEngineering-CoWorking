package com.java_project.reggie.controller;
import com.java_project.reggie.common.*;
import com.java_project.reggie.entity.*;
import com.java_project.reggie.mapper.*;
import com.java_project.reggie.service.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.util.Map;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class PaymentFlowTest {
 private OrderMapper orders; private UserMapper users; private JdbcTemplate jdbc; private WalletService wallet;
 @BeforeEach void setup() {
  orders=mock(OrderMapper.class);users=mock(UserMapper.class);
  jdbc=mock(JdbcTemplate.class, call -> call.getMethod().getName().equals("update") ? 1 : RETURNS_DEFAULTS.answer(call));
  wallet=new WalletService(jdbc,orders,users,mock(AuthHelper.class),mock(MerchantSettingsService.class));
  BaseContext.authenticate(1L,"user","student");
 }
 @AfterEach void cleanup() {BaseContext.clear();}
 private void pending(String price,String balance) {
  Orders o=new Orders();o.setId(9L);o.setUserId(1L);o.setStatus(1);o.setAmount(new BigDecimal(price));when(orders.selectForUpdate(9L)).thenReturn(o);
  User u=new User();u.setId(1L);u.setBalance(new BigDecimal(balance));when(users.selectForUpdate(1L)).thenReturn(u);
 }
 @Test void balancePayShouldUseYuanAgainstCentsOrderAmount() {
  pending("15000","200.00"); Map<String,Object> result=wallet.pay(9L);
  Assertions.assertEquals(new BigDecimal("50.00"),result.get("balance"));
  verify(jdbc).update("UPDATE user SET balance=? WHERE id=?",new BigDecimal("50.00"),1L);
 }
 @Test void balancePayShouldFailWhenYuanIsReallyInsufficient() {
  pending("20000","100.00");Assertions.assertThrows(CustomException.class,()->wallet.pay(9L));verifyNoInteractions(jdbc);
 }
 @Test void cancelledOrderMustNotLookPaid() {
  Orders o=new Orders();o.setId(9L);o.setUserId(1L);o.setStatus(6);when(orders.selectForUpdate(9L)).thenReturn(o);
  Assertions.assertThrows(CustomException.class,()->wallet.pay(9L));verifyNoInteractions(users,jdbc);
 }
 @Test void studentCannotPaySomeoneElsesOrder() {
  Orders o=new Orders();o.setUserId(2L);when(orders.selectForUpdate(9L)).thenReturn(o);
  Assertions.assertThrows(CustomException.class,()->wallet.pay(9L));verifyNoInteractions(users,jdbc);
 }
 @Test void nullOrFractionalCentsMustNotBecomeFreePayment() {
  pending("1.5","100.00");Assertions.assertThrows(CustomException.class,()->wallet.pay(9L));verifyNoInteractions(jdbc);
 }
}
