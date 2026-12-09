package com.java_project.reggie.coupons;

import com.java_project.reggie.common.CustomException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.java_project.reggie.coupons.CouponModels.*;

@Repository
class CouponStore {
    static final String CAMPAIGN = "SELECT c.*, m.name AS merchant_name FROM coupon_campaign c LEFT JOIN merchant m ON m.id=c.merchant_id";
    static final String TICKET = "SELECT t.id,t.campaign_id,t.state,t.acquired_at,t.expires_at,t.order_id FROM coupon_ticket t";
    private final JdbcTemplate jdbc;

    CouponStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    Campaign one(long id, boolean lock) {
        if (lock && jdbc.queryForList("SELECT id FROM coupon_campaign WHERE id=? FOR UPDATE", Long.class, id).isEmpty()) {
            throw new CustomException("优惠券活动不存在");
        }
        List<Campaign> rows = campaigns(CAMPAIGN + " WHERE c.id=?", id);
        if (rows.isEmpty()) throw new CustomException("优惠券活动不存在");
        return rows.get(0);
    }

    List<Campaign> campaigns(String sql, Object... args) {
        List<Campaign> rows = jdbc.query(sql, CouponStore::readCampaign, args);
        decorate(rows);
        return rows;
    }

    List<Ticket> tickets(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) return Collections.emptyList();
        List<Long> ids = rows.stream().map(row -> asLong(row.get("campaign_id"))).distinct().collect(Collectors.toList());
        Map<Long, Campaign> campaigns = campaigns(CAMPAIGN + " WHERE c.id IN (" + placeholders(ids.size()) + ")", ids.toArray())
            .stream().collect(Collectors.toMap(Campaign::getId, campaign -> campaign));
        List<Ticket> tickets = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Map<String, Object> row : rows) {
            Campaign c = campaigns.get(asLong(row.get("campaign_id")));
            String state = (String) row.get("state");
            LocalDateTime expiry = time(row.get("expires_at"));
            if ("available".equals(state)) {
                if ("void".equals(c.getState())) state = "void";
                else if (!expiry.isAfter(now)) state = "expired";
            }
            tickets.add(new Ticket(asLong(row.get("id")), c, state, time(row.get("acquired_at")),
                expiry, asLong(row.get("order_id"))));
        }
        return tickets;
    }

    String catalogName(String kind, Long id) {
        String table;
        switch (kind) {
            case "merchant": table = "merchant"; break;
            case "canteen": table = "canteen"; break;
            case "dish": table = "dish"; break;
            case "setmeal": table = "setmeal"; break;
            default: throw new CustomException("适用范围无效");
        }
        List<String> rows = jdbc.queryForList("SELECT name FROM " + table + " WHERE id=?", String.class, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void decorate(List<Campaign> rows) {
        if (rows.isEmpty()) return;
        Map<Long, Campaign> byId = rows.stream().collect(Collectors.toMap(Campaign::getId, row -> row));
        jdbc.query("SELECT s.campaign_id,s.kind,s.target_id,COALESCE(m.name,c.name,d.name,sm.name) AS label" +
            " FROM coupon_scope s LEFT JOIN merchant m ON s.kind='merchant' AND m.id=s.target_id" +
            " LEFT JOIN canteen c ON s.kind='canteen' AND c.id=s.target_id" +
            " LEFT JOIN dish d ON s.kind='dish' AND d.id=s.target_id" +
            " LEFT JOIN setmeal sm ON s.kind='setmeal' AND sm.id=s.target_id" +
            " WHERE s.campaign_id IN (" + placeholders(rows.size()) + ") ORDER BY s.kind,s.target_id",
            (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                Campaign c = byId.get(rs.getLong("campaign_id"));
                c.getScopes().computeIfAbsent(rs.getString("kind"), k -> new ArrayList<>()).add(rs.getLong("target_id"));
                String name = rs.getString("label");
                if (name != null) c.getScopeLabels().add(name);
            }, byId.keySet().toArray());
        LocalDateTime now = LocalDateTime.now();
        for (Campaign c : rows) {
            if (c.getMerchantName() != null) c.getScopeLabels().add(0, c.getMerchantName());
            c.setActivity(CouponRules.activity(c, now));
        }
    }

    private static Campaign readCampaign(ResultSet rs, int index) throws SQLException {
        Campaign c = new Campaign();
        c.setId(rs.getLong("id"));
        c.setIssuer(rs.getString("issuer"));
        c.setMerchantId(nullableLong(rs, "merchant_id"));
        c.setMerchantName(rs.getString("merchant_name"));
        c.setName(rs.getString("name"));
        c.setDescription(rs.getString("description"));
        c.setMethod(rs.getString("method"));
        c.setAudience(rs.getString("audience"));
        c.setState(rs.getString("state"));
        c.setValue(rs.getInt("value"));
        c.setMinCents(rs.getInt("min_cents"));
        c.setCapCents((Integer) rs.getObject("cap_cents"));
        c.setTotalCount(rs.getInt("total_count"));
        c.setIssuedCount(rs.getInt("issued_count"));
        c.setPerUser(rs.getInt("per_user"));
        c.setValidDays(rs.getInt("valid_days"));
        c.setVersion(rs.getInt("version"));
        c.setClaimStart(time(rs.getObject("claim_start")));
        c.setClaimEnd(time(rs.getObject("claim_end")));
        c.setUseUntil(time(rs.getObject("use_until")));
        c.setPublishedAt(time(rs.getObject("published_at")));
        c.setStackable(rs.getBoolean("stackable"));
        c.setModeratorHold(rs.getBoolean("moderator_hold"));
        c.setScopeLabels(new ArrayList<>());
        return c;
    }

    static String placeholders(int size) {
        return IntStream.range(0, size).mapToObj(i -> "?").collect(Collectors.joining(","));
    }

    long insert(String sql, Object... args) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            return statement;
        }, keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    static Long asLong(Object value) { return value == null ? null : ((Number) value).longValue(); }

    static Long nullableLong(ResultSet rs, String name) throws SQLException {
        long value = rs.getLong(name);
        return rs.wasNull() ? null : value;
    }

    static LocalDateTime time(Object value) {
        if (value == null) return null;
        if (value instanceof Timestamp) return ((Timestamp) value).toLocalDateTime();
        return (LocalDateTime) value;
    }

    void lockCampaigns(Collection<Long> ids) {
        for (Long id : new TreeSet<>(ids)) {
            jdbc.queryForList("SELECT id FROM coupon_campaign WHERE id=? FOR UPDATE", Long.class, id);
        }
    }

    boolean firstOrder(long userId) {
        return jdbc.queryForList("SELECT id FROM orders WHERE user_id=? AND checkout_time IS NOT NULL LIMIT 1",
            Long.class, userId).isEmpty();
    }

    static void must(int count) {
        if (count != 1) throw new CustomException("优惠券状态发生变化，请刷新后重试");
    }
}
