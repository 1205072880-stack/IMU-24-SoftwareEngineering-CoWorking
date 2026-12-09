package com.java_project.reggie.coupons;

import com.java_project.reggie.common.CustomException;
import com.java_project.reggie.entity.Orders;
import lombok.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

import static com.java_project.reggie.coupons.CouponModels.Refund;
import static com.java_project.reggie.coupons.CouponStore.*;

@Service
public class CouponRefundService {
    private final JdbcTemplate jdbc;
    private final CouponStore store;

    CouponRefundService(JdbcTemplate jdbc, CouponStore store) {
        this.jdbc = jdbc;
        this.store = store;
    }

    @Value
    public static class Line {
        long id;
        int quantity;
        long paidCents;
        long platformCents;
        long merchantCents;
    }

    @Value
    public static class Partial {
        String key;
        String reason;
        long cents;
        List<Line> lines;
        Long previousId;
    }

    public Partial prepare(Orders order, Refund input, long originalCents) {
        String key = CouponModels.key(input.getRequestKey());
        String reason = CouponCampaignService.required(input.getReason(), 150, "退款原因");
        Map<Long, Integer> quantities = input.getQuantities();
        if (quantities == null || quantities.isEmpty() || quantities.size() > 100 ||
            quantities.entrySet().stream().anyMatch(e -> e.getKey() == null || e.getValue() == null || e.getValue() < 1)) {
            throw new CustomException("请选择正数数量的退款餐品");
        }
        List<Map<String, Object>> prior = jdbc.queryForList("SELECT id,amount_cents,reason FROM coupon_partial_refund" +
            " WHERE order_id=? AND request_key=?", order.getId(), key);
        if (!prior.isEmpty()) {
            Map<String, Object> prev = prior.get(0);
            Long id = asLong(prev.get("id"));
            Map<Long, Integer> recorded = jdbc.query("SELECT line_id,quantity FROM coupon_partial_refund_line WHERE refund_id=?",
                rs -> {
                    Map<Long, Integer> values = new HashMap<>();
                    while (rs.next()) values.put(rs.getLong(1), rs.getInt(2));
                    return values;
                }, id);
            if (!recorded.equals(quantities) || !reason.equals(prev.get("reason"))) throw new CustomException("退款编号已用于不同的退款");
            return new Partial(key, reason, asLong(prev.get("amount_cents")), Collections.emptyList(), id);
        }
        if (order.getStatus() < 2 || order.getStatus() > 5 || Integer.valueOf(2).equals(order.getRefundStatus())) {
            throw new CustomException("订单状态不允许部分退款");
        }
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT l.line_id,l.platform_cents,l.merchant_cents,l.refunded_quantity," +
            " l.refunded_platform_cents,l.refunded_merchant_cents,d.number AS quantity,d.amount" +
            " FROM coupon_order_line l JOIN order_detail d ON l.line_id=d.id AND l.order_id=d.order_id WHERE l.order_id=?", order.getId());
        if (rows.isEmpty()) throw new CustomException("历史订单没有保存餐品优惠分摊，请使用全额退款");
        List<Line> lines = new ArrayList<>();
        long total = 0;
        int remaining = 0;
        for (Map<String, Object> row : rows) {
            long id = asLong(row.get("line_id"));
            int original = ((Number) row.get("quantity")).intValue();
            int previous = ((Number) row.get("refunded_quantity")).intValue();
            int qty = quantities.getOrDefault(id, 0);
            if (qty > original - previous) throw new CustomException("退款数量超过餐品剩余数量");
            remaining += original - previous - qty;
            if (qty == 0) continue;
            long price = ((java.math.BigDecimal) row.get("amount")).longValueExact();
            long platform = unitShare(asLong(row.get("platform_cents")), original, previous + qty) -
                asLong(row.get("refunded_platform_cents"));
            // Each unit gets the platform share first. The merchant share only uses its remaining capacity.
            long merchant = merchantShare(asLong(row.get("merchant_cents")), asLong(row.get("platform_cents")), price,
                original, previous + qty) - asLong(row.get("refunded_merchant_cents"));
            long net = price * qty - platform - merchant;
            if (net < 0 || platform < 0 || merchant < 0) throw new CustomException("餐品退款分摊数据异常");
            total += net;
            lines.add(new Line(id, qty, net, platform, merchant));
        }
        if (lines.size() != quantities.size()) throw new CustomException("部分退款包含其他订单的餐品");
        if (remaining == 0) throw new CustomException("剩余餐品全部退款时请使用全额退款");
        if (total + refunded(order.getId()) > originalCents) throw new CustomException("累计退款不能超过实付金额");
        return new Partial(key, reason, total, lines, null);
    }

    public long save(long orderId, long ledgerId, Partial refund) {
        long id = store.insert("INSERT INTO coupon_partial_refund (order_id,request_key,ledger_id,amount_cents,reason)" +
            " VALUES (?,?,?,?,?)", orderId, refund.getKey(), ledgerId, refund.getCents(), refund.getReason());
        for (Line line : refund.getLines()) {
            jdbc.update("INSERT INTO coupon_partial_refund_line (refund_id,line_id,quantity,paid_cents,platform_cents,merchant_cents)" +
                " VALUES (?,?,?,?,?,?)", id, line.getId(), line.getQuantity(), line.getPaidCents(),
                line.getPlatformCents(), line.getMerchantCents());
            must(jdbc.update("UPDATE coupon_order_line SET refunded_quantity=refunded_quantity+?," +
                " refunded_platform_cents=refunded_platform_cents+?,refunded_merchant_cents=refunded_merchant_cents+?" +
                " WHERE order_id=? AND line_id=?", line.getQuantity(), line.getPlatformCents(), line.getMerchantCents(), orderId, line.getId()));
        }
        return id;
    }

    public long refunded(long orderId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(amount_cents),0) FROM coupon_partial_refund WHERE order_id=?", Long.class, orderId);
    }

    static long unitShare(long total, int units, int prefix) {
        return total / units * prefix + Math.min(total % units, prefix);
    }

    static long merchantShare(long merchant, long platform, long price, int units, int prefix) {
        long weight = price * units - platform;
        if (weight == 0) return 0;
        long prefixWeight = price * prefix - unitShare(platform, units, prefix);
        // Cumulative rounding makes the refund of a unit independent of how the refund is split.
        return merchant * prefixWeight / weight;
    }
}
