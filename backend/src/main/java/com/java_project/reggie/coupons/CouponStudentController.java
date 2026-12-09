package com.java_project.reggie.coupons;

import com.java_project.reggie.common.R;
import com.java_project.reggie.service.OrderService;
import org.springframework.web.bind.annotation.*;
import java.util.*;

import static com.java_project.reggie.coupons.CouponModels.*;

@RestController
@RequestMapping("/student/coupons")
public class CouponStudentController {
    private final CouponStudentService coupons;
    private final OrderService orders;

    CouponStudentController(CouponStudentService coupons, OrderService orders) {
        this.coupons = coupons;
        this.orders = orders;
    }

    @GetMapping("/center")
    public R<Page<Campaign>> center(@RequestParam(defaultValue="all") String tab,@RequestParam(required=false) Long merchant,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="12") int size) {
        return R.success(coupons.center(tab,merchant,page,size));
    }

    @GetMapping("/window/{merchant}")
    public R<List<Campaign>> window(@PathVariable long merchant) { return R.success(coupons.atWindow(merchant)); }

    @GetMapping("/pack")
    public R<Page<Ticket>> pack(@RequestParam(defaultValue="available") String state,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="12") int size) {
        return R.success(coupons.pack(state,page,size));
    }

    @PostMapping("/{id}/claim")
    public R<Ticket> claim(@PathVariable long id,@RequestBody Issue input) {
        return R.success(coupons.claim(id,input.getRequestKey()));
    }

    @GetMapping("/tickets/{id}/history")
    public R<List<Map<String,Object>>> history(@PathVariable long id) { return R.success(coupons.useHistory(id)); }

    @PostMapping("/quote")
    public R<Quote> quote(@RequestBody Selection selection) { return R.success(orders.quoteCoupons(selection)); }
}
