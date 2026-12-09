package com.java_project.reggie.coupons;

import com.java_project.reggie.common.BaseContext;
import com.java_project.reggie.common.CustomException;
import com.java_project.reggie.entity.User;
import com.java_project.reggie.mapper.UserMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

import static com.java_project.reggie.coupons.CouponCampaignService.*;
import static com.java_project.reggie.coupons.CouponModels.*;
import static com.java_project.reggie.coupons.CouponStore.*;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CouponStudentService {
    private static final String TICKET_STATE =
        "(CASE WHEN t.state='available' AND c.state='void' THEN 'void'" +
        " WHEN t.state='available' AND t.expires_at<=NOW() THEN 'expired' ELSE t.state END)";
    private final JdbcTemplate jdbc;
    private final CouponStore store;
    private final UserMapper users;
    private final CouponCampaignService campaigns;

    CouponStudentService(JdbcTemplate jdbc, CouponStore store, UserMapper users, CouponCampaignService campaigns) {
        this.jdbc = jdbc;
        this.store = store;
        this.users = users;
        this.campaigns = campaigns;
    }

    static Long student() {
        if (!BaseContext.isStudent() || BaseContext.getThreadLocal() == null) throw new CustomException("需要学生账号");
        return BaseContext.getThreadLocal();
    }

    public Page<Campaign> center(String tab, Long merchant, int number, int size) {
        long user = student();
        int offset = offset(number, size);
        List<Object> args = new ArrayList<>();
        args.add(user);
        StringBuilder sql = new StringBuilder(CAMPAIGN +
            " WHERE c.state='published' AND (c.audience<>'targeted' OR EXISTS (SELECT 1 FROM coupon_scope target" +
            " WHERE target.campaign_id=c.id AND target.kind='student' AND target.target_id=?))");
        switch (tab) {
            case "all": break;
            case "platform": case "merchant": filter(sql, args, "c.issuer", tab); break;
            case "new": filter(sql, args, "c.audience", "new"); break;
            case "soon": sql.append(" AND c.claim_start<=NOW() AND c.claim_end>NOW() AND c.claim_end<=NOW()+INTERVAL 3 DAY" +
                " AND c.issued_count<c.total_count"); break;
            default: throw new CustomException("领券分类无效");
        }
        if (merchant != null) {
            List<Long> canteens = jdbc.queryForList("SELECT canteen_id FROM merchant WHERE id=?", Long.class, merchant);
            sql.append(" AND (c.merchant_id IS NULL OR c.merchant_id=?)");
            args.add(merchant);
            addScopeMatch(sql, args, "merchant", merchant);
            addScopeMatch(sql, args, "canteen", canteens.isEmpty() ? null : canteens.get(0));
        }
        args.add(size + 1);
        args.add(offset);
        List<Campaign> rows = store.campaigns(sql + " ORDER BY (c.claim_end<=NOW()), (c.claim_start>NOW()), c.id DESC LIMIT ? OFFSET ?", args.toArray());
        Map<Long, Integer> counts = counts(user, rows);
        boolean first = store.firstOrder(user);
        for (Campaign c : rows) {
            c.setClaimed(counts.getOrDefault(c.getId(), 0));
            c.setClaimState(claimState(c, c.getClaimed(), first));
            redact(c);
        }
        return page(rows, number, size);
    }

    public List<Campaign> atWindow(long merchant) {
        long user = student();
        List<Long> canteens = jdbc.queryForList("SELECT canteen_id FROM merchant WHERE id=? AND status=1", Long.class, merchant);
        if (canteens.isEmpty()) return Collections.emptyList();
        List<Object> args = new ArrayList<>(Arrays.asList(user, merchant, user));
        StringBuilder sql = new StringBuilder(CAMPAIGN + " WHERE c.state='published' AND c.claim_start<=NOW()" +
            " AND c.claim_end>NOW() AND c.issued_count<c.total_count" +
            " AND (c.audience<>'targeted' OR EXISTS (SELECT 1 FROM coupon_scope s WHERE s.campaign_id=c.id" +
            " AND s.kind='student' AND s.target_id=?)) AND (c.merchant_id IS NULL OR c.merchant_id=?)" +
            " AND (SELECT COUNT(*) FROM coupon_ticket t WHERE t.campaign_id=c.id AND t.user_id=?)<c.per_user");
        if (!store.firstOrder(user)) sql.append(" AND c.audience<>'new'");
        addScopeMatch(sql, args, "merchant", merchant);
        addScopeMatch(sql, args, "canteen", canteens.get(0));
        sql.append(" AND (NOT EXISTS (SELECT 1 FROM coupon_scope s WHERE s.campaign_id=c.id AND s.kind IN ('dish','setmeal'))" +
            " OR EXISTS (SELECT 1 FROM coupon_scope s JOIN dish d ON d.id=s.target_id WHERE s.campaign_id=c.id AND s.kind='dish'" +
            " AND d.merchant_id=? AND d.status=1 AND COALESCE(d.is_deleted,0)=0)" +
            " OR EXISTS (SELECT 1 FROM coupon_scope s JOIN setmeal z ON z.id=s.target_id WHERE s.campaign_id=c.id AND s.kind='setmeal'" +
            " AND z.status=1 AND COALESCE(z.is_deleted,0)=0 AND EXISTS (SELECT 1 FROM setmeal_dish x WHERE x.setmeal_id=z.id)" +
            " AND NOT EXISTS (SELECT 1 FROM setmeal_dish x LEFT JOIN dish d ON d.id=x.dish_id WHERE x.setmeal_id=z.id" +
            " AND (d.id IS NULL OR d.merchant_id IS NULL OR d.merchant_id<>? OR COALESCE(d.status,0)<>1 OR COALESCE(d.is_deleted,0)<>0))))");
        args.add(merchant);
        args.add(merchant);
        List<Campaign> rows = store.campaigns(sql + " ORDER BY c.issuer='merchant' DESC,c.claim_end,c.id LIMIT 3", args.toArray());
        rows.forEach(CouponStudentService::redact);
        return rows;
    }

    public Page<Ticket> pack(String state, int number, int size) {
        long user = student();
        int offset = offset(number, size);
        boolean first = store.firstOrder(user);
        String stateSql = first ? TICKET_STATE : "(CASE WHEN t.state='available' AND c.audience='new'" +
            " AND t.expires_at>NOW() THEN 'void' ELSE " + TICKET_STATE + " END)";
        StringBuilder sql = new StringBuilder(TICKET + " JOIN coupon_campaign c ON c.id=t.campaign_id WHERE t.user_id=?");
        List<Object> args = new ArrayList<>();
        args.add(user);
        if ("soon".equals(state)) {
            sql.append(" AND ").append(stateSql).append("='available' AND t.expires_at<=NOW()+INTERVAL 3 DAY");
        } else {
            if (!Arrays.asList("available","locked","used","expired","void").contains(state)) throw new CustomException("卡包分类无效");
            filter(sql, args, stateSql, state);
        }
        args.add(size + 1);
        args.add(offset);
        List<Ticket> result = store.tickets(sql + " ORDER BY t.acquired_at DESC,t.id DESC LIMIT ? OFFSET ?", args.toArray());
        result.replaceAll(ticket -> {
            redact(ticket.getCampaign());
            if (!first && "available".equals(ticket.getState()) && "new".equals(ticket.getCampaign().getAudience())) {
                return new Ticket(ticket.getId(), ticket.getCampaign(), "void", ticket.getAcquiredAt(), ticket.getExpiresAt(), ticket.getOrderId());
            }
            return ticket;
        });
        return page(result, number, size);
    }

    public Ticket claim(long campaignId, String request) {
        return issue(campaignId, student(), CouponModels.key(request), false);
    }

    public Ticket grant(long campaignId, Issue issue) {
        if (campaigns.owner() != null) throw new CustomException("仅管理员可以主动发放平台券");
        if (issue.getUserId() == null) throw new CustomException("请选择领取学生");
        return issue(campaignId, issue.getUserId(), CouponModels.key(issue.getRequestKey()), true);
    }

    private Ticket issue(long campaignId, long userId, String request, boolean grant) {
        User user = users.selectForUpdate(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus()) || !Integer.valueOf(1).equals(user.getUserType())) {
            throw new CustomException("学生账号不存在或不可用");
        }
        Campaign c = store.one(campaignId, true);
        if (grant && !"platform".equals(c.getIssuer())) throw new CustomException("仅平台优惠券可主动发放");
        String source = grant ? "grant" : "claim";
        List<Ticket> previous = store.tickets(TICKET + " WHERE t.campaign_id=? AND t.user_id=? AND t.source=? AND t.request_key=?",
            campaignId, userId, source, request);
        if (!previous.isEmpty()) return sanitise(previous.get(0));
        LocalDateTime now = LocalDateTime.now().withNano(0);
        if (!"active".equals(CouponRules.activity(c, now))) throw new CustomException("活动未开放、已结束或已领完");
        if (!CouponRules.contains(c, "student", userId) || ("new".equals(c.getAudience()) && !store.firstOrder(userId))) {
            throw new CustomException("你不在此优惠券适用人群内");
        }
        long already = jdbc.queryForObject("SELECT COUNT(*) FROM coupon_ticket WHERE campaign_id=? AND user_id=?",
            Long.class, campaignId, userId);
        if (already >= c.getPerUser()) throw new CustomException("已达到每人限领数量");
        must(jdbc.update("UPDATE coupon_campaign SET issued_count=issued_count+1 WHERE id=? AND issued_count<total_count", campaignId));
        LocalDateTime expiry = now.plusDays(c.getValidDays());
        if (c.getUseUntil() != null && c.getUseUntil().isBefore(expiry)) expiry = c.getUseUntil();
        long ticketId = store.insert("INSERT INTO coupon_ticket (campaign_id,user_id,source,issuer_employee_id,request_key,acquired_at,expires_at)" +
            " VALUES (?,?,?,?,?,?,?)", campaignId, userId, source, grant ? BaseContext.getThreadLocal() : null,
            request, Timestamp.valueOf(now), Timestamp.valueOf(expiry));
        if (grant) campaigns.log(campaignId, "grant", "学生 ID " + userId);
        return sanitise(store.tickets(TICKET + " WHERE t.id=?", ticketId).get(0));
    }

    public List<Map<String, Object>> useHistory(long ticketId) {
        long user = student();
        return jdbc.queryForList("SELECT r.order_id,r.state,r.discount_cents,DATE_FORMAT(r.used_at,'%Y-%m-%d %H:%i:%s') AS used_at,DATE_FORMAT(r.released_at,'%Y-%m-%d %H:%i:%s') AS released_at,o.number" +
            " FROM coupon_redemption r JOIN orders o ON o.id=r.order_id WHERE r.ticket_id=? AND r.user_id=?" +
            " ORDER BY r.order_id DESC LIMIT 30", ticketId, user);
    }

    private Map<Long, Integer> counts(long student, List<Campaign> rows) {
        if (rows.isEmpty()) return Collections.emptyMap();
        List<Object> args = new ArrayList<>();
        args.add(student);
        args.addAll(rows.stream().map(Campaign::getId).collect(Collectors.toList()));
        return jdbc.query("SELECT campaign_id,COUNT(*) AS issued FROM coupon_ticket WHERE user_id=? AND campaign_id IN (" +
            placeholders(rows.size()) + ") GROUP BY campaign_id", rs -> {
                Map<Long, Integer> result = new HashMap<>();
                while (rs.next()) result.put(rs.getLong(1), rs.getInt(2));
                return result;
            }, args.toArray());
    }

    private static void addScopeMatch(StringBuilder sql, List<Object> args, String kind, Long target) {
        sql.append(" AND (NOT EXISTS (SELECT 1 FROM coupon_scope s WHERE s.campaign_id=c.id AND s.kind=?)" +
            " OR EXISTS (SELECT 1 FROM coupon_scope s WHERE s.campaign_id=c.id AND s.kind=? AND s.target_id=?))");
        args.add(kind);
        args.add(kind);
        args.add(target);
    }

    private static String claimState(Campaign c, int count, boolean first) {
        if (count >= c.getPerUser()) return "claimed";
        if (!"active".equals(c.getActivity())) return c.getActivity();
        return "new".equals(c.getAudience()) && !first ? "ineligible" : "active";
    }

    static void redact(Campaign c) { c.getScopes().remove("student"); }

    private static Ticket sanitise(Ticket ticket) {
        redact(ticket.getCampaign());
        return ticket;
    }
}
