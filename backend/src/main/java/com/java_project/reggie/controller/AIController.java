package com.java_project.reggie.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.java_project.reggie.common.BaseContext;
import com.java_project.reggie.common.R;
import com.java_project.reggie.entity.AiChatHistory;
import com.java_project.reggie.dto.DishBudget;
import com.java_project.reggie.entity.Dish;
import com.java_project.reggie.entity.Merchant;
import com.java_project.reggie.service.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/ai")
public class AIController {
    @Autowired private AIRecommendService recommendations;
    @Autowired private AiChatHistoryService history;
    @Autowired private LLMService llm;
    @Autowired private MerchantService merchants;
    @Autowired private ObjectMapper mapper;

    private List<String> restrictions(Map<String,Object> intent) {
        Object values = intent.get("restrictions");
        if (!(values instanceof List<?>)) return Collections.emptyList();
        return ((List<?>)values).stream().filter(Objects::nonNull).map(Object::toString).collect(Collectors.toList());
    }

    @GetMapping("/history")
    public R<List<AiChatHistory>> getChatHistory() {
        return R.success(history.getUserChatHistory(BaseContext.getThreadLocal()));
    }

    @PostMapping("/chat")
    public R<Map<String,Object>> chat(@RequestBody Map<String,String> body) throws JsonProcessingException {
        String message = Objects.toString(body.get("message"),"").trim();
        if (message.isEmpty() || message.length()>200) return R.error("请输入 1 至 200 字的点餐偏好");
        DishBudget budget = DishBudget.parse(message);
        // 单纯查价直接由数据库回答，避免模型误读比较方向或产生额外调用。
        Map<String,Object> intent = budget.isPriceOnly()
                ? Collections.singletonMap("source", "local") : llm.parseUserIntent(message);
        List<Dish> matches = recommendations.searchRelevantDishes(message, intent, budget);
        List<Map<String,Object>> cards = new ArrayList<>();
        Map<String,Object> flavors = new LinkedHashMap<>();
        List<String> restrictions = restrictions(intent);
        if (!matches.isEmpty()) {
            Set<Long> ids = matches.stream().map(Dish::getMerchantId).collect(Collectors.toSet());
            Map<Long,Merchant> shops = merchants.listByIds(ids).stream().collect(Collectors.toMap(Merchant::getId, m->m));
            for (Dish dish : matches) {
                Merchant shop = shops.get(dish.getMerchantId());
                if (shop==null || shop.getStatus()!=1) continue;
                Map<String,Object> card = new LinkedHashMap<>();
                card.put("id",dish.getId().toString());
                card.put("name",dish.getName());
                card.put("price",dish.getPrice());
                card.put("image",dish.getImage());
                card.put("merchantId",shop.getId().toString());
                card.put("merchantName",shop.getName());
                card.put("canteenId",shop.getCanteenId().toString());
                cards.add(card);
                if (!restrictions.isEmpty())
                    flavors.put(dish.getId().toString(), recommendations.matchFlavorOptions(dish.getId(),restrictions));
            }
        }
        String answer;
        if (budget.isPriceOnly()) {
            answer = cards.isEmpty() ? "当前没有符合这个价格条件的在售菜品。可以换个价格范围再试试。"
                    : "按价格从低到高，给你找到了以下 " + cards.size() + " 道菜。点击菜品可以前往对应窗口。";
        } else {
            answer = cards.isEmpty() ? "没找到符合条件的在售餐品。试试放宽预算，或换一种口味。"
                    : "可以试试" + cards.get(0).get("name") + "。选中餐品就能前往对应窗口，查看口味和价格。";
        }
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("answer",answer);
        result.put("source",intent.get("source"));
        result.put("dishes",cards);
        result.put("intent",intent);
        result.put("flavorOptions",flavors);
        Long id = BaseContext.getThreadLocal();
        history.saveChatMessage(id,"user",message,null);
        history.saveChatMessage(id,"ai",answer,mapper.writeValueAsString(cards));
        return R.success(result);
    }
}
