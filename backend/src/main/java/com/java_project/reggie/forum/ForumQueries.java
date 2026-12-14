package com.java_project.reggie.forum;

import com.java_project.reggie.entity.Announcement;
import com.java_project.reggie.service.AnnouncementService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.java_project.reggie.forum.ForumModels.*;

@Repository
class ForumQueries {
    private static final String LIKE_COUNT = "(SELECT COUNT(*) FROM forum_like x WHERE x.post_id = p.id)";
    private static final String COMMENT_COUNT = "(SELECT COUNT(*) FROM forum_comment x WHERE x.post_id = p.id)";
    private static final String BOOKMARK_COUNT = "(SELECT COUNT(*) FROM forum_bookmark x WHERE x.post_id = p.id)";
    private static final String POST_FROM = " FROM forum_post p LEFT JOIN merchant shop ON shop.id=p.merchant_id" + authorJoins("p.author_kind", "p.author_id", "a");
    private static final String COMMENT_FROM =
        " FROM forum_comment c JOIN forum_post p ON p.id = c.post_id" +
        " LEFT JOIN forum_comment parent ON parent.id = c.parent_id AND parent.post_id = c.post_id" +
        authorJoins("c.author_kind", "c.author_id", "a") +
        authorJoins("parent.author_kind", "parent.author_id", "b");
    private static final String COMMENT_FIELDS =
        "SELECT c.id, c.post_id, c.author_kind, c.author_id, c.author_role, c.parent_id, c.content, c.created_at," +
        " p.title AS post_title, " + authorName("a") + " AS author_name, au.avatar AS author_avatar," +
        " CASE WHEN parent.id IS NULL THEN NULL ELSE " + authorName("b") + " END AS reply_to";

    private final JdbcTemplate jdbc;
    private final AnnouncementService announcements;

    ForumQueries(JdbcTemplate jdbc, AnnouncementService announcements) {
        this.jdbc = jdbc;
        this.announcements = announcements;
    }

