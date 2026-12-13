package com.java_project.reggie.controller;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.java_project.reggie.common.*;
import com.java_project.reggie.service.MerchantSettingsService;
import com.java_project.reggie.websocket.OrderWebSocketHandler;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/merchant-accounts")
public class MerchantAccountController {
    private final JdbcTemplate jdbc;
    private final MerchantSettingsService settings;
    // 兼容旧数据中只有 merchant.employee_id 的窗口，限定账号角色，禁止关联管理员。
    private static final String JOIN = " FROM merchant m JOIN canteen c ON c.id=m.canteen_id " +
            "LEFT JOIN employee e ON e.role='merchant' AND (e.merchant_id=m.id OR (e.merchant_id IS NULL AND e.id=m.employee_id)) ";

    public MerchantAccountController(JdbcTemplate jdbc, MerchantSettingsService settings) {
        this.jdbc = jdbc;
        this.settings = settings;
    }

    public static class Account {
        public Long canteenId;
        public Long merchantId;
        public String name, windowNumber, contact, phone, username, password;
        public Boolean enabled, open;
    }

    @GetMapping
    public R<Map<String, Object>> list(@RequestParam(defaultValue="") String query,
                                       @RequestParam(required=false) Long canteenId,
                                       @RequestParam(defaultValue="") String state,
                                       @RequestParam(defaultValue="1") int page) {
        List<Object> args = new ArrayList<>();
        String where = " WHERE 1=1";
        if (canteenId != null) {
            where += " AND c.id=?";
            args.add(canteenId);
        }
        if (!query.trim().isEmpty()) {
            where += " AND CONCAT_WS(' ',m.name,m.contact,m.phone,m.window_number,e.username,c.name) LIKE ?";
            args.add("%" + query.trim() + "%");
        }
        if ("unbound".equals(state)) where += " AND e.id IS NULL";
        if ("enabled".equals(state)) where += " AND e.status=1";
        if ("disabled".equals(state)) where += " AND e.status=0";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", jdbc.queryForObject("SELECT COUNT(*)" + JOIN + where, Long.class, args.toArray()));
        args.add(Math.max(0L, page - 1L) * 10);
        result.put("records", jdbc.queryForList("SELECT CAST(m.id AS CHAR) merchantId,CAST(c.id AS CHAR) canteenId," +
                "c.name canteenName,m.name,m.window_number windowNumber,m.contact,m.phone,m.status shopStatus," +
                "e.username,e.status accountStatus" + JOIN + where + " ORDER BY m.update_time DESC,m.id DESC LIMIT 10 OFFSET ?", args.toArray()));
        return R.success(result);
    }

    @PostMapping
    @Transactional
    public R<String> create(@RequestBody Account a) {
        validateProfile(a);
        if (a.username == null || !a.username.matches("[a-zA-Z0-9_.-]{3,32}"))
            throw new CustomException("登录名限 3 至 32 位字母、数字、点、横线或下划线");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM employee WHERE username=?",Integer.class,a.username) != 0)
            throw new CustomException("登录名已被使用");
        String hash = password(a.password);
        Long admin = BaseContext.getThreadLocal(), employee = IdWorker.getId();
        Long id = a.merchantId;
        if (id == null) {
            if (jdbc.queryForList("SELECT id FROM canteen WHERE id=? FOR UPDATE", Long.class, a.canteenId).isEmpty())
                throw new CustomException("请选择已有食堂");
            checkWindow(a.canteenId, a.windowNumber, 0L);
            id = IdWorker.getId();
            jdbc.update("INSERT INTO merchant (id,canteen_id,name,window_number,contact,phone,employee_id,status,create_time,update_time) " +
                    "VALUES(?,?,?,?,?,?,?,1,NOW(),NOW())", id,a.canteenId,a.name,a.windowNumber,a.contact,a.phone,employee);
        } else {
            Map<String, Object> row = lock(id);
            if (row.get("account") != null || row.get("linked") != null) throw new CustomException("窗口已关联账号，请刷新后重试");
            updateWindow(id, a, employee);
        }
        jdbc.update("INSERT INTO employee (id,name,username,password,phone,sex,id_number,status,role,merchant_id,create_user,update_user,create_time,update_time) " +
                "VALUES(?,?,?,?,?,'','',1,'merchant',?,?,?,NOW(),NOW())", employee,a.contact,a.username,hash,a.phone,id,admin,admin);
        settings.getOrCreate(id);
        return R.success("已开通商家账号");
    }

