package com.java_project.reggie.service;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.java_project.reggie.common.*;
import com.java_project.reggie.entity.User;
import com.java_project.reggie.utils.JwtUtil;
import org.springframework.stereotype.Service;
import java.util.*;
/** 本地账号密码认证；不依赖短信或微信。 */
@Service
public class StudentAuthService {
 private final UserService users;
 public StudentAuthService(UserService users) { this.users=users; }
 /** 第一步验证注册信息，第二步散列密码，第三步创建普通学生账号。 */
 public Map<String,Object> register(Map<String,String> input) {
  String phone=input.get("phone"), password=input.get("password");
  if(phone==null || !phone.matches("1[0-9]{10}")) throw new CustomException("手机号格式错误");
  if(password==null || password.length()<8 || password.length()>128) throw new CustomException("密码长度必须为8至128位");
  if(users.count(new LambdaQueryWrapper<User>().eq(User::getPhone,phone))>0) throw new CustomException("账号已存在");
  User u=new User(); u.setPhone(phone); u.setName("学生"+phone.substring(7));
  u.setPasswordHash(PasswordHash.encode(password)); u.setUserType(1); u.setTeacherVerified(0); u.setStatus(1);
  users.save(u); return result(u);
 }
 /** 不接受仅手机号或空验证码作为身份凭据。 */
 public Map<String,Object> login(Map<String,String> input) {
  String phone=input.get("phone");
  if(phone==null || !phone.matches("1[0-9]{10}")) throw new CustomException("账号或密码错误");
  User u=users.getOne(new LambdaQueryWrapper<User>().eq(User::getPhone,phone));
  if(u==null || !Integer.valueOf(1).equals(u.getStatus()) || !PasswordHash.matches(input.get("password"),u.getPasswordHash()))
   throw new CustomException("账号或密码错误");
  return result(u);
 }
 /** 只返回不含密码的用户信息与短期令牌。 */
 private Map<String,Object> result(User u) {
  Map<String,Object> data=new HashMap<>(); data.put("user",u);
  data.put("token",JwtUtil.generateToken(u.getId(),u.getPhone(),u.getTokenVersion())); return data;
 }
}
