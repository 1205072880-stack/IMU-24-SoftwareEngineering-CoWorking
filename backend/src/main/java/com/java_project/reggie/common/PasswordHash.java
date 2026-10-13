package com.java_project.reggie.common;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
/** 独立随机盐的 PBKDF2 密码散列。 */
public final class PasswordHash {
 private static final int ITERATIONS=600000;
 private PasswordHash() { }
 /** 第一步验证长度，第二步生成盐，第三步保存参数和散列。 */
 public static String encode(String password) {
  if(password==null || password.length()<1 || password.length()>128) throw new CustomException("密码长度必须为8至128位");
  byte[] salt=new byte[16]; new SecureRandom().nextBytes(salt);
  return "pbkdf2$"+ITERATIONS+"$"+Base64.getEncoder().encodeToString(salt)+"$"+Base64.getEncoder().encodeToString(derive(password,salt,ITERATIONS));
 }
 /** 常量时间比较；错误格式直接拒绝。 */
 public static boolean matches(String password,String encoded) {
  if(password==null || password.length()>128 || encoded==null) return false;
  try {
   String[] p=encoded.split("\\$");
   if(p.length!=4 || !"pbkdf2".equals(p[0])) return false;
   int n=Integer.parseInt(p[1]); if(n<100000 || n>1000000) return false;
   return MessageDigest.isEqual(Base64.getDecoder().decode(p[3]),derive(password,Base64.getDecoder().decode(p[2]),n));
  } catch(RuntimeException e) { return false; }
 }
 /** 执行标准算法，并释放临时密码字符。 */
 private static byte[] derive(String password,byte[] salt,int n) {
  PBEKeySpec spec=new PBEKeySpec(password.toCharArray(),salt,n,256);
  try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
  catch(Exception e) { throw new IllegalStateException("Password hashing unavailable",e); }
  finally { spec.clearPassword(); }
 }
}