    Page<Post> posts(ForumActor viewer, String category, String scope, String order, String keyword,
                     String flag, String role, int number, int size) {
        StringBuilder filter = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        args.add(viewer.getKind());
        args.add(viewer.getId());
        args.add(viewer.getKind());
        args.add(viewer.getId());
        if (!category.isEmpty()) {
            filter.append(" AND p.category = ?");
            args.add(category);
        }
        if ("mine".equals(scope)) {
            filter.append(" AND p.author_kind = ? AND p.author_id = ?");
            args.add(viewer.getKind());
            args.add(viewer.getId());
        }
        if ("liked".equals(scope) || "bookmarked".equals(scope)) {
            String table = "liked".equals(scope) ? "forum_like" : "forum_bookmark";
            filter.append(" AND ").append(hasReaction(table));
            args.add(viewer.getKind());
            args.add(viewer.getId());
        }
        if (!role.isEmpty()) {
            filter.append(" AND p.author_role = ?");
            args.add(role);
        }
        if ("pinned".equals(flag)) {
            filter.append(" AND p.pinned = TRUE");
        }
        if ("featured".equals(flag)) {
            filter.append(" AND p.featured = TRUE");
        }
        if (!keyword.isEmpty()) {
            filter.append(" AND (shop.name LIKE ? ESCAPE '!' OR p.title LIKE ? ESCAPE '!' OR p.content LIKE ? ESCAPE '!' OR ")
                .append(authorName("a")).append(" LIKE ? ESCAPE '!')");
            String pattern = literalPattern(keyword);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        String orderBy = " ORDER BY p.pinned DESC, p.created_at DESC, p.id DESC";
        if ("hot".equals(order)) {
            orderBy = " ORDER BY p.pinned DESC, (like_count + 2 * comment_count + bookmark_count) DESC," +
                " p.created_at DESC, p.id DESC";
        }
        paginate(args, number, size);
        List<Post> rows = jdbc.query(postFields(false) + POST_FROM + filter + orderBy + " LIMIT ? OFFSET ?",
            postMapper(viewer, false), args.toArray());
        return page(rows, number, size);
    }

    Post post(long id, ForumActor viewer) {
        List<Post> rows = jdbc.query(postFields(true) + POST_FROM + " WHERE p.id = ?",
            postMapper(viewer, true), viewer.getKind(), viewer.getId(), viewer.getKind(), viewer.getId(), id);
        if (rows.isEmpty()) {
            throw ForumException.missing("帖子已删除或不存在");
        }
        Post post = rows.get(0);
        post.setImages(jdbc.queryForList(
            "SELECT id FROM forum_image WHERE post_id = ? ORDER BY display_order", String.class, id));
        return post;
    }

    Page<Comment> comments(ForumActor viewer, Long postId, String keyword, int number, int size) {
        List<Object> args = new ArrayList<>();
        StringBuilder filter = new StringBuilder(" WHERE 1=1");
        if (postId != null) {
            filter.append(" AND c.post_id = ?");
            args.add(postId);
        }
        if (!keyword.isEmpty()) {
            filter.append(" AND (c.content LIKE ? ESCAPE '!' OR p.title LIKE ? ESCAPE '!' OR ")
                .append(authorName("a")).append(" LIKE ? ESCAPE '!')");
            String pattern = literalPattern(keyword);
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        paginate(args, number, size);
        List<Comment> rows = jdbc.query(COMMENT_FIELDS + COMMENT_FROM + filter +
            " ORDER BY c.id DESC LIMIT ? OFFSET ?", commentMapper(viewer), args.toArray());
        return page(rows, number, size);
    }

    Comment comment(long id, ForumActor viewer) {
        List<Comment> rows = jdbc.query(COMMENT_FIELDS + COMMENT_FROM + " WHERE c.id = ?", commentMapper(viewer), id);
        if (rows.isEmpty()) {
            throw ForumException.missing("评论已删除或不存在");
        }
        return rows.get(0);
    }

    Reaction reaction(long postId, ForumActor viewer) {
        return jdbc.queryForObject("SELECT " + LIKE_COUNT + " AS like_count, " + BOOKMARK_COUNT +
            " AS bookmark_count," + hasReaction("forum_like") + " AS liked, " +
            hasReaction("forum_bookmark") + " AS bookmarked FROM forum_post p WHERE p.id = ?",
            (row, n) -> new Reaction(row.getBoolean("liked"), row.getBoolean("bookmarked"),
                row.getLong("like_count"), row.getLong("bookmark_count")),
            viewer.getKind(), viewer.getId(), viewer.getKind(), viewer.getId(), postId);
    }

    Map<String, Object> stats(boolean admin) {
        String sql = "SELECT (SELECT COUNT(*) FROM forum_post) AS posts," +
            " (SELECT COUNT(*) FROM forum_comment) AS comments," +
            " ((SELECT COUNT(*) FROM forum_like) + (SELECT COUNT(*) FROM forum_bookmark)) AS reactions";
        if (admin) {
            sql += ", (SELECT COUNT(*) FROM forum_report WHERE status = 'pending') AS pendingReports," +
                " (SELECT COUNT(*) FROM forum_mute WHERE active = TRUE) AS mutedAccounts";
        }
        return jdbc.queryForMap(sql);
    }

    Map<String, Object> overview(ForumActor viewer) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stats", stats(viewer.isAdmin()));
        result.put("muted", Boolean.TRUE.equals(jdbc.query(
            "SELECT active FROM forum_mute WHERE actor_kind = ? AND actor_id = ?",
            row -> row.next() && row.getBoolean(1), viewer.getKind(), viewer.getId())));
        result.put("topics", jdbc.queryForList(
            "SELECT category, COUNT(*) AS posts FROM forum_post" +
            " WHERE created_at >= CURRENT_DATE - INTERVAL 6 DAY GROUP BY category ORDER BY posts DESC, category LIMIT 4"));
        result.put("popular", jdbc.queryForList("SELECT p.id, p.title, " + LIKE_COUNT + " AS likes, " +
            COMMENT_COUNT + " AS comments FROM forum_post p" +
            " ORDER BY (likes + 2 * comments + " + BOOKMARK_COUNT + ") DESC, p.id DESC LIMIT 4"));
        result.put("announcements", announcements.getActiveAnnouncements().stream().limit(2)
            .map(ForumQueries::announcementSummary).collect(Collectors.toList()));
        return result;
    }

    Page<Report> reports(String status, int number, int size) {
        List<Object> args = new ArrayList<>();
        String filter = "";
        if (!status.isEmpty()) {
            filter = " WHERE r.status = ?";
            args.add(status);
        }
        paginate(args, number, size);
        List<Report> rows = jdbc.query("SELECT r.*, " + authorName("a") + " AS author_name," +
            " au.avatar AS author_avatar, " + authorName("b") + " AS reporter_name FROM forum_report r" +
            authorJoins("r.author_kind", "r.author_id", "a") + authorJoins("r.reporter_kind", "r.reporter_id", "b") +
            filter + " ORDER BY r.id DESC LIMIT ? OFFSET ?", (row, n) -> new Report(row.getLong("id"),
                row.getLong("post_id"), row.getString("target_kind"), row.getLong("target_id"), author(row),
                row.getString("reporter_name"), row.getString("reason"), row.getString("excerpt"),
                row.getString("status"), time(row, "created_at"), time(row, "handled_at")), args.toArray());
        return page(rows, number, size);
    }

    Page<Mute> mutes(String keyword, int number, int size) {
        List<Object> args = new ArrayList<>();
        String filter = " WHERE m.active = TRUE";
        if (!keyword.isEmpty()) {
            filter += " AND " + authorName("a") + " LIKE ? ESCAPE '!'";
            args.add(literalPattern(keyword));
        }
        paginate(args, number, size);
        List<Mute> rows = jdbc.query("SELECT m.actor_kind AS author_kind, m.actor_id AS author_id," +
            " CASE WHEN m.actor_kind = 'user' THEN 'student' ELSE 'merchant' END AS author_role," +
            authorName("a") + " AS author_name, au.avatar AS author_avatar, m.reason, m.active, m.updated_at" +
            " FROM forum_mute m" + authorJoins("m.actor_kind", "m.actor_id", "a") + filter +
            " ORDER BY m.updated_at DESC, m.actor_kind, m.actor_id LIMIT ? OFFSET ?",
            (row, n) -> new Mute(author(row), row.getString("reason"), row.getBoolean("active"),
                time(row, "updated_at")), args.toArray());
        return page(rows, number, size);
    }

    private static String postFields(boolean detail) {
        String body = detail ? "p.content" : "LEFT(p.content, 240) AS content";
        return "SELECT p.id, p.author_kind, p.author_id, p.author_role, p.merchant_id, p.order_id, shop.name AS shop_name, p.category, p.title, " + body +
            ", p.pinned, p.featured, p.revision, p.created_at, p.updated_at, " + authorName("a") +
            " AS author_name, au.avatar AS author_avatar, " + LIKE_COUNT + " AS like_count, " +
            COMMENT_COUNT + " AS comment_count, " + BOOKMARK_COUNT + " AS bookmark_count, " +
            hasReaction("forum_like") + " AS liked, " + hasReaction("forum_bookmark") + " AS bookmarked" +
            (detail ? "" : ", (SELECT i.id FROM forum_image i WHERE i.post_id = p.id ORDER BY i.display_order LIMIT 1) AS cover");
    }

    private static RowMapper<Post> postMapper(ForumActor viewer, boolean detail) {
        return (row, n) -> {
            Post post = new Post();
            post.setId(row.getLong("id"));
            post.setAuthor(author(row));
            post.setCategory(row.getString("category"));
            post.setMerchantName(row.getString("shop_name"));
            post.setMerchantId(row.getObject("merchant_id", Long.class));
            post.setOrderLinked(row.getObject("order_id") != null);
            if (viewer.isAdmin() || viewer.owns(post.getAuthor().getKind(), post.getAuthor().getId()))
                post.setOrderId(row.getObject("order_id", Long.class));
            post.setTitle(row.getString("title"));
            post.setContent(row.getString("content"));
            post.setPinned(row.getBoolean("pinned"));
            post.setFeatured(row.getBoolean("featured"));
            post.setRevision(row.getInt("revision"));
            post.setCreatedAt(time(row, "created_at"));
            post.setUpdatedAt(time(row, "updated_at"));
            post.setLikeCount(row.getLong("like_count"));
            post.setCommentCount(row.getLong("comment_count"));
            post.setBookmarkCount(row.getLong("bookmark_count"));
            post.setLiked(row.getBoolean("liked"));
            post.setBookmarked(row.getBoolean("bookmarked"));
            post.setMine(viewer.owns(post.getAuthor().getKind(), post.getAuthor().getId()));
            if (!detail && row.getString("cover") != null) {
                post.setImages(java.util.Collections.singletonList(row.getString("cover")));
            }
            return post;
        };
    }

    private static RowMapper<Comment> commentMapper(ForumActor viewer) {
        return (row, n) -> {
            Author writer = author(row);
            long parentId = row.getLong("parent_id");
            boolean noParent = row.wasNull();
            return new Comment(row.getLong("id"), row.getLong("post_id"), row.getString("post_title"), writer,
                noParent ? null : parentId, row.getString("reply_to"), row.getString("content"),
                time(row, "created_at"), viewer.owns(writer.getKind(), writer.getId()));
        };
    }

    private static Author author(ResultSet row) throws SQLException {
        String role = row.getString("author_role");
        String name = row.getString("author_name");
        String avatar = row.getString("author_avatar");
        if (avatar != null && !avatar.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,150}\\.(?i:jpg|jpeg|png|gif|webp)")) {
            avatar = null;
        }
        return new Author(row.getLong("author_id"), row.getString("author_kind"), role,
            name == null ? ("merchant".equals(role) ? "商家" : "同学") : name, avatar);
    }

