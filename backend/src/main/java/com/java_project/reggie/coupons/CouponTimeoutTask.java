package com.java_project.reggie.coupons;

import com.java_project.reggie.service.WalletService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
class CouponTimeoutTask {
    private final CouponCheckoutService checkout;
    private final WalletService wallets;

    CouponTimeoutTask(CouponCheckoutService checkout, WalletService wallets) {
        this.checkout = checkout;
        this.wallets = wallets;
    }

    @Scheduled(fixedDelay=30000,initialDelay=45000)
    public void releaseUnpaidOrders() {
        for (Long id : checkout.expiredOrders()) {
            try {
                wallets.expireCouponOrder(id);
            } catch (RuntimeException problem) {
                log.warn("优惠券订单 {} 的超时处理失败，将自动重试", id, problem);
            }
        }
    }
}
