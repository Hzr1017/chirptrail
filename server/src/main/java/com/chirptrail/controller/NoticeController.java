package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.framework.Router;
import com.chirptrail.service.NoticeService;

/** 公告管理接口（管理员） */
public final class NoticeController {
    private NoticeController() {}

    public static void register(Router r) {
        r.get("/api/notice/page", "EXPERT,ADMIN", null, null, ctx ->
                NoticeService.page(ctx.q("keyword"), ctx.qInt("status", -1) < 0 ? null : ctx.qInt("status", -1), ctx.q("type"), ctx.page(), ctx.size()));

        r.get("/api/notice/{id}", "EXPERT,ADMIN", null, null, ctx -> NoticeService.detail(ctx.pathLong("id"), true));

        r.post("/api/notice", "ADMIN", "公告管理", "发布公告", ctx -> {
            long id = NoticeService.create(ctx.str("title"), ctx.str("content"), ctx.strOr("type", "ANNOUNCE"),
                    ctx.intOrNull("status"), ctx.intOrNull("top"), ctx.uid());
            return Result.ok("公告已保存", id);
        });

        r.put("/api/notice/{id}", "ADMIN", "公告管理", "编辑公告", ctx -> {
            NoticeService.update(ctx.pathLong("id"), ctx.str("title"), ctx.str("content"), ctx.strOr("type", "ANNOUNCE"),
                    ctx.intOrNull("status"), ctx.intOrNull("top"));
            return "保存成功";
        });

        r.delete("/api/notice/{id}", "ADMIN", "公告管理", "删除公告", ctx -> {
            NoticeService.delete(ctx.pathLong("id"));
            return "删除成功";
        });
    }
}
