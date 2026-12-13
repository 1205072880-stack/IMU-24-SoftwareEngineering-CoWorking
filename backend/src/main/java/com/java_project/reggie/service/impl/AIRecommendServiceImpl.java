package com.java_project.reggie.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.java_project.reggie.entity.Category;
import com.java_project.reggie.entity.Dish;
import com.java_project.reggie.entity.DishFlavor;
import com.java_project.reggie.service.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AI推荐服务实现 — 基于LLM意图解析的智能菜品检索
 *
 * 核心流程:
 * 1. 调用LLM解析用户自然语言，提取结构化意图（类别/口味/忌口/健康偏好等）
 * 2. 基于提取的关键词和意图，对菜品库进行多维度评分匹配
 * 3. 自动匹配菜品口味选项（如"不加葱蒜"→勾选"不要葱""不要蒜"）
 */
@Service
@Slf4j
public class AIRecommendServiceImpl implements AIRecommendService {

    @Autowired
    private DishService dishService;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private DishFlavorService dishFlavorService;

    // 模型只参与理解需求。价格、窗口和跳转 ID 均由数据库提供。
    @Override
    public List<Dish> searchRelevantDishes(String userQuery, Map<String,Object> intent) {
        LambdaQueryWrapper<Dish> query = new LambdaQueryWrapper<Dish>()
                .eq(Dish::getStatus, 1).gt(Dish::getStock, 0)
                .apply("COALESCE(is_deleted,0)=0")
                .inSql(Dish::getMerchantId, "SELECT m.id FROM merchant m JOIN canteen c ON m.canteen_id=c.id " +
                        "WHERE m.status=1 AND c.status=1 AND NOT EXISTS (SELECT 1 FROM canteen_config cfg " +
                        "WHERE cfg.canteen_id=c.id AND cfg.is_teacher_only=1)")
                .orderByAsc(Dish::getPrice, Dish::getId);
        java.util.regex.Matcher budget = java.util.regex.Pattern.compile("(\\d{1,5}(?:\\.\\d{1,2})?)\\s*(?:元|块|以内|以下)").matcher(userQuery);
        if (budget.find()) query.le(Dish::getPrice, new BigDecimal(budget.group(1)).movePointRight(2));
        String terms = userQuery + " " + intent.get("keywords") + " " + intent.get("taste") +
                " " + intent.get("category") + " " + intent.get("healthPreference");
        String preferences = userQuery + " " + intent.get("restrictions");
        boolean mild = preferences.matches(".*不(想吃|吃|要|加|能吃)?辣.*");
        boolean cheap = userQuery.matches(".*(便宜|实惠|经济).*");
        Set<String> excluded = new HashSet<>();
        for (String item : Arrays.asList("牛肉","猪肉","羊肉","鸡肉","鸡蛋","鱼","虾","花生","香菜","葱","蒜")) {
            if (preferences.matches(".*(不吃|不想吃|不要|不加|去掉|忌)" + item + ".*")) excluded.add(item);
        }
        Map<Long,Integer> scores = new HashMap<>();
        List<Dish> matches = new ArrayList<>();
        for (Dish dish : dishService.list(query)) {
            String name = dish.getName().replace("答辩·","");
            String desc = name + " " + Objects.toString(dish.getDescription(),"") + " " + Objects.toString(dish.getNutritionTags(),"");
            boolean spicy = desc.matches(".*(辣|麻辣|水煮|宫保|香锅|川味).*");
            if (mild && spicy) continue;
            if (excluded.stream().anyMatch(desc::contains)) continue;
            if (!excluded.contains("牛肉") && userQuery.contains("牛肉") && !name.contains("牛肉")) continue;
            if (userQuery.contains("米饭") && !name.contains("饭")) continue;
            if (userQuery.matches(".*(吃素|素食|纯素|不要肉).*") && name.matches(".*[肉鸡鸭牛羊鱼虾排肠].*")) continue;
            int score = terms.contains(name) ? 30 : 0;
            for (int i=1; i<name.length(); i++)
                if (terms.contains(name.substring(i-1,i+1))) score += 5;
            if (terms.contains("面") && name.contains("面")) score += 5;
            if (terms.contains("饭") && name.contains("饭")) score += 4;
            if (!mild && terms.contains("辣") && spicy) score += 5;
            if ((mild || terms.matches(".*(素|清淡|减脂|低卡|清爽).*")) && desc.matches(".*(清炒|时蔬|番茄|蔬菜|青菜|清淡|低卡|沙拉).*")) score += 5;
            if (terms.matches(".*(高蛋白|增肌).*") && name.matches(".*(鸡|蛋|牛|鱼|豆腐).*")) score += 4;
            if (terms.matches(".*[酸甜].*") && name.matches(".*(糖醋|番茄|酸|甜).*")) score += 4;
            for (String key : Arrays.asList("鸡","牛","鱼","虾","蛋","汤","粥","粉","饮","饺","土豆","豆腐","红烧"))
                if (terms.contains(key) && name.contains(key)) score += 2;
            if (score>0 || cheap || userQuery.matches(".*(随便|推荐几个|吃什么|都行|不限).*") || userQuery.matches("[0-9元块以内以下预算 ]+")) {
                matches.add(dish);
                scores.put(dish.getId(),score);
            }
        }
        matches.sort(Comparator.comparingInt(d -> -scores.get(d.getId())));
        return matches.stream().limit(5).collect(Collectors.toList());
    }

