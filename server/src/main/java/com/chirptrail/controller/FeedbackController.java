package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.framework.Router;
import com.chirptrail.service.FeedbackService;

/** 评价反馈接口：用户提交与查看，后台回复与统计 */
public final class FeedbackController {
    private FeedbackController() {}

    public static void register(Router r) {
        r.post("/api/feedback", "LOGIN", null, null, ctx -> {
            long id = FeedbackService.submit(ctx.uid(), ctx.strOr("type", "EVAL"), ctx.intOrNull("rating"), ctx.str("content"));
            return Result.ok("感谢您的反馈，我们会认真处理", id);
        });

        r.get("/api/feedback/my", "LOGIN", null, null, ctx -> FeedbackService.my(ctx.uid()));

        r.get("/api/feedback/page", "EXPERT,ADMIN", null, null, ctx ->
                FeedbackService.page(ctx.qInt("status", -1) < 0 ? null : ctx.qInt("status", -1), ctx.q("type"), ctx.page(), ctx.size()));

        r.get("/api/feedback/stats", "EXPERT,ADMIN", null, null, ctx -> FeedbackService.stats());

        r.post("/api/feedback/{id}/reply", "EXPERT,ADMIN", "评价反馈", "回复反馈", ctx -> {
            FeedbackService.reply(ctx.pathLong("id"), ctx.str("reply"), ctx.uid());
            return "回复成功";
        });

        r.delete("/api/feedback/{id}", "ADMIN", "评价反馈", "删除反馈", ctx -> {
            FeedbackService.delete(ctx.pathLong("id"));
            return "删除成功";
        });
    }
}