    @PutMapping("/{id}")
    @Transactional
    public R<String> edit(@PathVariable Long id, @RequestBody Account a) {
        validateProfile(a);
        Long employee = account(id);
        updateWindow(id,a,employee);
        jdbc.update("UPDATE employee SET name=?,phone=?,update_user=?,update_time=NOW() WHERE id=? AND role='merchant'",
                a.contact,a.phone,BaseContext.getThreadLocal(),employee);
        return R.success("已更新商家资料");
    }

    @PutMapping("/{id}/password")
    @Transactional
    public R<String> reset(@PathVariable Long id, @RequestBody Account a) {
        String hash = password(a.password);
        jdbc.update("UPDATE employee SET password=?,update_user=?,update_time=NOW() WHERE id=? AND role='merchant'",
                hash,BaseContext.getThreadLocal(),account(id));
        OrderWebSocketHandler.disconnectMerchant(id);
        return R.success("密码已重置，请商家重新登录");
    }

    @PutMapping("/{id}/status")
    @Transactional
    public R<String> status(@PathVariable Long id, @RequestBody Account a) {
        Long employee = account(id);
        if (a.enabled == null) throw new CustomException("请选择账号状态");
        if (!a.enabled && jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE merchant_id=? AND status IN (2,3,4)", Integer.class,id)>0)
            throw new CustomException("请先处理完该窗口已付款的进行中订单");
        jdbc.update("UPDATE employee SET status=?,update_user=?,update_time=NOW() WHERE id=? AND role='merchant'",
                a.enabled ? 1 : 0,BaseContext.getThreadLocal(),employee);
        jdbc.update("UPDATE merchant SET status=IF(status=2,2,?),update_time=NOW() WHERE id=?",
                a.enabled && Boolean.TRUE.equals(a.open) ? 1 : 0,id);
        if (!a.enabled) OrderWebSocketHandler.disconnectMerchant(id);
        return R.success(a.enabled ? "商家账号已启用" : "商家账号已停用");
    }

    private Map<String,Object> lock(Long id) {
        List<Map<String,Object>> rows = jdbc.queryForList("SELECT m.employee_id linked,e.id account" + JOIN + " WHERE m.id=? FOR UPDATE",id);
        if (rows.size()!=1) throw new CustomException("未找到唯一的商家窗口");
        return rows.get(0);
    }

    private Long account(Long id) {
        Object employee = lock(id).get("account");
        if (employee==null) throw new CustomException("该窗口未绑定商家账号");
        return Long.valueOf(employee.toString());
    }

    private void updateWindow(Long id, Account a, Long employee) {
        Long canteen = jdbc.queryForObject("SELECT canteen_id FROM merchant WHERE id=?", Long.class,id);
        checkWindow(canteen,a.windowNumber,id);
        jdbc.update("UPDATE merchant SET name=?,window_number=?,contact=?,phone=?,employee_id=?,update_time=NOW() WHERE id=?",
                a.name,a.windowNumber,a.contact,a.phone,employee,id);
    }

    private void checkWindow(Long canteen, String number, Long id) {
        if (!jdbc.queryForList("SELECT id FROM merchant WHERE canteen_id=? AND window_number=? AND id<>? FOR UPDATE",Long.class,canteen,number,id).isEmpty())
            throw new CustomException("该食堂的窗口号已存在");
    }

    private String password(String value) {
        if (value==null || value.trim().length()<8 || value.length()>128) throw new CustomException("密码需为 8 至 128 位");
        return PasswordHash.encode(value);
    }

    private void validateProfile(Account a) {
        if (a.name==null || a.name.trim().isEmpty() || a.name.length()>50 ||
            a.windowNumber==null || a.windowNumber.trim().isEmpty() || a.windowNumber.length()>20 ||
            a.contact==null || a.contact.trim().isEmpty() || a.contact.length()>32 ||
            a.phone==null || !a.phone.matches("1[0-9]{10}"))
            throw new CustomException("请检查窗口名称、窗口号、联系人和 11 位手机号");
    }
}
