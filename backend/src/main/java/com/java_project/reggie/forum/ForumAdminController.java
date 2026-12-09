package com.java_project.reggie.forum;

import com.java_project.reggie.common.R;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

import static com.java_project.reggie.forum.ForumController.*;
import static com.java_project.reggie.forum.ForumModels.*;

@RestController
@RequestMapping("/forum/admin")
public class ForumAdminController {
    private final ForumService service;
    private final ForumQueries queries;

    ForumAdminController(ForumService service, ForumQueries queries) {
        this.service = service;
        this.queries = queries;
    }

    @GetMapping("/stats")
    public R<Map<String, Object>> stats() {
        ForumActor.moderator();
        return R.success(queries.stats(true));
    }

    @GetMapping("/comments")
    public R<Page<Comment>> comments(@RequestParam(required = false) Long postId,
                                     @RequestParam(defaultValue = "") String q,
                                     @RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "15") int size) {
        ForumActor moderator = ForumActor.moderator();
        checkPage(page, size);
        return R.success(queries.comments(moderator, postId, search(q), page, size));
    }

    @PutMapping("/posts/{id}/flags")
    public R<Void> flags(@PathVariable long id, @RequestBody Flags flags) {
        service.setFlags(id, flags);
        return R.success(null);
    }

    @GetMapping("/reports")
    public R<Page<Report>> reports(@RequestParam(defaultValue = "pending") String status,
                                    @RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "15") int size) {
        ForumActor.moderator();
        choice(status, "", "pending", "dismissed", "removed", "unavailable");
        checkPage(page, size);
        return R.success(queries.reports(status, page, size));
    }

    @PutMapping("/reports/{id}")
    public R<Void> handleReport(@PathVariable long id, @RequestBody ReportDecision decision) {
        service.handleReport(id, decision.getAction());
        return R.success(null);
    }

    @GetMapping("/mutes")
    public R<Page<Mute>> mutes(@RequestParam(defaultValue = "") String q,
                               @RequestParam(defaultValue = "1") int page,
                               @RequestParam(defaultValue = "15") int size) {
        ForumActor.moderator();
        checkPage(page, size);
        return R.success(queries.mutes(search(q), page, size));
    }

    @PutMapping("/mutes/{kind}/{id}")
    public R<Void> setMute(@PathVariable String kind, @PathVariable long id, @RequestBody MuteDraft draft) {
        service.setMute(kind, id, draft);
        return R.success(null);
    }
}
