package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.framework.Router;
import com.chirptrail.service.RegionService;

/** 观测区域接口 */
public final class RegionController {
    private RegionController() {}

    public static void register(Router r) {
        r.get("/api/region/list", "LOGIN", null, null, ctx -> RegionService.list());
        r.get("/api/region/enabled", "LOGIN", null, null, ctx -> RegionService.enabled());

        r.post("/api/region", "ADMIN", "区域管理", "新增区域", ctx -> {
            long id = RegionService.create(ctx.str("name"), ctx.str("areaType"), ctx.dbl("lng"), ctx.dbl("lat"), ctx.intOrNull("radius"), ctx.str("description"));
            return Result.ok("新增成功", id);
        });

        r.put("/api/region/{id}", "ADMIN", "区域管理", "编辑区域", ctx -> {
            RegionService.update(ctx.pathLong("id"), ctx.str("name"), ctx.str("areaType"), ctx.dbl("lng"), ctx.dbl("lat"),
                    ctx.intOrNull("radius"), ctx.str("description"), ctx.intOrNull("status"));
            return "保存成功";
        });

        r.delete("/api/region/{id}", "ADMIN", "区域管理", "删除区域", ctx -> {
            RegionService.delete(ctx.pathLong("id"));
            return "删除成功";
        });
    }
}
