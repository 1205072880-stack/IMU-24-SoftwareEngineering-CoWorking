package com.java_project.reggie.controller;
import com.java_project.reggie.common.*;
import com.java_project.reggie.entity.User;
import com.java_project.reggie.service.*;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController
@RequestMapping("/userAuth")
public class UserAuthController {
 private final StudentAuthService auth;
 private final UserService users;
 public UserAuthController(StudentAuthService auth,UserService users) { this.auth=auth; this.users=users; }
 @PostMapping("/register")
 public R<Map<String,Object>> register(@RequestBody Map<String,String> input) { return R.success(auth.register(input)); }
 @PostMapping("/login")
 public R<Map<String,Object>> login(@RequestBody Map<String,String> input) { return R.success(auth.login(input)); }
 @PostMapping("/student-number")
 public R<User> bindNumber(@RequestBody Map<String,String> input) { return R.success(auth.bind(input.get("studentNo"))); }
 @GetMapping("/current")
 public R<User> getCurrentUser() { return R.success(users.getById(BaseContext.getThreadLocal())); }
 /** 递增令牌版本，已签发的学生 JWT 一并失效。 */
 @PostMapping("/logout")
 public R<String> logout() {
  users.update(new UpdateWrapper<User>().eq("id",BaseContext.getThreadLocal()).setSql("token_version=token_version+1"));
  return R.success("已退出登录");
 }
}
