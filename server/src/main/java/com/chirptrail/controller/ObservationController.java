package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.dto.ObservationForm;
import com.chirptrail.framework.Router;
import com.chirptrail.service.ObservationService;

import java.nio.charset.StandardCharsets;

/** 观测记录接口：上报、修改、撤回、我的记录、审核列表、详情与导出 */
public final class ObservationController {
    private ObservationController() {}

    public static void register(Router r) {
        r.get("/api/observation/my", "LOGIN", null, null, ctx ->
                ObservationService.myPage(ctx.uid(), ctx.q("status"), ctx.page(), ctx.size()));

        r.get("/api/observation/my/stats", "LOGIN", null, null, ctx -> ObservationService.myStats(ctx.uid()));

        r.get("/api/observation/recent", "LOGIN", null, null, ctx -> ObservationService.recentApproved(ctx.qInt("limit", 8)));

        r.get("/api/observation/admin-page", "EXPERT,ADMIN", null, null, ctx ->
                ObservationService.adminPage(ctx.q("keyword"), ctx.q("status"), ctx.q("category"),
                        ctx.qLong("regionId", 0) <= 0 ? null : ctx.qLong("regionId", 0), ctx.q("risk"),
                        ctx.q("startDate"), ctx.q("endDate"), ctx.page(), ctx.size()));

        r.get("/api/observation/export", "EXPERT,ADMIN", null, null, ctx -> {
            String csv = ObservationService.exportCsv(ctx.q("keyword"), ctx.q("status"), ctx.q("category"),
                    ctx.qLong("regionId", 0) <= 0 ? null : ctx.qLong("regionId", 0), ctx.q("startDate"), ctx.q("endDate"));
            return ctx.download("观测记录导出.csv", "text/csv;charset=UTF-8", csv.getBytes(StandardCharsets.UTF_8));
        });

        r.post("/api/observation", "LOGIN", "观测记录", "提交观测", ctx -> {
            ObservationForm f = ctx.body(ObservationForm.class);
            return Result.ok("观测记录已提交，等待审核", ObservationService.submit(ctx.uid(), f));
        });

        r.put("/api/observation/{id}", "LOGIN", "观测记录", "修改观测", ctx -> {
            ObservationForm f = ctx.body(ObservationForm.class);
            ObservationService.update(ctx.pathLong("id"), ctx.uid(), f);
            return "修改成功，已重新提交审核";
        });

        r.delete("/api/observation/{id}", "LOGIN", "观测记录", "撤回观测", ctx -> {
            ObservationService.delete(ctx.pathLong("id"), ctx.uid());
            return "已撤回该条观测记录";
        });

        r.get("/api/observation/{id}", "LOGIN", null, null, ctx ->
                ObservationService.detail(ctx.pathLong("id"), ctx.uid(), ctx.isExpert()));
    }
}
