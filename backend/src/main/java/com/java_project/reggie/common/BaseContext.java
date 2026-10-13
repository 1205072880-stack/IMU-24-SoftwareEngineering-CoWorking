package com.java_project.reggie.common;
/** 请求身份携带类型，防止 user 和 employee 同 ID 混淆。 */
public final class BaseContext {
 private static final ThreadLocal<Long> IDS=new ThreadLocal<>();
 private static final ThreadLocal<String> TYPES=new ThreadLocal<>();
 private static final ThreadLocal<String> ROLES=new ThreadLocal<>();
 private BaseContext() { }
 public static void setThreadLocal(Long id) { if(id==null) clear(); else IDS.set(id); }
 public static Long getThreadLocal() { return IDS.get(); }
 public static String getType() { return TYPES.get(); }
 public static String getRole() { return ROLES.get(); }
 public static boolean isStudent() { return "user".equals(TYPES.get()); }
 public static void authenticate(Long id,String type,String role) { IDS.set(id); TYPES.set(type); ROLES.set(role); }
 public static void clear() { IDS.remove(); TYPES.remove(); ROLES.remove(); }
}
