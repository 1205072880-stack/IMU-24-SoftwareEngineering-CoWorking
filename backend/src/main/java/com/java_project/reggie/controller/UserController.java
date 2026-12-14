package com.java_project.reggie.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.java_project.reggie.common.BaseContext;
import com.java_project.reggie.common.R;
import com.java_project.reggie.entity.Orders;
import com.java_project.reggie.entity.User;
import com.java_project.reggie.service.OrderService;
import com.java_project.reggie.service.UserService;
import com.java_project.reggie.utils.JwtUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/user")
public class UserController {

    @Autowired
    private UserService userService;

    @Autowired
    private OrderService orderService;

    /**
     * 发送验证码
     */
    @Autowired
    private com.java_project.reggie.service.StudentAuthService studentAuthService;

    @PostMapping("/sendMsg")
    public R<String> sendMsg() { return R.error("短信登录已关闭，请使用账号密码"); }

    @PostMapping("/login")
    public R<Map<String,Object>> login(@RequestBody Map<String,String> params, HttpSession session) {
        session.invalidate();
        return R.success(studentAuthService.login(params));
    }

    @GetMapping("/info")
    public R<User> info() {
        Long userId = BaseContext.getThreadLocal();
        User user = userService.getById(userId);

        if (user != null) {
            // 确保余额、优惠券数不为null
            if (user.getBalance() == null) user.setBalance(java.math.BigDecimal.ZERO);
            if (user.getCouponCount() == null) user.setCouponCount(0);

            return R.success(user);
        }

        return R.error("用户不存在");
    }

    /**
     * 更新用户信息
     */
    @PutMapping("/update")
    public R<User> update(@RequestBody User userParam) {
        Long userId = BaseContext.getThreadLocal();

        User user = userService.getById(userId);
        if (user == null) {
            return R.error("用户不存在");
        }

        // 只允许更新这些字段
        if (userParam.getName() != null && !userParam.getName().trim().isEmpty()) {
            user.setName(userParam.getName());
        }
        if (userParam.getSex() != null) {
            user.setSex(userParam.getSex());
        }
        if (userParam.getAvatar() != null) {
            user.setAvatar(userParam.getAvatar());
        }
        // 支持更新个性签名
        if (userParam.getSignature() != null) {
            user.setSignature(userParam.getSignature());
        }

        userService.update(new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<User>()
                .eq("id", userId).set("name", user.getName()).set("sex", user.getSex())
                .set("avatar", user.getAvatar()).set("signature", user.getSignature()));

        // 返回更新后的用户信息（重新从数据库获取确保数据一致）
        User updatedUser = userService.getById(userId);

        log.info("用户{}更新信息成功", userId);

        return R.success(updatedUser);
    }

    /**
     * 更新用户昵称（兼容老接口）
     */
    @PutMapping("/updateNickname")
    public R<String> updateNickname(@RequestBody Map<String, String> params) {
        Long userId = BaseContext.getThreadLocal();
        String nickname = params.get("nickname");

        if (nickname == null || nickname.trim().isEmpty()) {
            return R.error("昵称不能为空");
        }

        User user = userService.getById(userId);
        if (user == null) {
            return R.error("用户不存在");
        }

        userService.update(new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<User>()
                .eq("id", userId).set("name", nickname));

        log.info("用户{}修改昵称为：{}", userId, nickname);

        return R.success("修改成功");
    }

    // ========================================
    // 以下为管理端新增接口
    // ========================================

    /**
     * 分页查询用户列表（管理后台）
     */
    @GetMapping("/page")
    public R<Page<User>> page(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {

        log.info("分页查询用户: page={}, pageSize={}, keyword={}", page, pageSize, keyword);

        Page<User> pageInfo = new Page<>(page, pageSize);
        LambdaQueryWrapper<User> queryWrapper = new LambdaQueryWrapper<>();

        // 按关键词搜索（手机号或昵称）
        if (!StringUtils.isEmpty(keyword)) {
            queryWrapper.and(q -> q.like(User::getName, keyword)
                    .or()
                    .like(User::getPhone, keyword).or().like(User::getStudentNo, keyword));
        }
        queryWrapper.eq(status != null, User::getStatus, status);

        // 按创建时间倒序
        queryWrapper.orderByDesc(User::getCreateTime);

        userService.page(pageInfo, queryWrapper);
        return R.success(pageInfo);
    }

    /**
     * 根据ID获取用户详情（管理后台）
     */
    @GetMapping("/{id}")
    public R<User> getById(@PathVariable Long id) {
        User user = userService.getById(id);
        if (user == null) {
            return R.error("用户不存在");
        }
        return R.success(user);
    }

    /**
     * 冻结/解冻用户账号（管理后台）
     */
    @PutMapping("/status")
    public R<String> changeStatus(@RequestBody Map<String, Object> params) {
        Long id = Long.valueOf(params.get("id").toString());
        Integer status = Integer.valueOf(params.get("status").toString());

        log.info("修改用户状态: id={}, status={}", id, status);

        User user = userService.getById(id);
        if (user == null) {
            return R.error("用户不存在");
        }

        if (status != 0 && status != 1) return R.error("账号状态无效");
        userService.update(new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<User>()
                .eq("id", id).set("status", status));

        return R.success(status == 1 ? "用户已解冻" : "用户已冻结");
    }

    /**
     * 获取用户消费统计（管理后台）
     */
    @GetMapping("/{id}/stats")
    public R<Map<String, Object>> getUserStats(@PathVariable Long id) {
        User user = userService.getById(id);
        if (user == null) {
            return R.error("用户不存在");
        }

        // 统计用户订单数据
        LambdaQueryWrapper<Orders> orderQuery = new LambdaQueryWrapper<>();
        orderQuery.eq(Orders::getUserId, id);
        int totalOrders = orderService.count(orderQuery);

        // 统计已完成订单
        LambdaQueryWrapper<Orders> completedQuery = new LambdaQueryWrapper<>();
        completedQuery.eq(Orders::getUserId, id).eq(Orders::getStatus, 4);
        int completedOrders = orderService.count(completedQuery);

        // 统计消费总额 - 查询已完成订单
        List<Orders> completedOrderList = orderService.list(completedQuery);
        BigDecimal totalSpent = completedOrderList.stream()
                .map(Orders::getAmount)
                .filter(a -> a != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> stats = new HashMap<>();
        stats.put("totalOrders", totalOrders);
        stats.put("completedOrders", completedOrders);
        stats.put("totalSpent", totalSpent);
        stats.put("balance", user.getBalance() != null ? user.getBalance() : BigDecimal.ZERO);
        stats.put("couponCount", user.getCouponCount() != null ? user.getCouponCount() : 0);

        return R.success(stats);
    }

    /**
     * 查看用户订单记录（管理后台）
     */
    @GetMapping("/{userId}/orders")
    public R<Page<Orders>> getUserOrders(
            @PathVariable Long userId,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer pageSize) {

        Page<Orders> pageInfo = new Page<>(page, pageSize);
        LambdaQueryWrapper<Orders> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Orders::getUserId, userId);
        queryWrapper.orderByDesc(Orders::getOrderTime);

        orderService.page(pageInfo, queryWrapper);
        return R.success(pageInfo);
    }
}
