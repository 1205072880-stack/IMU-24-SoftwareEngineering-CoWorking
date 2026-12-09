// All three roles use the same endpoints. Only the student uses a bearer token.
export function createForumClient(role, getToken) {
  const student = role === "student";

  async function send(path, { method = "GET", data, signal, image = false } = {}) {
    const headers = {};
    if (student) {
      const token = getToken?.();
      if (!token) throw new Error("请重新登录后使用论坛");
      headers.Authorization = "Bearer " + token;
    }
    const form = data instanceof FormData;
    if (data !== undefined && !form) headers["Content-Type"] = "application/json";

    let response;
    try {
      const timeout = AbortSignal.timeout(18000);
      response = await fetch("/api/forum" + path, {
        method,
        headers,
        credentials: student ? "omit" : "same-origin",
        signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
        body: data === undefined || form ? data : JSON.stringify(data),
      });
    } catch (error) {
      if (signal?.aborted) throw error;
      throw new Error("连接失败，请检查网络并重试");
    }

    if (response.status === 401) throw new Error("登录已失效，请重新登录后再试");
    if (image && response.ok && response.headers.get("content-type")?.startsWith("image/")) {
      return response.blob();
    }
    const result = await response.json().catch(() => null);
    if (!response.ok || result?.code !== 1) {
      const error = new Error(result?.msg || "论坛服务暂不可用，请稍后重试");
      error.status = response.status;
      throw error;
    }
    return result.data;
  }

  function get(path, filters = {}, signal) {
    const params = new URLSearchParams(filters);
    return send(path + (params.size ? "?" + params : ""), { signal });
  }

  return {
    get,
    create: (path, data) => send(path, { method: "POST", data }),
    update: (path, data) => send(path, { method: "PUT", data }),
    remove: (path) => send(path, { method: "DELETE" }),
    photo: (id, signal) => send("/images/" + id, { image: true, signal }),
  };
}

export function requestKey() {
  if (crypto.randomUUID) return crypto.randomUUID();
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = (bytes[6] & 15) | 64;
  bytes[8] = (bytes[8] & 63) | 128;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
  return [hex.slice(0, 8), hex.slice(8, 12), hex.slice(12, 16), hex.slice(16, 20), hex.slice(20)].join("-");
}

export const categories = [
  { key: "recommendation", label: "美食推荐", icon: "food" },
  { key: "discussion", label: "食堂吐槽", icon: "chat" },
  { key: "feedback", label: "意见反馈", icon: "feedback" },
  { key: "merchant", label: "商家动态", icon: "shop" },
];

export function categoryLabel(key) {
  return categories.find((category) => category.key === key)?.label || "全部帖子";
}

export function displayDate(value) {
  if (!value) return "";
  return value.slice(0, 10).replaceAll("-", "/") + " " + value.slice(11, 16);
}

export const number = new Intl.NumberFormat("zh-CN").format;

export function postForm(draft, attachments) {
  const form = new FormData();
  form.append("draft", new Blob([JSON.stringify(draft)], { type: "application/json" }));
  for (const attachment of attachments) form.append("images", attachment.file);
  return form;
}
