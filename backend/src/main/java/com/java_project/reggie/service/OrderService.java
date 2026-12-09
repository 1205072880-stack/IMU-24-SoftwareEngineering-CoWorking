package com.java_project.reggie.service;


import com.baomidou.mybatisplus.extension.service.IService;
import com.java_project.reggie.entity.Orders;

public interface OrderService extends IService<Orders> {
    Orders submit(Orders orders);

    com.java_project.reggie.coupons.CouponModels.Quote quoteCoupons(
        com.java_project.reggie.coupons.CouponModels.Selection selection);

    public boolean updateOrderStatus(Long id, Integer status);
}
