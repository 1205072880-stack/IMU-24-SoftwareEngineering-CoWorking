package com.java_project.reggie.controller;
import com.java_project.reggie.common.*;
import com.java_project.reggie.entity.Orders;
import com.java_project.reggie.mapper.*;
import com.java_project.reggie.service.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
class OrderStatusFlowTest {
 private OrderMapper orders; private JdbcTemplate jdbc; private WalletService wallet; private AuthHelper auth;
 @BeforeEach void setup() {
  orders=mock(OrderMapper.class);auth=mock(AuthHelper.class);
  jdbc=mock(JdbcTemplate.class,call->call.getMethod().getName().equals("update")?1:RETURNS_DEFAULTS.answer(call));
  wallet=new WalletService(jdbc,orders,mock(UserMapper.class),auth,mock(MerchantSettingsService.class));
  when(auth.canAccessMerchant(3L)).thenReturn(true);
 }
 private void order(int status) {Orders o=new Orders();o.setId(1L);o.setMerchantId(3L);o.setStatus(status);when(orders.selectForUpdate(1L)).thenReturn(o);}
 @Test void shouldRejectIllegalTransitionFromPendingToCompleted() {
  order(2);Assertions.assertThrows(CustomException.class,()->wallet.transition(1L,5));verifyNoInteractions(jdbc);
 }
 @Test void shouldAllowCookingReadyAndCompleted() {
  for(int from=2;from<=4;from++) {order(from);Assertions.assertTrue(wallet.transition(1L,from+1));}
  verify(jdbc,times(3)).update(anyString(),anyInt(),anyInt(),anyInt(),anyInt(),eq(1L),anyInt());
 }
 @Test void repeatedStateDoesNotWriteOldSnapshot() {
  order(3);Assertions.assertTrue(wallet.transition(1L,3));verifyNoInteractions(jdbc);
 }
 @Test void otherMerchantCannotTransitionOrder() {
  order(2);when(auth.canAccessMerchant(3L)).thenReturn(false);
  Assertions.assertThrows(CustomException.class,()->wallet.transition(1L,3));verifyNoInteractions(jdbc);
 }
}
