package com.java_project.reggie.coupons;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.java_project.reggie.common.CustomException;
import com.java_project.reggie.entity.OrderDetail;
import com.java_project.reggie.entity.Orders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.java_project.reggie.coupons.CouponModels.*;
import static com.java_project.reggie.coupons.CouponStore.*;

@Service
public class CouponCheckoutService {
    private final JdbcTemplate jdbc;
    private final CouponStore store;
    private final ObjectMapper json;

    CouponCheckoutService(JdbcTemplate jdbc, CouponStore store, ObjectMapper json) {
        this.jdbc = jdbc;
        this.store = store;
        this.json = json;
    }

    public Quote quote(long user, Basket basket, Selection selection) {
        List<Option> options = options(available(user, false), basket, user);
        if (selection.getTicketIds() != null && !selection.getTicketIds().isEmpty()) {
            Set<Long> visible = options.stream().map(option -> option.getTicket().getId()).collect(Collectors.toSet());
            for (Option option : options(selected(user, selection.getTicketIds(), false), basket, user)) {
                if (visible.add(option.getTicket().getId())) options.add(option);
            }
        }
        Plan best = CouponRules.best(basket, options);
        Plan selected = best;
        String error = null;
        if (Boolean.FALSE.equals(selection.getAutomatic())) {
            try {
                selected = choose(basket, options, selection.getTicketIds());
            } catch (CustomException problem) {
                selected = null;
                error = problem.getMessage();
            }
        }
        options.forEach(option -> CouponStudentService.redact(option.getTicket().getCampaign()));
        return new Quote(basket.getSubtotalCents(), best, selected, error, options);
    }

    /** OrderService already holds the student row. Lock the selected campaigns before locking tickets. */
    public Plan prepare(long user, Basket basket, boolean automatic, List<Long> ids) {
        if (automatic) {
            Plan best = CouponRules.best(basket, options(available(user, true), basket, user));
            ids = new ArrayList<>();
            if (best.getPlatformId() != null) ids.add(best.getPlatformId());
            if (best.getMerchantId() != null) ids.add(best.getMerchantId());
        }
        List<Ticket> tickets = selected(user, ids, true);
        return choose(basket, options(tickets, basket, user), ids);
    }

    public Long previousOrder(long user, String key) {
        List<Long> ids = jdbc.queryForList("SELECT order_id FROM coupon_checkout WHERE user_id=? AND request_key=?",
            Long.class, user, CouponModels.key(key));
        return ids.isEmpty() ? null : ids.get(0);
    }

    public void confirmRetry(Orders saved, Orders input) {
        if (input.getExpectedPayableCents() != null && input.getExpectedPayableCents() != saved.getAmount().longValueExact()
            || input.getRemark() != null && !Objects.equals(input.getRemark(), saved.getRemark())
            || input.getDeliveryType() != null && !Objects.equals(input.getDeliveryType(), saved.getDeliveryType())
            || input.getOrderType() != null && !Objects.equals(input.getOrderType(), saved.getOrderType())) {
            throw new CustomException("下单编号已用于不同订单");
        }
        if (input.getCouponTicketIds() != null && !Boolean.TRUE.equals(input.getCouponAutomatic())) {
            Set<Long> original = new HashSet<>(jdbc.queryForList("SELECT ticket_id FROM coupon_redemption WHERE order_id=?",
                Long.class, saved.getId()));
            if (!original.equals(new HashSet<>(validateIds(input.getCouponTicketIds())))) {
                throw new CustomException("下单编号已用于不同的优惠券组合");
            }
        }
    }

    public void record(Orders order, Basket basket, Plan plan, String key) {
        List<Long> used = new ArrayList<>();
        if (plan.getPlatformId() != null) used.add(plan.getPlatformId());
        if (plan.getMerchantId() != null) used.add(plan.getMerchantId());
        List<Ticket> tickets = selected(order.getUserId(), used, false);
        LocalDateTime deadline = tickets.isEmpty() ? null : order.getOrderTime().plusMinutes(15);
        for (Ticket ticket : tickets) if (ticket.getExpiresAt().isBefore(deadline)) deadline = ticket.getExpiresAt();
        jdbc.update("INSERT INTO coupon_checkout (order_id,user_id,request_key,subtotal_cents,platform_cents,merchant_cents,deadline)" +
            " VALUES (?,?,?,?,?,?,?)", order.getId(), order.getUserId(), key, basket.getSubtotalCents(),
            plan.getPlatformCents(), plan.getMerchantCents(), deadline == null ? null : Timestamp.valueOf(deadline));
        for (Ticket ticket : tickets) {
            Campaign c = ticket.getCampaign();
            long discount = "platform".equals(c.getIssuer()) ? plan.getPlatformCents() : plan.getMerchantCents();
            must(jdbc.update("UPDATE coupon_ticket SET state='locked',order_id=? WHERE id=? AND user_id=? AND state='available'",
                order.getId(), ticket.getId(), order.getUserId()));
            jdbc.update("INSERT INTO coupon_redemption (order_id,issuer,campaign_id,ticket_id,user_id,discount_cents,rule_snapshot,state)" +
                " VALUES (?,?,?,?,?,?,?,'locked')", order.getId(), c.getIssuer(), c.getId(), ticket.getId(),
                order.getUserId(), discount, snapshot(ticket));
        }
        List<Object[]> lines = new ArrayList<>();
        for (int i = 0; i < basket.getLines().size(); i++) {
            lines.add(new Object[]{order.getId(), basket.getLines().get(i).getId(), plan.getPlatformLines()[i], plan.getMerchantLines()[i]});
        }
        jdbc.batchUpdate("INSERT INTO coupon_order_line (order_id,line_id,platform_cents,merchant_cents) VALUES (?,?,?,?)", lines);
    }

