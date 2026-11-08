import request from "./request";

export const getWalletRecords = (userId, page) =>
  request({ url: "/payment/records", params: { userId, page } });
export const adjustWallet = (data) =>
  request({ url: "/payment/adjust", method: "post", data });
