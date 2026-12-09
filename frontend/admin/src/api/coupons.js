import request from "./request";

export async function couponRequest(url, method = "GET", data) {
  const result = await request({ url, method, data });
  if (result?.code !== 1) throw new Error(result?.msg || "请求失败，请稍后重试");
  return result.data;
}
