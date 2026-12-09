package com.java_project.reggie.coupons;

import com.java_project.reggie.common.R;
import org.springframework.web.bind.annotation.*;
import java.util.*;

import static com.java_project.reggie.coupons.CouponModels.*;

@RestController
@RequestMapping("/marketing/coupons")
public class CouponMarketingController {
    private final CouponCampaignService campaigns;
    private final CouponStudentService students;
    private final CouponStats stats;

    CouponMarketingController(CouponCampaignService campaigns, CouponStudentService students, CouponStats stats) {
        this.campaigns = campaigns;
        this.students = students;
        this.stats = stats;
    }

    @GetMapping
    public R<Page<Campaign>> list(@RequestParam(defaultValue="") String q, @RequestParam(required=false) String issuer,
        @RequestParam(required=false) String method, @RequestParam(required=false) String state,
        @RequestParam(required=false) Long merchant, @RequestParam(defaultValue="1") int page,
        @RequestParam(defaultValue="15") int size) {
        return R.success(campaigns.list(q,issuer,method,state,merchant,page,size));
    }

    @GetMapping("/{id}")
    public R<Campaign> detail(@PathVariable long id) { return R.success(campaigns.detail(id)); }

    @PostMapping
    public R<Campaign> create(@RequestBody Draft draft) { return R.success(campaigns.create(draft)); }

    @PutMapping("/{id}")
    public R<Campaign> edit(@PathVariable long id,@RequestBody Draft draft) { return R.success(campaigns.edit(id,draft)); }

    @PostMapping("/{id}/action")
    public R<Campaign> change(@PathVariable long id,@RequestBody Action action) { return R.success(campaigns.change(id,action)); }

    @PostMapping("/{id}/grant")
    public R<Ticket> grant(@PathVariable long id,@RequestBody Issue issue) { return R.success(students.grant(id,issue)); }

    @GetMapping("/{id}/history")
    public R<Page<Map<String,Object>>> history(@PathVariable long id,@RequestParam String kind,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="15") int size) {
        return R.success(campaigns.history(id,kind,page,size));
    }

    @GetMapping("/catalog")
    public R<List<Map<String,Object>>> catalog(@RequestParam String kind,@RequestParam(defaultValue="") String q,
        @RequestParam(required=false) Long merchant,@RequestParam(required=false) Long canteen) {
        return R.success(campaigns.catalog(kind,q,merchant,canteen));
    }

    @GetMapping("/stats")
    public R<Map<String,Object>> stats() { return R.success(stats.overview()); }
}
