package com.java_project.reggie.dto;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DishBudgetTest {
    @ParameterizedTest
    @CsvSource({
            "50元以上的菜, 5000, , true",
            "请问有没有 50 块钱以上的菜品？, 5000, , true",
            "至少50元, 5000, , true",
            "超过66元的菜, 6601, , true",
            "低于66元的菜, , 6599, true",
            "不超过50元的菜, , 5000, true",
            "50元以下, , 5000, true",
            "价格在50元到88元之间的菜, 5000, 8800, true",
            "50-68.5元, 5000, 6850, true",
            "不低于50元且不超过88元, 5000, 8800, true",
            "50元以上的辣子鸡, 5000, , false",
            "15 元以内的米饭, , 1500, false",
            "15元以内，清淡不辣, , 1500, false",
            "想吃2份鸡肉, , , false",
            "想吃清淡的饭, , , false"
    })
    void parsePriceInCents(String text, BigDecimal min, BigDecimal max, boolean priceOnly) {
        DishBudget budget = DishBudget.parse(text);
        assertEquals(min, budget.getMin());
        assertEquals(max, budget.getMax());
        assertEquals(priceOnly, budget.isPriceOnly());
    }
}
