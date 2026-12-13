package com.java_project.reggie.dto;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 从原始提问提取单份菜品的价格约束，金额统一使用分，两个端点均包含。 */
public final class DishBudget {
    private static final String AMOUNT = "(\\d{1,8}(?:\\.\\d{1,2})?)";
    private static final String UNIT = "(?:元|块钱?|圆)";
    private static final Pattern RANGE = Pattern.compile(
            AMOUNT + UNIT + "?(?:到|至|[-~～—])" + AMOUNT + UNIT + "?");
    private static final Pattern PRICE = Pattern.compile(
            "(不低于|不少于|至少|最低|不小于|大于等于|>=|≥|超过|高于|大于|>|"
            + "不超过|不高于|不多于|最多|最高|至多|小于等于|<=|≤|低于|不到|小于|<|预算|等于|=)?"
            + AMOUNT + "(" + UNIT + ")?(及以上|及以下|以上|以下|以内|起步|起)?");
    private static final Pattern FILLER = Pattern.compile(
            "请问|麻烦|帮我|给我|推荐|找找|找|看看|有没有|有哪些|有什么|一下|几道|一些|几个|一份|"
            + "我想吃|想吃|我想要|想要|我要|预算|价格|价钱|单价|在|为|是|的|菜品|菜肴|餐品|饭菜|菜|美食|"
            + "左右都行|之间|并且|且|吗|呢|吧|[，,。！!？?：:]");

    private final BigDecimal min;
    private final BigDecimal max;
    private final boolean priceOnly;

    private DishBudget(BigDecimal min, BigDecimal max, String remainder) {
        this.min = min;
        this.max = max;
        this.priceOnly = (min != null || max != null) && FILLER.matcher(remainder).replaceAll("").isEmpty();
    }

    public BigDecimal getMin() { return min; }
    public BigDecimal getMax() { return max; }
    public boolean isPriceOnly() { return priceOnly; }

    private static BigDecimal cents(String amount) {
        return new BigDecimal(amount).movePointRight(2);
    }

    public static DishBudget parse(String message) {
        String text = message.replaceAll("\\s+", "");
        Matcher range = RANGE.matcher(text);
        if (range.find()) {
            return new DishBudget(cents(range.group(1)), cents(range.group(2)), range.replaceFirst(""));
        }

        BigDecimal min = null, max = null;
        Matcher price = PRICE.matcher(text);
        StringBuffer remainder = new StringBuffer();
        while (price.find()) {
            String prefix = price.group(1), suffix = price.group(4);
            // 不把“2份”“3个人”中的数字当作价格。
            if (prefix == null && price.group(3) == null && suffix == null) continue;
            BigDecimal amount = cents(price.group(2));
            String comparison = suffix != null ? suffix : prefix;
            if (comparison == null) comparison = "预算";
            switch (comparison) {
                case "超过": case "高于": case "大于": case ">":
                    min = amount.add(BigDecimal.ONE);
                    break;
                case "不低于": case "不少于": case "至少": case "最低": case "不小于":
                case "大于等于": case ">=": case "≥": case "以上": case "及以上": case "起": case "起步":
                    min = amount;
                    break;
                case "不到": case "小于": case "低于": case "<":
                    max = amount.subtract(BigDecimal.ONE);
                    break;
                case "等于": case "=":
                    min = max = amount;
                    break;
                default:
                    // “预算50元”“50元以内”和没有比较词的“50元”沿用原来的上限语义。
                    max = amount;
            }
            price.appendReplacement(remainder, "");
        }
        price.appendTail(remainder);
        return new DishBudget(min, max, remainder.toString());
    }
}
