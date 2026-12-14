package com.java_project.reggie.forum;

import com.java_project.reggie.common.R;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static com.java_project.reggie.forum.ForumException.invalid;
import static com.java_project.reggie.forum.ForumException.missing;
import static com.java_project.reggie.forum.ForumModels.*;

@RestController
@RequestMapping("/forum")
public class ForumController {
    static final List<String> CATEGORIES = Collections.unmodifiableList(
        Arrays.asList("recommendation", "discussion", "feedback", "merchant"));

    private final ForumService service;
    private final ForumQueries queries;
    private final JdbcTemplate jdbc;

    ForumController(ForumService service, ForumQueries queries, JdbcTemplate jdbc) {
        this.service = service;
        this.queries = queries;
        this.jdbc = jdbc;
    }

    @GetMapping("/shops")
    public R<List<Map<String,Object>>> shops() { return R.success(service.shops()); }

    @GetMapping("/shops/{id}/orders")
    public R<List<Map<String,Object>>> orders(@PathVariable long id) { return R.success(service.orders(id)); }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview() {
        return R.success(queries.overview(ForumActor.current()));
    }

    @GetMapping("/posts")
    public R<Page<Post>> posts(@RequestParam(defaultValue = "") String category,
                               @RequestParam(defaultValue = "all") String scope,
                               @RequestParam(defaultValue = "new") String sort,
                               @RequestParam(defaultValue = "") String q,
                               @RequestParam(defaultValue = "") String flag,
                               @RequestParam(defaultValue = "") String role,
                               @RequestParam(defaultValue = "1") int page,
                               @RequestParam(defaultValue = "12") int size) {
        ForumActor actor = ForumActor.current();
        if (!category.isEmpty() && !CATEGORIES.contains(category)) throw invalid("未知帖子分类");
        if (!flag.isEmpty() || !role.isEmpty()) ForumActor.moderator();
        choice(scope, "all", "mine", "liked", "bookmarked");
        choice(sort, "new", "hot");
        choice(flag, "", "pinned", "featured");
        choice(role, "", "student", "merchant");
        checkPage(page, size);
        return R.success(queries.posts(actor, category, scope, sort, search(q), flag, role, page, size));
    }

    @GetMapping("/posts/{id}")
    public R<Post> post(@PathVariable long id) {
        return R.success(queries.post(id, ForumActor.current()));
    }

    @PostMapping(value = "/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Post> create(@RequestPart("draft") PostDraft draft,
                          @RequestPart(value = "images", required = false) List<MultipartFile> uploads) {
        ForumActor.current().requireParticipant();
        return R.success(service.create(draft, photos(uploads)));
    }

    @PutMapping(value = "/posts/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<Post> edit(@PathVariable long id, @RequestPart("draft") PostDraft draft,
                        @RequestPart(value = "images", required = false) List<MultipartFile> uploads) {
        ForumActor.current().requireParticipant();
        return R.success(service.edit(id, draft, photos(uploads)));
    }

    @DeleteMapping("/posts/{id}")
    public R<Void> deletePost(@PathVariable long id) {
        service.deletePost(id);
        return R.success(null);
    }

    @PutMapping("/posts/{id}/reactions/{kind}")
    public R<Reaction> setReaction(@PathVariable long id, @PathVariable String kind, @RequestParam boolean enabled) {
        return R.success(service.setReaction(id, kind, enabled));
    }

    @GetMapping("/posts/{id}/comments")
    public R<Page<Comment>> comments(@PathVariable long id, @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "15") int size) {
        ForumActor viewer = ForumActor.current();
        if (jdbc.queryForObject("SELECT COUNT(*) FROM forum_post WHERE id = ?", Integer.class, id) == 0) {
            throw missing("帖子已删除或不存在");
        }
        checkPage(page, size);
        return R.success(queries.comments(viewer, id, "", page, size));
    }

    @PostMapping("/posts/{id}/comments")
    public R<Comment> addComment(@PathVariable long id, @RequestBody CommentDraft draft) {
        return R.success(service.addComment(id, draft));
    }

    @DeleteMapping("/posts/{id}/comments/{commentId}")
    public R<Void> deleteComment(@PathVariable long id, @PathVariable long commentId) {
        service.deleteComment(id, commentId);
        return R.success(null);
    }

    @PostMapping("/reports")
    public R<String> report(@RequestBody ReportDraft draft) {
        return R.success(service.report(draft));
    }

    @GetMapping("/images/{id}")
    public ResponseEntity<byte[]> image(@PathVariable String id) {
        ForumActor.current();
        if (!id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw missing("图片不存在");
        }
        return jdbc.query("SELECT media_type, image_data FROM forum_image WHERE id = ?", row -> {
            if (!row.next()) throw missing("图片已删除或不存在");
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(row.getString("media_type")))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("X-Content-Type-Options", "nosniff")
                .body(row.getBytes("image_data"));
        }, id);
    }

    static void checkPage(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw invalid("分页参数超出范围");
        }
    }

    static String search(String input) {
        String value = input.trim();
        return value.isEmpty() ? "" : ForumService.required(value, 80, "搜索词");
    }

    static void choice(String value, String... choices) {
        if (!Arrays.asList(choices).contains(value)) throw invalid("筛选选项无效");
    }

    private static List<ForumPhoto> photos(List<MultipartFile> uploads) {
        if (uploads == null) return Collections.emptyList();
        if (uploads.size() > ForumPhoto.MAX_FILES) throw invalid("每篇帖子最多 3 张图片");
        List<ForumPhoto> images = new ArrayList<>();
        for (MultipartFile upload : uploads) {
            images.add(ForumPhoto.read(upload));
        }
        return images;
    }
}
