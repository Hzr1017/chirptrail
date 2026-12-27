package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.dto.SpeciesForm;
import com.chirptrail.framework.Router;
import com.chirptrail.service.SpeciesService;

/** 物种图鉴接口：分页检索、详情、收藏、后台维护 */
public final class SpeciesController {
    private SpeciesController() {}

    public static void register(Router r) {
        r.get("/api/species/page", "LOGIN", null, null, ctx ->
                SpeciesService.page(ctx.q("keyword"), ctx.q("category"), ctx.q("rarity"),
                        ctx.qInt("status", -1) < 0 ? null : ctx.qInt("status", -1), ctx.page(), ctx.size()));

        r.get("/api/species/list", "LOGIN", null, null, ctx -> SpeciesService.list(ctx.q("category")));

        r.get("/api/species/category-stats", "LOGIN", null, null, ctx -> SpeciesService.categoryStats());

        r.get("/api/species/favorites/mine", "LOGIN", null, null, ctx -> SpeciesService.favorites(ctx.uid()));

        r.get("/api/species/{id}", "LOGIN", null, null, ctx -> SpeciesService.detail(ctx.pathLong("id"), ctx.uid()));

        r.post("/api/species/{id}/favorite", "LOGIN", null, null, ctx -> {
            boolean fav = SpeciesService.toggleFavorite(ctx.uid(), ctx.pathLong("id"));
            return Result.ok(fav ? "已收藏" : "已取消收藏", fav);
        });

        r.post("/api/species", "EXPERT,ADMIN", "物种图鉴", "新增物种", ctx -> {
            long id = SpeciesService.create(ctx.body(SpeciesForm.class), ctx.uid());
            return Result.ok("新增成功", id);
        });

        r.put("/api/species/{id}", "EXPERT,ADMIN", "物种图鉴", "编辑物种", ctx -> {
            SpeciesService.update(ctx.pathLong("id"), ctx.body(SpeciesForm.class));
            return "保存成功";
        });

        r.put("/api/species/{id}/status", "EXPERT,ADMIN", "物种图鉴", "上下架物种", ctx -> {
            SpeciesService.updateStatus(ctx.pathLong("id"), ctx.intVal("status", 1));
            return "状态已更新";
        });

        r.put("/api/species/{id}/cover", "EXPERT,ADMIN", "物种图鉴", "设置物种封面", ctx -> {
            SpeciesService.setCover(ctx.pathLong("id"), ctx.str("url"));
            return "封面已更新";
        });

        r.delete("/api/species/{id}", "ADMIN", "物种图鉴", "删除物种", ctx -> {
            SpeciesService.delete(ctx.pathLong("id"));
            return "删除成功";
        });
    }
}
