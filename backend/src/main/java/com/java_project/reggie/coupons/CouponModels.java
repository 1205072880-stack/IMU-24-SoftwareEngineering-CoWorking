package com.java_project.reggie.coupons;

import com.java_project.reggie.common.CustomException;
import com.java_project.reggie.entity.OrderDetail;
import lombok.Data;
import lombok.Value;
import java.time.LocalDateTime;
import java.util.*;

public final class CouponModels {
    private CouponModels() {}

    @Data
    public static class Draft {
        private String name, description, method, audience;
        private Integer value, minCents, capCents, totalCount, perUser, validDays, version;
        private LocalDateTime claimStart, claimEnd, useUntil;
        private Boolean stackable;
        private Map<String, List<Long>> scopes;
    }

    @Data
    public static class Campaign {
        private long id;
        private String issuer, merchantName, name, description, method, audience, state, activity;
        private Long merchantId;
        private int value, minCents, totalCount, issuedCount, perUser, validDays, version, claimed;
        private Integer capCents;
        private LocalDateTime claimStart, claimEnd, useUntil, publishedAt;
        private boolean stackable, moderatorHold;
        private String claimState;
        private Map<String, List<Long>> scopes = new LinkedHashMap<>();
        private List<String> scopeLabels = Collections.emptyList();
    }

    @Value
    public static class Ticket {
        long id;
        Campaign campaign;
        String state;
        LocalDateTime acquiredAt;
        LocalDateTime expiresAt;
        Long orderId;
    }

    @Value
    public static class Basket {
        Long merchantId;
        Long canteenId;
        List<OrderDetail> lines;
        long subtotalCents;
    }

    @Value
    public static class Option {
        Ticket ticket;
        long eligibleCents;
        long discountCents;
        String reason;
    }

    @Value
    public static class Quote {
        long subtotalCents;
        Plan recommended;
        Plan selected;
        String selectionError;
        List<Option> options;
    }

    @Value
    public static class Plan {
        Long platformId;
        Long merchantId;
        long platformCents;
        long merchantCents;
        long payableCents;
        @com.fasterxml.jackson.annotation.JsonIgnore
        long[] platformLines;
        @com.fasterxml.jackson.annotation.JsonIgnore
        long[] merchantLines;

        public long discount() { return platformCents + merchantCents; }
    }

    @Value
    public static class Page<T> {
        List<T> items;
        int page;
        boolean hasMore;
    }

    @Data
    public static class Selection {
        private Boolean automatic;
        private List<Long> ticketIds;
    }

    @Data
    public static class Action {
        private String action, reason;
    }

    @Data
    public static class Issue {
        private Long userId;
        private String requestKey;
    }

    @Data
    public static class Refund {
        private String requestKey, reason;
        private Map<Long, Integer> quantities;
    }

    public static String key(String value) {
        if (value == null || !value.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw new CustomException("请求编号无效，请刷新后重试");
        }
        return value;
    }

    static <T> Page<T> page(List<T> rows, int page, int size) {
        return new Page<>(rows.subList(0, Math.min(size, rows.size())), page, rows.size() > size);
    }

    static int offset(int page, int size) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) throw new CustomException("分页参数无效");
        return (page - 1) * size;
    }

    static String keyword(String value) {
        if (value == null) return "";
        return value.trim().substring(0, Math.min(value.trim().length(), 80));
    }

    static String pattern(String value) {
        return "%" + keyword(value).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}
