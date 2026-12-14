package com.java_project.reggie.forum;

import lombok.Data;
import lombok.Value;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

public final class ForumModels {
    private ForumModels() {}

    @Value
    public static class Author {
        long id;
        String kind;
        String role;
        String name;
        String avatar;
    }

    @Data
    public static class Post {
        private long id;
        private Author author;
        private String merchantName;
        private boolean orderLinked;
        private Long merchantId;
        private Long orderId;
        private String category;
        private String title;
        private String content;
        private boolean pinned;
        private boolean featured;
        private int revision;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private long likeCount;
        private long commentCount;
        private long bookmarkCount;
        private boolean liked;
        private boolean bookmarked;
        private boolean mine;
        private List<String> images = Collections.emptyList();
    }

    @Value
    public static class Comment {
        long id;
        long postId;
        String postTitle;
        Author author;
        Long parentId;
        String replyTo;
        String content;
        LocalDateTime createdAt;
        boolean mine;
    }

    @Value
    public static class Reaction {
        boolean liked;
        boolean bookmarked;
        long likeCount;
        long bookmarkCount;
    }

    @Value
    public static class Page<T> {
        List<T> items;
        int page;
        boolean hasMore;
    }

    @Value
    public static class Report {
        long id;
        long postId;
        String targetKind;
        long targetId;
        Author author;
        String reporterName;
        String reason;
        String excerpt;
        String status;
        LocalDateTime createdAt;
        LocalDateTime handledAt;
    }

    @Value
    public static class Mute {
        Author author;
        String reason;
        boolean active;
        LocalDateTime updatedAt;
    }

    @Data
    public static class PostDraft {
        private Long merchantId;
        private Long orderId;
        private String category;
        private String title;
        private String content;
        private String requestKey;
        private Integer revision;
        private List<String> retainedImages = Collections.emptyList();
    }

    @Data
    public static class CommentDraft {
        private String content;
        private Long parentId;
        private String requestKey;
    }

    @Data
    public static class ReportDraft {
        private String targetKind;
        private Long targetId;
        private String reason;
    }

    @Data
    public static class Flags {
        private Boolean pinned;
        private Boolean featured;
    }

    @Data
    public static class ReportDecision {
        private String action;
    }

    @Data
    public static class MuteDraft {
        private Boolean active;
        private String reason;
    }

    static <T> Page<T> page(List<T> items, int number, int size) {
        return new Page<>(items.subList(0, Math.min(items.size(), size)), number, items.size() > size);
    }
}
