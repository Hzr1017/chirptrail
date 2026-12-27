package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.dto.ActivityForm;
import com.chirptrail.framework.Router;
import com.chirptrail.service.ActivityService;

/** 观测活动接口：活动维护、报名、取消、签到、名单 */
public final class ActivityController {
    private ActivityController() {}

    public static void register(Router r) {
        r.get("/api/activity/page", "EXPERT,ADMIN", null, null, ctx ->
                ActivityService.page(ctx.q("keyword"), ctx.q("status"), ctx.page(), ctx.size()));

        r.get("/api/activity/list", "LOGIN", null, null, ctx -> ActivityService.listForUser(ctx.uid(), ctx.q("status")));

        r.get("/api/activity/{id}", "LOGIN", null, null, ctx -> ActivityService.detail(ctx.pathLong("id"), ctx.uid()));

        r.post("/api/activity", "EXPERT,ADMIN", "观测活动", "发布活动", ctx -> {
            long id = ActivityService.create(ctx.body(ActivityForm.class), ctx.uid());
            return Result.ok("活动已保存", id);
        });

        r.put("/api/activity/{id}", "EXPERT,ADMIN", "观测活动", "编辑活动", ctx -> {
            ActivityService.update(ctx.pathLong("id"), ctx.body(ActivityForm.class));
            return "保存成功";
        });

        r.put("/api/activity/{id}/status", "EXPERT,ADMIN", "观测活动", "变更活动状态", ctx -> {
            ActivityService.updateStatus(ctx.pathLong("id"), ctx.str("status"));
            return "活动状态已更新";
        });

        r.delete("/api/activity/{id}", "ADMIN", "观测活动", "删除活动", ctx -> {
            ActivityService.delete(ctx.pathLong("id"));
            return "删除成功";
        });

        r.post("/api/activity/{id}/signup", "LOGIN", null, null, ctx ->
                ActivityService.signup(ctx.pathLong("id"), ctx.uid(), ctx.str("remark")));

        r.delete("/api/activity/{id}/signup", "LOGIN", null, null, ctx ->
                ActivityService.cancelSignup(ctx.pathLong("id"), ctx.uid()));

        r.put("/api/activity/{id}/checkin", "LOGIN", null, null, ctx ->
                ActivityService.checkin(ctx.pathLong("id"), ctx.uid()));

        r.get("/api/activity/{id}/signups", "EXPERT,ADMIN", null, null, ctx ->
                ActivityService.signups(ctx.pathLong("id"), ctx.page(), ctx.size()));
    }
}