    private static String authorJoins(String kind, String id, String alias) {
        return " LEFT JOIN `user` " + alias + "u ON " + kind + " = 'user' AND " + alias + "u.id = " + id +
            " LEFT JOIN employee " + alias + "e ON " + kind + " = 'employee' AND " + alias + "e.id = " + id +
            " LEFT JOIN merchant " + alias + "m ON " + alias + "m.id = " + alias + "e.merchant_id";
    }

    private static String authorName(String alias) {
        return "COALESCE(NULLIF(" + alias + "u.name, ''), NULLIF(" + alias + "m.name, ''), NULLIF(" + alias + "e.name, ''))";
    }

    private static String hasReaction(String table) {
        return "EXISTS (SELECT 1 FROM " + table + " x WHERE x.post_id = p.id AND x.actor_kind = ? AND x.actor_id = ?)";
    }

    private static void paginate(List<Object> args, int number, int size) {
        args.add(size + 1);
        args.add((number - 1) * size);
    }

    private static String literalPattern(String value) {
        return "%" + value.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static LocalDateTime time(ResultSet row, String column) throws SQLException {
        Timestamp time = row.getTimestamp(column);
        return time == null ? null : time.toLocalDateTime();
    }

    private static Map<String, Object> announcementSummary(Announcement announcement) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", announcement.getId());
        item.put("title", announcement.getTitle());
        item.put("content", announcement.getContent());
        return item;
    }
}
