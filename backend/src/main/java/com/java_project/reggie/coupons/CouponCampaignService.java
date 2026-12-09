package com.java_project.reggie.coupons;

import com.java_project.reggie.common.AuthHelper;
import com.java_project.reggie.common.BaseContext;
import com.java_project.reggie.common.CustomException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

import static com.java_project.reggie.coupons.CouponModels.*;
import static com.java_project.reggie.coupons.CouponStore.*;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CouponCampaignService {
    private final JdbcTemplate jdbc;
    private final CouponStore store;
    private final AuthHelper auth;

    CouponCampaignService(JdbcTemplate jdbc, CouponStore store, AuthHelper auth) {
        this.jdbc = jdbc;
        this.store = store;
        this.auth = auth;
    }

    Long owner() {
        if (!"employee".equals(BaseContext.getType())) throw new CustomException("需要营销管理权限");
        if ("admin".equals(BaseContext.getRole())) return null;
        if (!"merchant".equals(BaseContext.getRole())) throw new CustomException("需要商家权限");
        Long merchant = auth.getCurrentMerchantId();
        if (merchant == null) throw new CustomException("商家账号未绑定窗口");
        return merchant;
    }

    Campaign visible(long id, boolean lock) {
        Long merchant = owner();
        Campaign c = store.one(id, lock);
        if (merchant != null && !merchant.equals(c.getMerchantId())) throw new CustomException("无权查看其他主体的优惠券");
        return c;
    }

    public Page<Campaign> list(String q, String issuer, String method, String state, Long merchant, int page, int size) {
        Long mine = owner();
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder(CouponStore.CAMPAIGN + " WHERE c.name LIKE ? ESCAPE '!'");
        args.add(pattern(q));
        filter(sql, args, "c.merchant_id", mine == null ? merchant : mine);
        filter(sql, args, "c.issuer", empty(issuer));
        filter(sql, args, "c.method", empty(method));
        filter(sql, args, ACTIVITY, empty(state));
        args.add(size + 1);
        args.add(offset(page, size));
        return page(store.campaigns(sql + " ORDER BY c.id DESC LIMIT ? OFFSET ?", args.toArray()), page, size);
    }

    private static final String ACTIVITY = "(CASE WHEN c.state<>'published' THEN c.state" +
        " WHEN c.claim_end<=NOW() THEN 'ended' WHEN c.claim_start>NOW() THEN 'upcoming'" +
        " WHEN c.issued_count>=c.total_count THEN 'sold_out' ELSE 'active' END)";

    static void filter(StringBuilder sql, List<Object> args, String fixedColumn, Object value) {
        if (value != null) {
            sql.append(" AND ").append(fixedColumn).append("=?");
            args.add(value);
        }
    }

    static String empty(String value) { return value == null || value.isEmpty() ? null : value; }

    public Campaign detail(long id) { return visible(id, false); }

    public Campaign create(Draft draft) {
        Long merchant = owner();
        validate(draft, merchant);
        List<Object> fields = fields(draft);
        fields.add(0, merchant);
        fields.add(0, merchant == null ? "platform" : "merchant");
        long id = store.insert("INSERT INTO coupon_campaign (issuer,merchant_id,name,description,method,value,min_cents,cap_cents," +
            "total_count,per_user,claim_start,claim_end,valid_days,use_until,audience,stackable) VALUES (" + placeholders(16) + ")", fields.toArray());
        saveScopes(id, draft.getScopes());
        log(id, "create", "");
        return store.one(id, false);
    }

    public Campaign edit(long id, Draft draft) {
        Long owner = owner();
        Campaign c = visible(id, true);
        if (!Objects.equals(c.getMerchantId(), owner)) throw new CustomException("只能编辑自己发放的优惠券");
        boolean upcoming = "upcoming".equals(c.getActivity());
        if ((!upcoming && !"draft".equals(c.getState())) || c.getIssuedCount() != 0) {
            throw new CustomException("仅草稿或未开始且无人领券的活动可编辑");
        }
        if (!Objects.equals(c.getVersion(), draft.getVersion())) throw new CustomException("草稿已有更新，请重新打开");
        validate(draft, owner);
        if (upcoming && !draft.getClaimStart().isAfter(LocalDateTime.now())) {
            throw new CustomException("已发布的未开始活动，修改后的领取开始时间仍须在未来");
        }
        List<Object> fields = fields(draft);
        fields.add(id);
        must(jdbc.update("UPDATE coupon_campaign SET name=?,description=?,method=?,value=?,min_cents=?,cap_cents=?," +
            "total_count=?,per_user=?,claim_start=?,claim_end=?,valid_days=?,use_until=?,audience=?,stackable=?,version=version+1 WHERE id=?",
            fields.toArray()));
        jdbc.update("DELETE FROM coupon_scope WHERE campaign_id=?", id);
        saveScopes(id, draft.getScopes());
        log(id, "edit", "");
        return store.one(id, false);
    }

    public Campaign change(long id, Action input) {
        Long merchant = owner();
        Campaign c = visible(id, true);
        boolean mine = Objects.equals(merchant, c.getMerchantId());
        String action = input.getAction();
        String reason = input.getReason() == null ? "" : input.getReason().trim();
        if (action == null || reason.length() > 300) throw new CustomException("操作参数无效");
        String state = c.getState();
        String next;
        if (!mine && merchant == null && "pause".equals(action) && "paused".equals(state) && !c.isModeratorHold()) {
            if (reason.isEmpty()) throw new CustomException("请填写监管处理原因");
            must(jdbc.update("UPDATE coupon_campaign SET moderator_hold=TRUE,version=version+1 WHERE id=?", id));
            log(id, action, reason);
            return store.one(id, false);
        }
        if (sameAction(c, action, mine, merchant)) return c;
        switch (action) {
            case "publish":
                if (!mine || !"draft".equals(state)) throw new CustomException("仅能发布自己的草稿");
                if (!c.getClaimEnd().isAfter(LocalDateTime.now())) throw new CustomException("领取结束时间已过");
                next = "published"; break;
            case "pause":
                if (!"published".equals(state)) throw new CustomException("只有已发布活动可暂停");
                next = "paused"; break;
            case "resume":
                if (!"paused".equals(state) || (merchant != null && c.isModeratorHold()) ||
                        !c.getClaimEnd().isAfter(LocalDateTime.now())) throw new CustomException("当前活动不能恢复发放");
                next = "published"; break;
            case "offline":
            case "void":
                if (merchant != null || reason.isEmpty() || "void".equals(state) || "draft".equals(state)) {
                    throw new CustomException("管理员需为下架或作废填写处理原因");
                }
                next = action; break;
            default: throw new CustomException("操作无效");
        }
        if (!mine && merchant == null && !"resume".equals(action) && reason.isEmpty()) {
            throw new CustomException("请填写监管处理原因");
        }
        boolean hold = "paused".equals(next) && (!mine || c.isModeratorHold());
        must(jdbc.update("UPDATE coupon_campaign SET state=?,moderator_hold=?,published_at=CASE WHEN ?='publish' THEN NOW()" +
            " ELSE published_at END,version=version+1 WHERE id=?", next, hold, action, id));
        log(id, action, reason);
        return store.one(id, false);
    }

    private static boolean sameAction(Campaign campaign, String action, boolean mine, Long merchant) {
        String state = campaign.getState();
        if ("publish".equals(action)) return mine && "published".equals(state);
        if ("resume".equals(action)) return "published".equals(state);
        if ("pause".equals(action)) return "paused".equals(state) && (mine || campaign.isModeratorHold());
        return merchant == null && ("offline".equals(action) || "void".equals(action)) && action.equals(state);
    }

    public Page<Map<String, Object>> history(long id, String kind, int page, int size) {
        visible(id, false);
        int offset = offset(page, size);
        String sql;
        switch (kind) {
            case "issued":
                sql = "SELECT t.id,t.user_id,u.name,t.source,DATE_FORMAT(t.acquired_at,'%Y-%m-%d %H:%i:%s') AS acquired_at,DATE_FORMAT(t.expires_at,'%Y-%m-%d %H:%i:%s') AS expires_at,t.order_id," +
                    " CASE WHEN t.state='available' AND c.state='void' THEN 'void'" +
                    " WHEN t.state='available' AND t.expires_at<=NOW() THEN 'expired' ELSE t.state END AS state" +
                    " FROM coupon_ticket t JOIN coupon_campaign c ON c.id=t.campaign_id LEFT JOIN `user` u ON u.id=t.user_id" +
                    " WHERE t.campaign_id=? ORDER BY t.id DESC";
                break;
            case "used":
                sql = "SELECT r.order_id,o.number,r.user_id,u.name,r.discount_cents,r.state,DATE_FORMAT(r.used_at,'%Y-%m-%d %H:%i:%s') AS used_at,DATE_FORMAT(r.released_at,'%Y-%m-%d %H:%i:%s') AS released_at" +
                    " FROM coupon_redemption r JOIN orders o ON o.id=r.order_id LEFT JOIN `user` u ON u.id=r.user_id" +
                    " WHERE r.campaign_id=? AND r.used_at IS NOT NULL ORDER BY r.used_at DESC,r.order_id DESC";
                break;
            case "log":
                sql = "SELECT l.id,l.actor_role,e.name,l.action,l.reason,DATE_FORMAT(l.created_at,'%Y-%m-%d %H:%i:%s') AS created_at FROM coupon_operation l" +
                    " LEFT JOIN employee e ON e.id=l.employee_id WHERE l.campaign_id=? ORDER BY l.id DESC";
                break;
            default: throw new CustomException("记录类型无效");
        }
        return page(jdbc.queryForList(sql + " LIMIT ? OFFSET ?", id, size + 1, offset), page, size);
    }

    public List<Map<String, Object>> catalog(String kind, String q, Long merchant, Long canteen) {
        Long mine = owner();
        String match = pattern(q);
        if (mine != null) merchant = mine;
        switch (kind) {
            case "canteen":
                return jdbc.queryForList("SELECT id,name FROM canteen WHERE name LIKE ? ESCAPE '!' ORDER BY id LIMIT 50", match);
            case "merchant":
                return jdbc.queryForList("SELECT id,name,canteen_id FROM merchant WHERE (? IS NULL OR id=?)" +
                    " AND (? IS NULL OR canteen_id=?) AND name LIKE ? ESCAPE '!' ORDER BY id LIMIT 50", mine, mine, canteen, canteen, match);
            case "dish":
            case "setmeal":
                String related = "dish".equals(kind) ? " FROM dish x LEFT JOIN merchant m ON m.id=x.merchant_id" :
                    " FROM setmeal x JOIN (SELECT s.setmeal_id,MIN(d.merchant_id) AS merchant_id FROM setmeal_dish s" +
                    " JOIN dish d ON d.id=s.dish_id GROUP BY s.setmeal_id HAVING COUNT(DISTINCT d.merchant_id)=1) scope ON scope.setmeal_id=x.id" +
                    " JOIN merchant m ON m.id=scope.merchant_id";
                return jdbc.queryForList("SELECT x.id,x.name,m.name AS merchant_name" + related +
                    " WHERE (? IS NULL OR m.id=?) AND (? IS NULL OR m.canteen_id=?) AND x.name LIKE ? ESCAPE '!'" +
                    " AND COALESCE(x.is_deleted,0)=0 ORDER BY x.id LIMIT 50", merchant, merchant, canteen, canteen, match);
            case "student":
                if (mine != null) throw new CustomException("商家不能查看学生列表");
                if (keyword(q).isEmpty()) return Collections.emptyList();
                return jdbc.queryForList("SELECT id,name,RIGHT(phone,4) AS suffix FROM `user` WHERE status=1 AND user_type=1" +
                    " AND (name LIKE ? ESCAPE '!' OR phone LIKE ? ESCAPE '!') ORDER BY id DESC LIMIT 30", match, match);
            default: throw new CustomException("目录类型无效");
        }
    }

    private void validate(Draft d, Long merchant) {
        d.setName(required(d.getName(), 60, "活动名称"));
        d.setDescription(required(d.getDescription(), 500, "使用说明"));
        if (!Arrays.asList("fixed", "threshold", "rate").contains(d.getMethod())) throw new CustomException("请选择优惠方式");
        range(d.getValue(), 1, "rate".equals(d.getMethod()) ? 99 : 99999999, "优惠值");
        range(d.getMinCents(), "threshold".equals(d.getMethod()) ? 1 : 0, 99999999, "使用门槛");
        if ("fixed".equals(d.getMethod()) && d.getMinCents() != 0) throw new CustomException("无门槛券的消费门槛应为 0");
        if (d.getCapCents() != null) range(d.getCapCents(), 1, 99999999, "最高优惠额");
        range(d.getTotalCount(), 1, 1000000, "发放数量");
        range(d.getPerUser(), 1, Math.min(d.getTotalCount(), 20), "每人限领");
        range(d.getValidDays(), 1, 365, "有效天数");
        if (d.getClaimStart() == null || d.getClaimEnd() == null || !d.getClaimEnd().isAfter(d.getClaimStart()) ||
            (d.getUseUntil() != null && d.getUseUntil().isBefore(d.getClaimEnd()))) {
            throw new CustomException("领取结束须晚于开始，最晚用券时间不能早于领取结束");
        }
        if (d.getStackable() == null || !Arrays.asList("all","new","targeted").contains(d.getAudience())) {
            throw new CustomException("请选择适用人群和叠加规则");
        }
        Map<String, List<Long>> scopes = d.getScopes() == null ? Collections.emptyMap() : d.getScopes();
        d.setScopes(scopes);
        for (Map.Entry<String, List<Long>> entry : scopes.entrySet()) {
            String kind = entry.getKey();
            List<Long> ids = entry.getValue();
            if (!Arrays.asList("merchant","canteen","dish","setmeal","student").contains(kind) || ids == null ||
                ids.size() > 50 || ids.contains(null) || new HashSet<>(ids).size() != ids.size()) throw new CustomException("适用范围无效");
            if (merchant != null && !Arrays.asList("dish", "setmeal").contains(kind) && !ids.isEmpty()) {
                throw new CustomException("商家券只能限制本店餐品，人群可选择全部或新用户");
            }
            for (Long id : ids) validateTarget(kind, id, merchant);
        }
        boolean hasStudents = !scopes.getOrDefault("student", Collections.emptyList()).isEmpty();
        if (hasStudents != "targeted".equals(d.getAudience()) || (hasStudents && merchant != null)) {
            throw new CustomException("仅平台指定学生群体活动可填写学生名单");
        }
    }

    private void validateTarget(String kind, Long id, Long merchant) {
        if ("student".equals(kind)) {
            if (jdbc.queryForList("SELECT id FROM `user` WHERE id=? AND status=1 AND user_type=1", Long.class, id).isEmpty())
                throw new CustomException("指定学生不存在或已禁用");
        } else if (merchant != null && "dish".equals(kind)) {
            if (jdbc.queryForList("SELECT id FROM dish WHERE id=? AND merchant_id=? AND COALESCE(is_deleted,0)=0", Long.class, id, merchant).isEmpty())
                throw new CustomException("只能选择本店菜品");
        } else if (merchant != null && "setmeal".equals(kind)) {
            if (jdbc.queryForList("SELECT sm.id FROM setmeal sm JOIN setmeal_dish s ON s.setmeal_id=sm.id" +
                " JOIN dish d ON d.id=s.dish_id WHERE sm.id=? AND COALESCE(sm.is_deleted,0)=0 GROUP BY sm.id" +
                " HAVING COUNT(*)=SUM(CASE WHEN d.merchant_id=? THEN 1 ELSE 0 END)", Long.class, id, merchant).isEmpty())
                throw new CustomException("只能选择本店套餐");
        } else if (store.catalogName(kind, id) == null) {
            throw new CustomException("适用范围中的食堂、窗口或餐品不存在");
        }
    }

    private static List<Object> fields(Draft d) {
        return new ArrayList<>(Arrays.asList(d.getName(),d.getDescription(),d.getMethod(),d.getValue(),d.getMinCents(),d.getCapCents(),
            d.getTotalCount(),d.getPerUser(),Timestamp.valueOf(d.getClaimStart()),Timestamp.valueOf(d.getClaimEnd()),d.getValidDays(),
            d.getUseUntil() == null ? null : Timestamp.valueOf(d.getUseUntil()),d.getAudience(),d.getStackable()));
    }

    private void saveScopes(long id, Map<String, List<Long>> scopes) {
        scopes.forEach((kind, targets) -> targets.forEach(target ->
            jdbc.update("INSERT INTO coupon_scope (campaign_id,kind,target_id) VALUES (?,?,?)", id, kind, target)));
    }

    void log(long id, String action, String reason) {
        jdbc.update("INSERT INTO coupon_operation (campaign_id,employee_id,actor_role,action,reason) VALUES (?,?,?,?,?)",
            id, BaseContext.getThreadLocal(), BaseContext.getRole(), action, reason);
    }

    static String required(String value, int max, String label) {
        if (value == null || value.trim().isEmpty() || value.trim().length() > max) {
            throw new CustomException(label + "须填写，且不得超过 " + max + " 字");
        }
        return value.trim();
    }

    private static void range(Integer value, int min, int max, String label) {
        if (value == null || value < min || value > max) throw new CustomException(label + "超出允许范围");
    }
}
