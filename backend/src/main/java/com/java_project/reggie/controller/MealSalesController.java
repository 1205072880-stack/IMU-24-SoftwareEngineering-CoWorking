package com.java_project.reggie.controller;

import com.java_project.reggie.common.AuthHelper;
import com.java_project.reggie.common.R;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@RestController
@RequestMapping("/statistics/merchant")
public class MealSalesController {
    private final JdbcTemplate jdbc;
    private final AuthHelper auth;

    public MealSalesController(JdbcTemplate jdbc, AuthHelper auth) {
        this.jdbc = jdbc;
        this.auth = auth;
    }

    @GetMapping("/meals")
    public R<Map<String,Object>> meals(@RequestParam(defaultValue="7") int days) {
        Long merchant = auth.getCurrentMerchantId();
        if (merchant == null) return R.error("请使用商家账号");
        if (days!=7 && days!=14 && days!=30) return R.error("统计周期无效");
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Shanghai"));
        LocalDate first=today.minusDays(days-1);
        // 已支付、未取消的订单按付款时刻归档，部分退菜按行扣回。套餐按一份成品计数。
        String sql="SELECT DATE_FORMAT(o.checkout_time,'%Y-%m-%d') AS dayKey, "+
            "CASE WHEN HOUR(o.checkout_time)<10 THEN 0 WHEN HOUR(o.checkout_time)<16 THEN 1 ELSE 2 END AS meal, "+
            "IF(d.dish_id IS NULL,CONCAT('s',d.setmeal_id),CONCAT('d',d.dish_id)) AS itemKey, "+
            "MAX(d.name) AS label, SUM(GREATEST(0,d.number-CAST(COALESCE(r.refunded_quantity,0) AS SIGNED))) AS qty "+
            "FROM orders o JOIN order_detail d ON d.order_id=o.id "+
            "LEFT JOIN coupon_order_line r ON r.order_id=o.id AND r.line_id=d.id "+
            "WHERE o.merchant_id=? AND o.status IN (2,3,4,5) AND COALESCE(o.refund_status,0)<>2 "+
            "AND o.checkout_time>=? AND o.checkout_time<? "+
            "GROUP BY dayKey,meal,itemKey HAVING qty>0 ORDER BY dayKey,meal,itemKey";
        Map<String,Object> result=new HashMap<>();
        result.put("sales",jdbc.queryForList(sql,merchant,first.toString(),today.plusDays(1).toString()));
        List<String> dates=new ArrayList<>();
        for(int i=0;i<days;i++) dates.add(first.plusDays(i).toString());
        result.put("dates",dates);
        result.put("menu",jdbc.queryForList("SELECT CONCAT('d',id) AS itemKey,name FROM dish WHERE merchant_id=? AND status=1 AND COALESCE(is_deleted,0)=0 "+
            "UNION ALL SELECT CONCAT('s',s.id),s.name FROM setmeal s JOIN setmeal_dish sd ON s.id=sd.setmeal_id "+
            "JOIN dish d ON d.id=sd.dish_id WHERE s.status=1 AND COALESCE(s.is_deleted,0)=0 GROUP BY s.id,s.name "+
            "HAVING COUNT(*)=SUM(d.merchant_id=?)",merchant,merchant));
        return R.success(result);
    }
}
