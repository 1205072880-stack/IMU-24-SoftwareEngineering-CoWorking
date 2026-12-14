package com.java_project.reggie.common;

public final class CampusName {
    private CampusName() {}
    public static String require(String value, String label) {
        String name = value == null ? "" : value.replaceAll("^[\\s\\p{Z}\\p{Cf}]+|[\\s\\p{Z}\\p{Cf}]+$", "");
        if (name.isEmpty()) throw new CustomException(label + "名称不能为空");
        return name;
    }
}
