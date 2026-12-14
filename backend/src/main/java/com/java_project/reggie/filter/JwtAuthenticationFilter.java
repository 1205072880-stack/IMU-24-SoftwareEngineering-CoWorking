package com.java_project.reggie.filter;
import com.java_project.reggie.common.BaseContext;
import com.java_project.reggie.entity.Employee;
import com.java_project.reggie.entity.User;
import com.java_project.reggie.service.EmployeeService;
import com.java_project.reggie.service.UserService;
import com.java_project.reggie.utils.JwtUtil;
import io.jsonwebtoken.Claims;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import javax.servlet.*;
import javax.servlet.http.*;
import java.io.IOException;
import java.util.Objects;
/** 第一步验证凭据，第二步加载账号状态，第三步在 finally 清理上下文。 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {
 private final UserService users;
 private final EmployeeService employees;
 public JwtAuthenticationFilter(UserService users,EmployeeService employees) { this.users=users; this.employees=employees; }
 @Override
 protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
  BaseContext.clear();
  try {
   String header=request.getHeader("Authorization");
   if(header!=null) {
    Claims c=header.startsWith("Bearer ")?JwtUtil.parseToken(header.substring(7)):null;
    if(c==null || !"user".equals(c.get("type"))) { unauthorized(response); return; }
    Long id; try { id=Long.valueOf(c.getSubject()); } catch(RuntimeException e) { unauthorized(response); return; }
    User u=users.getById(id);
    if(u==null || !Integer.valueOf(1).equals(u.getStatus()) || !Objects.equals(u.getTokenVersion(),c.get("version",Integer.class))) { unauthorized(response); return; }
    BaseContext.authenticate(id,"user","student");
   } else {
    HttpSession session=request.getSession(false);
    if(session!=null && session.getAttribute("employee") instanceof Long) {
     Employee e=employees.getById((Long)session.getAttribute("employee"));
     String portal=request.getHeader("X-Campus-Portal");
     if(portal!=null && e!=null && !portal.equals(e.getRole())) { unauthorized(response); return; }
     if(e!=null && Integer.valueOf(1).equals(e.getStatus()) && e.getPassword().equals(session.getAttribute("credential"))) BaseContext.authenticate(e.getId(),"employee",e.getRole());
     else session.invalidate();
    }
   }
   chain.doFilter(request,response);
  } finally { BaseContext.clear(); }
 }
 private void unauthorized(HttpServletResponse r) throws IOException {
  r.setStatus(401); r.setContentType("application/json;charset=UTF-8"); r.getWriter().write("{\"code\":0,\"msg\":\"NOTLOGIN\"}");
 }
}