    /** Called after the order and student locks. Locking campaigns also serializes moderation. */
    public String paymentProblem(Orders order) {
        if (!hasDiscount(order)) return null;
        List<Map<String, Object>> locked = lockRedemptions(order);
        if (locked.isEmpty()) return null; // Historical order using the original coupon table.
        LocalDateTime now = LocalDateTime.now();
        boolean first = store.firstOrder(order.getUserId());
        for (Map<String, Object> row : locked) {
            if (!"locked".equals(row.get("redemption_state")) || !"locked".equals(row.get("ticket_state")) ||
                !Objects.equals(order.getId(), asLong(row.get("ticket_order")))) return "优惠券锁定已失效";
            if ("void".equals(row.get("campaign_state"))) return "订单中的优惠券已作废";
            if (!time(row.get("deadline")).isAfter(now) || !time(row.get("expires_at")).isAfter(now)) return "优惠券支付时限已过";
            if ("new".equals(row.get("audience")) && !first) return "此优惠券仅限首单";
        }
        return null;
    }

    public void redeem(Orders order) {
        if (!hasDiscount(order)) return;
        int rows = jdbc.update("UPDATE coupon_redemption SET state='used',used_at=NOW() WHERE order_id=? AND state='locked'", order.getId());
        if (rows == 0) return;
        int tickets = jdbc.update("UPDATE coupon_ticket SET state='used' WHERE order_id=? AND user_id=? AND state='locked'",
            order.getId(), order.getUserId());
        if (tickets != rows) throw new CustomException("优惠券核销状态发生变化");
    }

    /** Only a cancelled or fully refunded order releases tickets. Issued stock is never refilled. */
    public void release(Orders order) {
        if (!hasDiscount(order)) return;
        List<Map<String, Object>> rows = lockRedemptions(order);
        for (Map<String, Object> row : rows) {
            String state = (String) row.get("redemption_state");
            if (!"locked".equals(state) && !"used".equals(state)) continue;
            String next = "available";
            if ("void".equals(row.get("campaign_state"))) next = "void";
            else if (!time(row.get("expires_at")).isAfter(LocalDateTime.now())) next = "expired";
            else if ("used".equals(state) && "new".equals(row.get("audience"))) next = "void";
            must(jdbc.update("UPDATE coupon_ticket SET state=?,order_id=NULL WHERE id=? AND order_id=? AND user_id=? AND state=?",
                next, row.get("ticket_id"), order.getId(), order.getUserId(), state));
            String history = "locked".equals(state) ? "released" : "available".equals(next) ? "returned" : "forfeited";
            must(jdbc.update("UPDATE coupon_redemption SET state=?,released_at=NOW() WHERE order_id=? AND issuer=?",
                history, order.getId(), row.get("issuer")));
        }
    }

    private List<Map<String, Object>> lockRedemptions(Orders order) {
        List<Long> campaigns = jdbc.queryForList("SELECT campaign_id FROM coupon_redemption WHERE order_id=?",
            Long.class, order.getId());
        store.lockCampaigns(campaigns);
        return jdbc.queryForList("SELECT r.issuer,r.ticket_id,r.state AS redemption_state,t.state AS ticket_state," +
            " t.order_id AS ticket_order,t.expires_at,c.state AS campaign_state,c.audience,x.deadline FROM coupon_redemption r" +
            " JOIN coupon_ticket t ON t.id=r.ticket_id JOIN coupon_checkout x ON x.order_id=r.order_id" +
            " JOIN coupon_campaign c ON c.id=r.campaign_id WHERE r.order_id=?", order.getId());
    }

    public List<Long> expiredOrders() {
        return jdbc.queryForList("SELECT o.id FROM coupon_checkout x JOIN orders o ON o.id=x.order_id" +
            " WHERE o.status=1 AND x.deadline IS NOT NULL AND (x.deadline<=NOW() OR EXISTS (SELECT 1" +
            " FROM coupon_redemption r JOIN coupon_campaign c ON c.id=r.campaign_id WHERE r.order_id=o.id AND c.state='void'))" +
            " ORDER BY x.deadline LIMIT 50", Long.class);
    }

