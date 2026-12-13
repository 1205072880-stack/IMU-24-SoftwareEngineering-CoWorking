package com.java_project.reggie.task;

import com.java_project.reggie.service.WalletService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class PickupTimeoutTask {
    private final JdbcTemplate jdbc;
    private final WalletService wallet;

    public PickupTimeoutTask(JdbcTemplate jdbc, WalletService wallet) {
        this.jdbc = jdbc;
        this.wallet = wallet;
    }

    @Scheduled(initialDelay = 5000, fixedDelay = 30000)
    public void completeReadyOrders() {
        String sql = "SELECT id FROM orders WHERE status=4 AND completed_time<=DATE_SUB(NOW(),INTERVAL 4 HOUR) ORDER BY completed_time,id LIMIT 200";
        for (Long id : jdbc.queryForList(sql, Long.class)) {
            try {
                wallet.completeExpiredPickup(id);
            } catch (RuntimeException e) {
                log.error("自动完成待取餐订单失败，订单 {}", id, e);
            }
        }
    }
}
