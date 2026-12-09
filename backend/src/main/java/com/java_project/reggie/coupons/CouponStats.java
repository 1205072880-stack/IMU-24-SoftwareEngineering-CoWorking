package com.java_project.reggie.coupons;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class CouponStats {
    private final JdbcTemplate jdbc;
    private final CouponCampaignService campaigns;

    CouponStats(JdbcTemplate jdbc, CouponCampaignService campaigns) {
        this.jdbc = jdbc;
        this.campaigns = campaigns;
    }

    public Map<String, Object> overview() {
        Long merchant = campaigns.owner();
        Map<String, Object> result = jdbc.queryForMap("SELECT COUNT(*) AS campaigns," +
            " COALESCE(SUM(c.issuer='platform'),0) AS platformCampaigns,COALESCE(SUM(c.issuer='merchant'),0) AS merchantCampaigns," +
            " COALESCE(SUM(c.state='published' AND NOW()>=c.claim_start AND NOW()<c.claim_end AND c.issued_count<c.total_count),0) AS active," +
            " COALESCE(SUM(CASE WHEN c.published_at IS NOT NULL THEN c.total_count ELSE 0 END),0) AS capacity," +
            " COALESCE(SUM(c.issued_count),0) AS issued FROM coupon_campaign c WHERE (? IS NULL OR c.merchant_id=?)", merchant, merchant);

        result.putAll(jdbc.queryForMap("SELECT COUNT(DISTINCT CASE WHEN r.used_at IS NOT NULL THEN r.ticket_id END) AS usedTickets," +
            " COUNT(CASE WHEN r.state='used' AND o.status BETWEEN 2 AND 5 THEN 1 END) AS redemptions," +
            " COALESCE(SUM(CASE WHEN r.issuer='platform' AND r.state='used' AND o.status BETWEEN 2 AND 5" +
            " THEN r.discount_cents-COALESCE(x.platform_cents,0) ELSE 0 END),0) AS platformCents," +
            " COALESCE(SUM(CASE WHEN r.issuer='merchant' AND r.state='used' AND o.status BETWEEN 2 AND 5" +
            " THEN r.discount_cents-COALESCE(x.merchant_cents,0) ELSE 0 END),0) AS merchantCents" +
            " FROM coupon_redemption r JOIN coupon_campaign c ON c.id=r.campaign_id JOIN orders o ON o.id=r.order_id" +
            " LEFT JOIN (SELECT order_id,SUM(refunded_platform_cents) AS platform_cents,SUM(refunded_merchant_cents) AS merchant_cents" +
            " FROM coupon_order_line GROUP BY order_id) x ON x.order_id=r.order_id" +
            " WHERE (? IS NULL OR c.merchant_id=?)", merchant, merchant));

        result.put("orderCents", jdbc.queryForObject("SELECT COALESCE(SUM(o.amount-COALESCE(p.refunded,0)),0) FROM orders o" +
            " LEFT JOIN (SELECT order_id,SUM(amount_cents) AS refunded FROM coupon_partial_refund GROUP BY order_id) p ON p.order_id=o.id" +
            " WHERE o.status BETWEEN 2 AND 5 AND EXISTS (SELECT 1 FROM coupon_redemption r JOIN coupon_campaign c ON c.id=r.campaign_id" +
            " WHERE r.order_id=o.id AND r.state='used' AND (? IS NULL OR c.merchant_id=?))", Long.class, merchant, merchant));
        result.put("trend", trend(merchant));
        result.put("ranking", ranking(merchant));
        if (merchant == null) result.put("merchants", merchants());
        return result;
    }

    private List<Map<String, Object>> trend(Long merchant) {
        return jdbc.queryForList("SELECT DATE_FORMAT(days.day,'%Y-%m-%d') AS day,COALESCE(i.issued,0) AS issued,COALESCE(r.used,0) AS used FROM" +
            " (WITH RECURSIVE d AS (SELECT CURRENT_DATE AS day UNION ALL SELECT day-INTERVAL 1 DAY FROM d WHERE day>CURRENT_DATE-INTERVAL 13 DAY)" +
            " SELECT day FROM d) days LEFT JOIN" +
            " (SELECT DATE(t.acquired_at) AS day,COUNT(*) AS issued FROM coupon_ticket t JOIN coupon_campaign c ON c.id=t.campaign_id" +
            " WHERE t.acquired_at>=CURRENT_DATE-INTERVAL 13 DAY AND (? IS NULL OR c.merchant_id=?) GROUP BY DATE(t.acquired_at)) i ON i.day=days.day LEFT JOIN" +
            " (SELECT DATE(r.used_at) AS day,COUNT(*) AS used FROM coupon_redemption r JOIN coupon_campaign c ON c.id=r.campaign_id" +
            " WHERE r.used_at>=CURRENT_DATE-INTERVAL 13 DAY AND (? IS NULL OR c.merchant_id=?) GROUP BY DATE(r.used_at)) r ON r.day=days.day" +
            " ORDER BY days.day", merchant, merchant, merchant, merchant);
    }

    private List<Map<String, Object>> ranking(Long merchant) {
        return jdbc.queryForList("SELECT c.id,c.name,c.issuer,c.issued_count AS issued,COUNT(r.order_id) AS used," +
            " COALESCE(SUM(r.discount_cents),0) AS discount_cents FROM coupon_campaign c" +
            " LEFT JOIN coupon_redemption r ON r.campaign_id=c.id AND r.state='used'" +
            " WHERE (? IS NULL OR c.merchant_id=?) AND c.published_at IS NOT NULL" +
            " GROUP BY c.id ORDER BY used DESC,issued DESC,c.id DESC LIMIT 8", merchant, merchant);
    }

    private List<Map<String, Object>> merchants() {
        return jdbc.queryForList("SELECT m.id,m.name,COUNT(DISTINCT o.id) AS orders,COUNT(r.ticket_id) AS redemptions," +
            " COALESCE(SUM(CASE WHEN r.issuer='merchant' THEN r.discount_cents-COALESCE(x.merchant_cents,0) ELSE 0 END),0) AS discount_cents" +
            " FROM coupon_redemption r JOIN orders o ON o.id=r.order_id JOIN merchant m ON m.id=o.merchant_id" +
            " LEFT JOIN (SELECT order_id,SUM(refunded_merchant_cents) AS merchant_cents FROM coupon_order_line GROUP BY order_id) x ON x.order_id=r.order_id" +
            " WHERE r.state='used' AND o.status BETWEEN 2 AND 5 GROUP BY m.id,m.name ORDER BY orders DESC,m.id LIMIT 12");
    }
}