    /**
     * 根据LLM解析的用户意图，自动匹配菜品口味选项
     *
     * @param dishId 菜品ID
     * @param restrictions 用户的忌口列表（如["不要葱","不要蒜"]）
     * @return 匹配到的口味选项 Map<口味名称, 选中的值>，如 {"忌口": ["不要葱","不要蒜"]}
     */
    @Override
    public Map<String, List<String>> matchFlavorOptions(Long dishId, List<String> restrictions) {
        Map<String, List<String>> matchedFlavors = new HashMap<>();

        if (restrictions == null || restrictions.isEmpty() || dishId == null) {
            return matchedFlavors;
        }

        try {
            // 查询该菜品的口味选项
            LambdaQueryWrapper<DishFlavor> flavorWrapper = new LambdaQueryWrapper<>();
            flavorWrapper.eq(DishFlavor::getDishId, dishId);
            List<DishFlavor> flavors = dishFlavorService.list(flavorWrapper);

            for (DishFlavor flavor : flavors) {
                if (flavor.getValue() == null) continue;

                // 解析口味选项值列表（JSON数组格式）
                String valueStr = flavor.getValue();
                List<String> options = new ArrayList<>();
                try {
                    com.alibaba.fastjson.JSONArray arr = com.alibaba.fastjson.JSON.parseArray(valueStr);
                    for (int i = 0; i < arr.size(); i++) {
                        options.add(arr.getString(i));
                    }
                } catch (Exception e) {
                    continue;
                }

                // 匹配用户忌口与口味选项
                List<String> matched = new ArrayList<>();
                for (String restriction : restrictions) {
                    for (String option : options) {
                        // 模糊匹配: "不要葱" 匹配 "不要葱"
                        if (option.contains(restriction) || restriction.contains(option)) {
                            matched.add(option);
                        }
                    }
                }

                if (!matched.isEmpty()) {
                    matchedFlavors.put(flavor.getName(), matched);
                }
            }
        } catch (Exception e) {
            log.error("匹配口味选项异常", e);
        }

        return matchedFlavors;
    }

    @Override
    public String formatDishesInfo(List<Dish> dishes) {
        if (dishes == null || dishes.isEmpty()) {
            return "暂无符合条件的菜品。";
        }

        StringBuilder sb = new StringBuilder();
        int index = 1;

        for (Dish dish : dishes) {
            String categoryName = "";
            if (dish.getCategoryId() != null) {
                Category category = categoryService.getById(dish.getCategoryId());
                if (category != null) {
                    categoryName = category.getName();
                }
            }

            sb.append(index++).append(". ")
              .append("【").append(dish.getName()).append("】\n")
              .append("   价格：").append(String.format("%.0f", dish.getPrice().doubleValue())).append("分\n");

            if (!categoryName.isEmpty()) {
                sb.append("   分类：").append(categoryName).append("\n");
            }

            if (dish.getDescription() != null && !dish.getDescription().isEmpty()) {
                sb.append("   描述：").append(dish.getDescription()).append("\n");
            }

            // 营养信息
            if (dish.getCalories() != null) {
                sb.append("   热量：").append(dish.getCalories()).append("千卡");
                if (dish.getProtein() != null) sb.append("  蛋白质：").append(dish.getProtein()).append("g");
                if (dish.getFat() != null) sb.append("  脂肪：").append(dish.getFat()).append("g");
                sb.append("\n");
            }

            if (dish.getNutritionTags() != null) {
                sb.append("   营养标签：").append(dish.getNutritionTags()).append("\n");
            }

            sb.append("\n");
        }

        return sb.toString();
    }
}
