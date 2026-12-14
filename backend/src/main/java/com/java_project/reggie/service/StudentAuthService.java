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
  String studentNo=validateNumber(input.get("studentNo"));
  User u=new User(); u.setStudentNo(studentNo); u.setPhone(phone); u.setName("学生"+phone.substring(7));
  u.setPasswordHash(PasswordHash.encode(password)); u.setUserType(1); u.setTeacherVerified(0); u.setStatus(1);
  try { users.save(u); }
  catch(org.springframework.dao.DuplicateKeyException e) { throw new CustomException("手机号或学号已注册"); }
  return result(u);
 }
 /** 不接受仅手机号或空验证码作为身份凭据。 */
 public Map<String,Object> login(Map<String,String> input) {
  String phone=input.get("phone");
  if(phone==null) phone=input.get("studentNo");
  if(phone==null || !phone.matches("1[0-9]{10}|[0-9]{10}")) throw new CustomException("账号或密码错误");
  User u=users.getOne(phone.length()==10
      ? new LambdaQueryWrapper<User>().eq(User::getStudentNo,phone)
      : new LambdaQueryWrapper<User>().eq(User::getPhone,phone));
  if(u==null || !Integer.valueOf(1).equals(u.getStatus()) || !PasswordHash.matches(input.get("password"),u.getPasswordHash()))
   throw new CustomException("账号或密码错误");
  return result(u);
 }
 private String validateNumber(String value) {
  if(value==null || !value.matches("[0-9]{10}")) throw new CustomException("请输入10位数字学号");
  return value;
 }
 public User bind(String value) {
  Long id=BaseContext.getThreadLocal();
  if(!BaseContext.isStudent()) throw new CustomException("请登录学生账号");
  try {
   boolean updated=users.update(new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<User>()
      .eq("id",id).isNull("student_no").set("student_no",validateNumber(value)));
   if(!updated) throw new CustomException("此账号已绑定学号");
  } catch(org.springframework.dao.DuplicateKeyException e) {throw new CustomException("学号已绑定其他账号");}
  return users.getById(id);
 }
 /** 只返回不含密码的用户信息与短期令牌。 */
 private Map<String,Object> result(User u) {
  Map<String,Object> data=new HashMap<>(); data.put("user",u);
  data.put("token",JwtUtil.generateToken(u.getId(),u.getPhone(),u.getTokenVersion())); return data;
 }
}
