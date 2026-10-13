package com.java_project.reggie.config;
import com.java_project.reggie.common.AuthHelper;
import org.springframework.http.server.*;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import java.util.Map;
@Component
public class OrderHandshakeInterceptor implements HandshakeInterceptor {
 private final AuthHelper auth;
 public OrderHandshakeInterceptor(AuthHelper auth) {this.auth=auth;}
 public boolean beforeHandshake(ServerHttpRequest request,ServerHttpResponse response,WebSocketHandler handler,Map<String,Object> attributes) {
  if(!auth.isMerchant() || !(request instanceof ServletServerHttpRequest)) return false;
  Long merchantId=auth.getCurrentMerchantId();
  String requested=((ServletServerHttpRequest)request).getServletRequest().getParameter("merchantId");
  if(merchantId==null || !merchantId.toString().equals(requested)) return false;
  attributes.put("merchantId",merchantId); return true;
 }
 public void afterHandshake(ServerHttpRequest request,ServerHttpResponse response,WebSocketHandler handler,Exception exception) { }
}
