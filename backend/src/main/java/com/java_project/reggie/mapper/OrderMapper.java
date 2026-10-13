package com.java_project.reggie.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.java_project.reggie.entity.Orders;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface OrderMapper extends BaseMapper<Orders> {
    @org.apache.ibatis.annotations.Select("SELECT * FROM orders WHERE id=#{id} FOR UPDATE")
    Orders selectForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);
}