    public Map<String, Object> summary(Orders order) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT subtotal_cents,platform_cents,merchant_cents,DATE_FORMAT(deadline,'%Y-%m-%d %H:%i:%s') AS deadline" +
            " FROM coupon_checkout WHERE order_id=?", order.getId());
        if (rows.isEmpty()) return Collections.emptyMap();
        Map<String, Object> result = rows.get(0);
        result.put("coupons", jdbc.queryForList("SELECT issuer,discount_cents,JSON_UNQUOTE(JSON_EXTRACT(rule_snapshot,'$.name')) AS name," +
            " state FROM coupon_redemption WHERE order_id=? ORDER BY issuer DESC", order.getId()));
        result.put("partialRefundCents", jdbc.queryForObject("SELECT COALESCE(SUM(amount_cents),0) FROM coupon_partial_refund WHERE order_id=?",
            Long.class, order.getId()));
        result.put("lines", jdbc.queryForList("SELECT line_id,platform_cents,merchant_cents,refunded_quantity" +
            " FROM coupon_order_line WHERE order_id=? ORDER BY line_id", order.getId()));
        return result;
    }

    private List<Ticket> available(long user, boolean onlyAvailable) {
        String where = onlyAvailable ? " AND t.state='available' AND t.expires_at>NOW()" :
            " AND t.state IN ('available','locked','expired','void')";
        return store.tickets(TICKET + " WHERE t.user_id=?" + where + " ORDER BY t.expires_at,t.id", user);
    }

    private List<Ticket> selected(long user, List<Long> ticketIds, boolean lock) {
        List<Long> ids = validateIds(ticketIds);
        if (ids.isEmpty()) return Collections.emptyList();
        List<Object> args = new ArrayList<>();
        args.add(user);
        args.addAll(ids);
        String where = " WHERE t.user_id=? AND t.id IN (" + placeholders(ids.size()) + ")";
        if (lock) {
            store.lockCampaigns(jdbc.queryForList("SELECT DISTINCT t.campaign_id FROM coupon_ticket t" + where,
                Long.class, args.toArray()));
            jdbc.queryForList("SELECT t.id FROM coupon_ticket t" + where + " ORDER BY t.id FOR UPDATE",
                Long.class, args.toArray());
        }
        return store.tickets(TICKET + where, args.toArray());
    }

    private List<Option> options(List<Ticket> tickets, Basket basket, long user) {
        if (tickets.isEmpty()) return new ArrayList<>();
        boolean first = store.firstOrder(user);
        return tickets.stream().map(ticket -> CouponRules.evaluate(ticket, basket, first)).collect(Collectors.toList());
    }

    private static List<Long> validateIds(List<Long> ids) {
        if (ids == null) return Collections.emptyList();
        if (ids.size() > 2 || ids.contains(null) || new HashSet<>(ids).size() != ids.size()) {
            throw new CustomException("每单最多使用一张平台券和一张商家券");
        }
        return ids;
    }

    private Plan choose(Basket basket, List<Option> options, List<Long> ids) {
        Option platform = null;
        Option merchant = null;
        for (Long id : validateIds(ids)) {
            Option found = options.stream().filter(option -> option.getTicket().getId() == id).findFirst()
                .orElseThrow(() -> new CustomException("优惠券不存在或不属于当前用户"));
            if (found.getReason() != null) throw new CustomException(found.getTicket().getCampaign().getName() + "：" + found.getReason());
            boolean isPlatform = "platform".equals(found.getTicket().getCampaign().getIssuer());
            if ((isPlatform && platform != null) || (!isPlatform && merchant != null)) {
                throw new CustomException("同一主体的优惠券不能叠加");
            }
            if (isPlatform) platform = found;
            else merchant = found;
        }
        return CouponRules.plan(basket, platform, merchant);
    }

    private String snapshot(Ticket ticket) {
        Campaign c = ticket.getCampaign();
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("name", c.getName());
        rule.put("description", c.getDescription());
        rule.put("issuer", c.getIssuer());
        rule.put("merchantId", c.getMerchantId());
        rule.put("method", c.getMethod());
        rule.put("value", c.getValue());
        rule.put("minCents", c.getMinCents());
        rule.put("capCents", c.getCapCents());
        rule.put("stackable", c.isStackable());
        rule.put("audience", c.getAudience());
        Map<String, List<Long>> scopes = new LinkedHashMap<>(c.getScopes());
        scopes.remove("student");
        rule.put("scopes", scopes);
        rule.put("expiresAt", ticket.getExpiresAt().toString());
        try {
            return json.writeValueAsString(rule);
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("无法保存优惠规则", error);
        }
    }

    private static boolean hasDiscount(Orders order) {
        return order.getCouponAmount() != null && order.getCouponAmount().compareTo(BigDecimal.ZERO) > 0;
    }
}
