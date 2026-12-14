package com.java_project.reggie.forum;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.java_project.reggie.forum.ForumException.*;
import static com.java_project.reggie.forum.ForumModels.*;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class ForumService {
    private final JdbcTemplate jdbc;
    private final ForumQueries queries;

    ForumService(JdbcTemplate jdbc, ForumQueries queries) {
        this.jdbc = jdbc;
        this.queries = queries;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.java_project.reggie.common.AuthHelper auth;

    public List<Map<String,Object>> shops() {
        ForumActor actor = ForumActor.current();
        actor.requireParticipant();
        if ("merchant".equals(actor.getRole()))
            return jdbc.queryForList("SELECT id,name FROM merchant WHERE id=?", auth.getCurrentMerchantId());
        return jdbc.queryForList("SELECT id,name FROM merchant WHERE status=1 OR id IN " +
                "(SELECT merchant_id FROM orders WHERE user_id=?) ORDER BY name,id",actor.getId());
    }

    public List<Map<String,Object>> orders(long merchantId) {
        ForumActor actor = ForumActor.current();
        actor.requireParticipant();
        boolean merchant = "merchant".equals(actor.getRole());
        if (merchant && !Objects.equals(merchantId,auth.getCurrentMerchantId())) throw forbidden("仅可选择本窗口订单");
        String sql = "SELECT id, RIGHT(number,6) AS suffix, DATE_FORMAT(order_time,'%m-%d %H:%i') AS placed," +
          " (SELECT name FROM order_detail d WHERE d.order_id=o.id ORDER BY d.id LIMIT 1) AS dish" +
          " FROM orders o WHERE merchant_id=? AND checkout_time IS NOT NULL" +
          (merchant ? "" : " AND user_id=?") + " ORDER BY order_time DESC,id DESC";
        return merchant ? jdbc.queryForList(sql, merchantId) : jdbc.queryForList(sql,merchantId,actor.getId());
    }

    private void checkTags(ForumActor actor, PostDraft draft) {
        boolean merchant = "merchant".equals(actor.getRole());
        Long shop = draft.getMerchantId();
        if (merchant && shop==null) {
            shop=auth.getCurrentMerchantId();
            draft.setMerchantId(shop);
        }
        if (shop==null) throw invalid("请选择关联窗口");
        if (merchant && !shop.equals(auth.getCurrentMerchantId())) throw forbidden("只能关联自己的窗口");
        if (optionalId("SELECT id FROM merchant WHERE id=?",shop)==null) throw invalid("关联窗口不存在");
        if (draft.getOrderId()!=null) {
            String query="SELECT id FROM orders WHERE id=? AND merchant_id=? AND checkout_time IS NOT NULL";
            Long id=merchant ? optionalId(query,draft.getOrderId(),shop)
                : optionalId(query+" AND user_id=?",draft.getOrderId(),shop,actor.getId());
            if(id==null) throw forbidden("订单不属于当前账号或所选窗口");
        }
    }

    public Post create(PostDraft draft, List<ForumPhoto> photos) {
        ForumActor actor = ForumActor.current();
        lockPostingAccount(actor);
        String key = requestKey(draft.getRequestKey());
        Long existing = optionalId("SELECT id FROM forum_post WHERE author_kind = ? AND author_id = ? AND request_key = ?",
            actor.getKind(), actor.getId(), key);
        if (existing != null) {
            return queries.post(existing, actor);
        }

        String category = validateCategory(draft.getCategory(), actor);
        String title = required(draft.getTitle(), 80, "标题");
        String content = required(draft.getContent(), 4000, "正文");
        validateImages(draft.getRetainedImages(), Collections.emptyList(), photos.size());
        checkTags(actor,draft);
        long id = insert("INSERT INTO forum_post (author_kind, author_id, author_role, request_key, category, title, content, merchant_id, order_id)" +
            " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", actor.getKind(), actor.getId(), actor.getRole(), key, category, title, content, draft.getMerchantId(), draft.getOrderId());
        saveImages(id, Collections.emptyList(), Collections.emptyList(), photos);
        return queries.post(id, actor);
    }

    public Post edit(long id, PostDraft draft, List<ForumPhoto> photos) {
        ForumActor actor = ForumActor.current();
        lockPostingAccount(actor);
        Map<String, Object> row = lockPost(id);
        requireOwner(actor, row);
        if (!Objects.equals(draft.getRevision(), ((Number) row.get("revision")).intValue())) {
            throw conflict("帖子已更新，请重新打开后再编辑");
        }

        String category = validateCategory(draft.getCategory(), actor);
        String title = required(draft.getTitle(), 80, "标题");
        String content = required(draft.getContent(), 4000, "正文");
        List<String> existing = jdbc.queryForList("SELECT id FROM forum_image WHERE post_id = ?", String.class, id);
        List<String> retained = validateImages(draft.getRetainedImages(), existing, photos.size());
        checkTags(actor,draft);
        jdbc.update("UPDATE forum_post SET merchant_id=?, order_id=?, category = ?, title = ?, content = ?, revision = revision + 1," +
            " updated_at = CURRENT_TIMESTAMP WHERE id = ?", draft.getMerchantId(), draft.getOrderId(), category, title, content, id);
        saveImages(id, existing, retained, photos);
        return queries.post(id, actor);
    }

    public void deletePost(long id) {
        ForumActor actor = ForumActor.current();
        Map<String, Object> row = lockPost(id);
        requireOwnerOrModerator(actor, row);
        removePost(id, actor);
    }

    public Reaction setReaction(long postId, String kind, boolean enabled) {
        ForumActor actor = ForumActor.current();
        actor.requireParticipant();
        String table;
        switch (kind) {
            case "like": table = "forum_like"; break;
            case "bookmark": table = "forum_bookmark"; break;
            default: throw invalid("未知互动类型");
        }
        lockPost(postId);
        if (enabled) {
            jdbc.update("INSERT INTO " + table + " (post_id, actor_kind, actor_id) VALUES (?, ?, ?)" +
                " ON DUPLICATE KEY UPDATE post_id = post_id", postId, actor.getKind(), actor.getId());
        } else {
            jdbc.update("DELETE FROM " + table + " WHERE post_id = ? AND actor_kind = ? AND actor_id = ?",
                postId, actor.getKind(), actor.getId());
        }
        return queries.reaction(postId, actor);
    }

    public Comment addComment(long postId, CommentDraft draft) {
        ForumActor actor = ForumActor.current();
        lockPostingAccount(actor);
        lockPost(postId);
        String key = requestKey(draft.getRequestKey());
        Long existing = optionalId("SELECT id FROM forum_comment WHERE post_id = ? AND author_kind = ?" +
            " AND author_id = ? AND request_key = ?", postId, actor.getKind(), actor.getId(), key);
        if (existing != null) {
            return queries.comment(existing, actor);
        }
        Long parentId = draft.getParentId();
        if (parentId != null) {
            Map<String, Object> parent = row("SELECT post_id FROM forum_comment WHERE id = ?", parentId);
            if (parent == null || number(parent, "post_id") != postId) {
                throw invalid("被回复的评论已删除或不属于本帖");
            }
        }
        long id = insert("INSERT INTO forum_comment (post_id, author_kind, author_id, author_role, request_key," +
            " parent_id, content) VALUES (?, ?, ?, ?, ?, ?, ?)", postId, actor.getKind(), actor.getId(),
            actor.getRole(), key, parentId, required(draft.getContent(), 600, "评论"));
        return queries.comment(id, actor);
    }

    public void deleteComment(long postId, long commentId) {
        ForumActor actor = ForumActor.current();
        lockPost(postId);
        Map<String, Object> comment = requireComment(postId, commentId);
        requireOwnerOrModerator(actor, comment);
        removeComment(postId, commentId, actor);
    }

    public String report(ReportDraft draft) {
        ForumActor reporter = ForumActor.current();
        reporter.requireParticipant();
        String kind = draft.getTargetKind();
        Long id = draft.getTargetId();
        if (id == null || id < 1 || (!"post".equals(kind) && !"comment".equals(kind))) {
            throw invalid("请选择要举报的内容");
        }
        long postId = id;
        if ("comment".equals(kind)) {
            Map<String, Object> comment = row("SELECT post_id FROM forum_comment WHERE id = ?", id);
            if (comment == null) {
                throw missing("评论已删除或不存在");
            }
            postId = number(comment, "post_id");
        }
        Map<String, Object> post = lockPost(postId);
        Map<String, Object> target = "post".equals(kind) ? post : requireComment(postId, id);
        String authorKind = (String) target.get("author_kind");
        long authorId = number(target, "author_id");
        if (reporter.owns(authorKind, authorId)) {
            throw invalid("不能举报自己的内容");
        }
        String excerpt = (String) target.get("content");
        if ("post".equals(kind)) {
            excerpt = target.get("title") + "\n" + excerpt;
        }
        jdbc.update("INSERT INTO forum_report (post_id, target_kind, target_id, author_kind, author_id, author_role," +
            " reporter_kind, reporter_id, reason, excerpt) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)" +
            " ON DUPLICATE KEY UPDATE id = id", postId, kind, id, authorKind, authorId, target.get("author_role"),
            reporter.getKind(), reporter.getId(), required(draft.getReason(), 300, "举报原因"), truncate(excerpt, 360));
        return jdbc.queryForObject("SELECT status FROM forum_report WHERE target_kind = ? AND target_id = ?" +
            " AND reporter_kind = ? AND reporter_id = ?", String.class, kind, id, reporter.getKind(), reporter.getId());
    }

    public void setFlags(long postId, Flags flags) {
        ForumActor.moderator();
        if (flags.getPinned() == null && flags.getFeatured() == null) {
            throw invalid("请选择置顶或精华状态");
        }
        lockPost(postId);
        jdbc.update("UPDATE forum_post SET pinned = COALESCE(?, pinned), featured = COALESCE(?, featured) WHERE id = ?",
            flags.getPinned(), flags.getFeatured(), postId);
    }

    public void handleReport(long id, String action) {
        ForumActor moderator = ForumActor.moderator();
        if (!"dismiss".equals(action) && !"remove".equals(action)) {
            throw invalid("请选择有效的处理结果");
        }
        Map<String, Object> report = row("SELECT post_id FROM forum_report WHERE id = ?", id);
        if (report == null) {
            throw missing("举报不存在");
        }

        // Every operation takes the post lock first so deletion and report handling cannot race.
        long postId = number(report, "post_id");
        Map<String, Object> post = row("SELECT id FROM forum_post WHERE id = ? FOR UPDATE", postId);
        report = row("SELECT target_kind, target_id, status FROM forum_report WHERE id = ? FOR UPDATE", id);
        if (!"pending".equals(report.get("status"))) {
            throw conflict("这条举报已经处理，请刷新列表");
        }
        if ("dismiss".equals(action)) {
            closeReport(id, "dismissed", moderator.getId());
            return;
        }

        long targetId = number(report, "target_id");
        if (post == null) {
            closeReport(id, "unavailable", moderator.getId());
        } else if ("post".equals(report.get("target_kind"))) {
            removePost(postId, moderator);
        } else if (row("SELECT id FROM forum_comment WHERE post_id = ? AND id = ?", postId, targetId) != null) {
            removeComment(postId, targetId, moderator);
        } else {
            closeReport(id, "unavailable", moderator.getId());
        }
    }

    public void setMute(String kind, long id, MuteDraft draft) {
        ForumActor admin = ForumActor.moderator();
        if (!"user".equals(kind) && !"employee".equals(kind)) {
            throw invalid("未知账号类型");
        }
        if (draft.getActive() == null) {
            throw invalid("请选择禁言或解除禁言");
        }
        Long account = lockAccount(kind, id);
        if (!draft.getActive()) {
            jdbc.update("UPDATE forum_mute SET active = FALSE, moderator_id = ?, updated_at = CURRENT_TIMESTAMP" +
                " WHERE actor_kind = ? AND actor_id = ?", admin.getId(), kind, id);
            return;
        }

        if (account == null) {
            throw missing("该学生或商家账号不存在");
        }
        String reason = required(draft.getReason(), 300, "禁言原因");
        jdbc.update("INSERT INTO forum_mute (actor_kind, actor_id, reason, active, moderator_id) VALUES (?, ?, ?, TRUE, ?)" +
            " ON DUPLICATE KEY UPDATE reason = VALUES(reason), active = TRUE, moderator_id = VALUES(moderator_id)," +
            " updated_at = CURRENT_TIMESTAMP", kind, id, reason, admin.getId());
    }

    private void removePost(long postId, ForumActor actor) {
        jdbc.update("UPDATE forum_report SET status = ?, handled_by = ?, handled_at = CURRENT_TIMESTAMP" +
            " WHERE post_id = ? AND status = 'pending'", actor.isAdmin() ? "removed" : "unavailable",
            actor.isAdmin() ? actor.getId() : null, postId);
        jdbc.update("DELETE FROM forum_post WHERE id = ?", postId);
    }

    private void removeComment(long postId, long commentId, ForumActor actor) {
        jdbc.update("UPDATE forum_report SET status = ?, handled_by = ?, handled_at = CURRENT_TIMESTAMP" +
            " WHERE post_id = ? AND target_kind = 'comment' AND target_id = ? AND status = 'pending'",
            actor.isAdmin() ? "removed" : "unavailable", actor.isAdmin() ? actor.getId() : null, postId, commentId);
        jdbc.update("DELETE FROM forum_comment WHERE id = ?", commentId);
    }

    private void closeReport(long id, String status, long moderatorId) {
        jdbc.update("UPDATE forum_report SET status = ?, handled_by = ?, handled_at = CURRENT_TIMESTAMP WHERE id = ?",
            status, moderatorId, id);
    }

    private Map<String, Object> lockPost(long id) {
        Map<String, Object> post = row("SELECT id, author_kind, author_id, author_role, revision, title, content" +
            " FROM forum_post WHERE id = ? FOR UPDATE", id);
        if (post == null) {
            throw missing("帖子已删除或不存在");
        }
        return post;
    }

    private Map<String, Object> requireComment(long postId, long commentId) {
        Map<String, Object> comment = row("SELECT author_kind, author_id, author_role, content FROM forum_comment" +
            " WHERE post_id = ? AND id = ?", postId, commentId);
        if (comment == null) {
            throw missing("评论已删除或不存在");
        }
        return comment;
    }

    private void lockPostingAccount(ForumActor actor) {
        actor.requireParticipant();
        // Use the existing account row as a lock even before this account has ever been muted.
        if (lockAccount(actor.getKind(), actor.getId()) == null) {
            throw forbidden("账号已变更，请重新登录");
        }
        Boolean muted = jdbc.query("SELECT active FROM forum_mute WHERE actor_kind = ? AND actor_id = ?",
            row -> row.next() && row.getBoolean(1), actor.getKind(), actor.getId());
        if (Boolean.TRUE.equals(muted)) {
            throw forbidden("当前账号已被论坛禁言，暂时不能发帖、编辑或评论");
        }
    }

    private Long lockAccount(String kind, long id) {
        String sql = "user".equals(kind) ? "SELECT id FROM `user` WHERE id = ? AND status = 1 FOR UPDATE" :
            "SELECT id FROM employee WHERE id = ? AND role = 'merchant' AND status = 1 FOR UPDATE";
        return optionalId(sql, id);
    }

    private static void requireOwner(ForumActor actor, Map<String, Object> target) {
        if (!actor.owns((String) target.get("author_kind"), number(target, "author_id"))) {
            throw forbidden("只能操作自己的内容");
        }
    }

    private static void requireOwnerOrModerator(ForumActor actor, Map<String, Object> target) {
        if (!actor.isAdmin()) {
            requireOwner(actor, target);
        }
    }

    private static String validateCategory(String category, ForumActor actor) {
        if (!ForumController.CATEGORIES.contains(category)) {
            throw invalid("请选择有效的帖子分类");
        }
        if ("merchant".equals(category) && !"merchant".equals(actor.getRole())) {
            throw forbidden("只有商家可以发布商家动态");
        }
        return category;
    }

    private static List<String> validateImages(List<String> retained, List<String> existing, int uploads) {
        if (retained == null) {
            retained = Collections.emptyList();
        }
        if (retained.size() + uploads > ForumPhoto.MAX_FILES) {
            throw invalid("每篇帖子最多 3 张图片");
        }
        List<String> verified = new ArrayList<>();
        for (String id : retained) {
            if (!existing.contains(id) || verified.contains(id)) {
                throw invalid("图片不属于当前帖子");
            }
            verified.add(id);
        }
        return verified;
    }

    private void saveImages(long postId, List<String> existing, List<String> retained, List<ForumPhoto> photos) {
        for (String id : existing) {
            if (!retained.contains(id)) {
                jdbc.update("DELETE FROM forum_image WHERE post_id = ? AND id = ?", postId, id);
            }
        }
        int order = 0;
        for (String id : retained) {
            jdbc.update("UPDATE forum_image SET display_order = ? WHERE post_id = ? AND id = ?", order++, postId, id);
        }
        for (ForumPhoto photo : photos) {
            jdbc.update("INSERT INTO forum_image (id, post_id, display_order, media_type, image_data) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID().toString(), postId, order++, photo.getMediaType(), photo.getBytes());
        }
    }

    static String required(String value, int max, String label) {
        String clean = value == null ? "" : value.trim();
        if (clean.isEmpty() || clean.codePointCount(0, clean.length()) > max ||
            clean.codePoints().anyMatch(ch -> Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t')) {
            throw invalid(label + "须包含 1 至 " + max + " 个有效字符");
        }
        return clean;
    }

    private static String requestKey(String value) {
        if (value == null || !value.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw invalid("提交编号无效，请刷新后重试");
        }
        return value;
    }

    private static String truncate(String value, int max) {
        return value.substring(0, value.offsetByCodePoints(0, Math.min(max, value.codePointCount(0, value.length()))));
    }

    private long insert(String sql, Object... args) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < args.length; index++) {
                statement.setObject(index + 1, args[index]);
            }
            return statement;
        }, keys);
        return Objects.requireNonNull(keys.getKey()).longValue();
    }

    private Map<String, Object> row(String sql, Object... args) {
        return jdbc.query(sql, row -> row.next() ?
            new org.springframework.jdbc.core.ColumnMapRowMapper().mapRow(row, 0) : null, args);
    }

    private Long optionalId(String sql, Object... args) {
        return jdbc.query(sql, row -> row.next() ? row.getLong(1) : null, args);
    }

    private static long number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }
}
