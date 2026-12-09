const KEY = "campus.student.web.token";
export const session = {
  get: () => localStorage.getItem(KEY),
  set: (token) => localStorage.setItem(KEY, token),
  clear: () => localStorage.removeItem(KEY),
};
export async function api(path, method = "GET", body, signal) {
  const token = session.get();
  const response = await fetch("/api" + path, {
    method,
    credentials: "omit", // 学生 JWT 与同一电脑上的商家 Session 分开。
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: "Bearer " + token } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: signal ? AbortSignal.any([signal, AbortSignal.timeout(15000)]) : AbortSignal.timeout(15000),
  }).catch((error) => {
    if (signal?.aborted) throw error;
    throw new Error("网络连接失败或请求超时，请检查连接并刷新订单确认操作结果");
  });
  if (response.status === 401) {
    session.clear();
    window.dispatchEvent(new Event("student-session-expired"));
    throw new Error("登录已失效，请重新登录");
  }
  let result;
  try {
    result = await response.json();
  } catch {
    throw new Error("服务暂不可用，请稍后重试");
  }
  if (!response.ok || result.code !== 1)
    throw new Error(result.msg || "请求失败，请稍后重试");
  return result.data;
}
