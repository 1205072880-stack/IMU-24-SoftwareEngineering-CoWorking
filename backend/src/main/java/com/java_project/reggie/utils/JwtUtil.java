package com.java_project.reggie.utils;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
/** 密钥由部署环境提供；令牌只含身份类型、ID、版本和到期时间。 */
@Component
public class JwtUtil {
 private static Key signingKey;
 public JwtUtil(@Value("${security.jwt-secret}") String secret) {
  if(secret==null || secret.getBytes(StandardCharsets.UTF_8).length<32) throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes");
  signingKey=Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
 }
 public static String generateToken(Long id,String phone) { return generateToken(id,phone,0); }
 public static String generateToken(Long id,String phone,Integer version) {
  return Jwts.builder().setSubject(id.toString()).claim("userId",id).claim("type","user").claim("version",version==null?0:version)
   .setIssuer("campus-canteen").setIssuedAt(new Date()).setExpiration(new Date(System.currentTimeMillis()+7200000))
   .signWith(signingKey,SignatureAlgorithm.HS256).compact();
 }
 public static Claims parseToken(String token) {
  try { return Jwts.parserBuilder().requireIssuer("campus-canteen").setSigningKey(signingKey).build().parseClaimsJws(token).getBody(); }
  catch(JwtException | IllegalArgumentException e) { return null; }
 }
 public static boolean validateToken(String token) { return parseToken(token)!=null; }
 public static Long getUserId(String token) { Claims c=parseToken(token); return c==null?null:Long.valueOf(c.getSubject()); }
 public static String getUserType(String token) { Claims c=parseToken(token); return c==null?null:c.get("type",String.class); }
}
