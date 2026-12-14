package com.java_project.reggie.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.java_project.reggie.common.CampusName;
import com.java_project.reggie.common.CustomException;
import com.java_project.reggie.dto.DishDto;
import com.java_project.reggie.entity.DishFlavor;
import java.util.*;

public final class MenuOptions {
    private static final ObjectMapper JSON = new ObjectMapper();
    private MenuOptions() {}

    private static List<String> decode(String raw) {
        try {
            List<?> list = JSON.readValue(raw, List.class);
            if (list == null || list.isEmpty() || list.size() > 12) throw new IllegalArgumentException();
            Set<String> values = new LinkedHashSet<>();
            for (Object item: list) {
                String value = CampusName.require((String)item,"选项");
                if (value.length()>10 || value.matches(".*[:：;；].*") || !values.add(value))
                    throw new IllegalArgumentException();
            }
            return new ArrayList<>(values);
        } catch (Exception e) { throw new CustomException("每组需填写 1 至 12 个不重复的选项，每项最多 10 字"); }
    }
    public static void normalize(DishDto dish) {
        List<DishFlavor> rows = dish.getFlavors();
        if (rows == null || rows.size()>4) throw new CustomException("每道菜最多设置四组口味");
        Set<String> names = new HashSet<>();
        int length=0;
        for (DishFlavor row: rows) {
            if (row==null) throw new CustomException("口味不能为空");
            String name=CampusName.require(row.getName(),"口味");
            if (name.length()>8 || name.matches(".*[:：;；].*") || !names.add(name)) throw new CustomException("口味分组名称重复或无效");
            List<String> items=decode(row.getValue());
            length+=name.length()+2+items.stream().mapToInt(String::length).max().orElse(0);
            if (length>51) throw new CustomException("口味组合超过 50 字，请缩短选项");
            row.setId(null);
            row.setName(name);
            try {row.setValue(JSON.writeValueAsString(items));}
            catch(Exception e){throw new CustomException("口味选项格式错误");}
        }
    }
    public static void verify(String choice,List<DishFlavor> rows) {
        Set<String> valid=new HashSet<>(), seen=new HashSet<>();
        for (DishFlavor row: rows)
            for (String value: decode(row.getValue())) valid.add(row.getName()+":"+value);
        for (String item: choice.split("；",-1))
            if (!valid.contains(item) || !seen.add(item.split(":",2)[0]))
                throw new CustomException("口味选项已更新，请移除旧餐品，刷新菜单后重新选择");
    }
}
