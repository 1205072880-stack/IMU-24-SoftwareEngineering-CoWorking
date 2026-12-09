package com.java_project.reggie.coupons;

import com.java_project.reggie.common.CustomException;
import com.java_project.reggie.entity.OrderDetail;
import java.time.LocalDateTime;
import java.util.*;

import static com.java_project.reggie.coupons.CouponModels.*;

public final class CouponRules {
    private CouponRules() {}

    static String activity(Campaign activity, LocalDateTime now) {
        if (!"published".equals(activity.getState())) return activity.getState();
        if (!now.isBefore(activity.getClaimEnd())) return "ended";
        if (now.isBefore(activity.getClaimStart())) return "upcoming";
        return activity.getIssuedCount() >= activity.getTotalCount() ? "sold_out" : "active";
    }

    static boolean matches(Campaign campaign, Long merchant, Long canteen) {
        return (campaign.getMerchantId() == null || campaign.getMerchantId().equals(merchant))
            && contains(campaign, "merchant", merchant) && contains(campaign, "canteen", canteen);
    }

    static boolean contains(Campaign campaign, String kind, Long id) {
        List<Long> ids = ids(campaign, kind);
        return ids.isEmpty() || ids.contains(id);
    }

    static List<Long> ids(Campaign campaign, String kind) {
        return campaign.getScopes().getOrDefault(kind, Collections.emptyList());
    }

    static Option evaluate(Ticket ticket, Basket basket, boolean firstOrder) {
        Campaign campaign = ticket.getCampaign();
        if (!"available".equals(ticket.getState())) {
            String reason;
            switch (ticket.getState()) {
                case "locked": reason = "已被待付款订单锁定"; break;
                case "used": reason = "已使用"; break;
                case "expired": reason = "已过期"; break;
                default: reason = "已作废";
            }
            return new Option(ticket, 0, 0, reason);
        }
        if ("new".equals(campaign.getAudience()) && !firstOrder) return new Option(ticket, 0, 0, "仅限首单");
        if (!matches(campaign, basket.getMerchantId(), basket.getCanteenId())) {
            return new Option(ticket, 0, 0, "不适用当前食堂或窗口");
        }
        long eligible = sum(eligible(campaign, basket.getLines()));
        if (eligible == 0) return new Option(ticket, 0, 0, "购物车没有适用餐品");
        if (eligible < campaign.getMinCents()) {
            long missing = campaign.getMinCents() - eligible;
            return new Option(ticket, eligible, 0, "适用餐品再消费 ¥" + java.math.BigDecimal.valueOf(missing, 2) + " 即可使用");
        }
        long discount = amount(campaign, eligible);
        return new Option(ticket, eligible, discount, discount == 0 ? "当前金额不足以产生折扣" : null);
    }

    static long[] eligible(Campaign campaign, List<OrderDetail> lines) {
        List<Long> dishIds = ids(campaign, "dish");
        List<Long> setmealIds = ids(campaign, "setmeal");
        long[] result = new long[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            OrderDetail line = lines.get(i);
            if ((dishIds.isEmpty() && setmealIds.isEmpty()) || dishIds.contains(line.getDishId())
                    || setmealIds.contains(line.getSetmealId())) {
                result[i] = line.getAmount().longValueExact() * line.getNumber();
            }
        }
        return result;
    }

    static long amount(Campaign campaign, long base) {
        long value = "rate".equals(campaign.getMethod()) ? base * (100 - campaign.getValue()) / 100 : campaign.getValue();
        if (campaign.getCapCents() != null) value = Math.min(value, campaign.getCapCents());
        return Math.min(value, base);
    }

    static Plan plan(Basket basket, Option platform, Option merchant) {
        if (platform != null && merchant != null && (!platform.getTicket().getCampaign().isStackable()
                || !merchant.getTicket().getCampaign().isStackable())) {
            throw new CustomException("两张优惠券未同时允许叠加");
        }
        int n = basket.getLines().size();
        long pAmount = platform == null ? 0 : platform.getDiscountCents();
        long[] p = platform == null ? new long[n] : allocate(pAmount, eligible(platform.getTicket().getCampaign(), basket.getLines()));
        long[] m = new long[n];
        long mAmount = 0;
        if (merchant != null) {
            long[] weights = eligible(merchant.getTicket().getCampaign(), basket.getLines());
            for (int i = 0; i < n; i++) weights[i] = Math.max(0, weights[i] - p[i]);
            mAmount = amount(merchant.getTicket().getCampaign(), sum(weights));
            if (mAmount == 0) throw new CustomException("平台优惠后没有可用商家优惠金额");
            m = allocate(mAmount, weights);
        }
        return new Plan(id(platform), id(merchant), pAmount, mAmount, basket.getSubtotalCents() - pAmount - mAmount, p, m);
    }

    static Plan best(Basket basket, List<Option> options) {
        List<Option> platforms = new ArrayList<>();
        List<Option> merchants = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        Plan best = plan(basket, null, null);
        for (Option option : options) {
            if (option.getReason() != null || !seen.add(option.getTicket().getCampaign().getId())) continue;
            boolean platform = "platform".equals(option.getTicket().getCampaign().getIssuer());
            (platform ? platforms : merchants).add(option);
            Plan single = plan(basket, platform ? option : null, platform ? null : option);
            if (single.discount() > best.discount()) best = single;
        }
        for (Option platform : platforms) {
            if (!platform.getTicket().getCampaign().isStackable()) continue;
            for (Option merchant : merchants) {
                if (!merchant.getTicket().getCampaign().isStackable()
                    || platform.getDiscountCents() + merchant.getDiscountCents() <= best.discount()) continue;
                try {
                    Plan pair = plan(basket, platform, merchant);
                    if (pair.discount() > best.discount()) best = pair;
                } catch (CustomException ignored) {
                    // A fully discounted set of eligible lines cannot contribute a second coupon.
                }
            }
        }
        return best;
    }

    /** Largest remainder allocation in integer cents. Each residual cent goes to a funded line. */
    static long[] allocate(long cents, long[] weights) {
        long[] allocated = new long[weights.length];
        if (cents == 0) return allocated;
        long total = sum(weights);
        long[] remainders = new long[weights.length];
        long remaining = cents;
        for (int i = 0; i < weights.length; i++) {
            long numerator = cents * weights[i];
            allocated[i] = numerator / total;
            remainders[i] = numerator % total;
            remaining -= allocated[i];
        }
        while (remaining-- > 0) {
            int top = 0;
            for (int i = 1; i < remainders.length; i++) if (remainders[i] > remainders[top]) top = i;
            allocated[top]++;
            remainders[top] = -1;
        }
        return allocated;
    }

    private static Long id(Option item) { return item == null ? null : item.getTicket().getId(); }
    private static long sum(long[] values) { return Arrays.stream(values).sum(); }
}
