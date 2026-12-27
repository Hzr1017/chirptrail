package com.chirptrail.controller;

import com.chirptrail.common.Result;
import com.chirptrail.framework.Router;
import com.chirptrail.service.AuditService;

import java.util.List;

/** 审核接口（专家 / 管理员）：待审队列、单条审核、批量审核、审核日志 */
public final class AuditController {
    private AuditController() {}

    public static void register(Router r) {
        r.get("/api/audit/queue", "EXPERT,ADMIN", null, null, ctx ->
                AuditService.queue(ctx.q("keyword"), ctx.q("category"),
                        ctx.qLong("regionId", 0) <= 0 ? null : ctx.qLong("regionId", 0), ctx.q("risk"), ctx.page(), ctx.size()));

        r.post("/api/audit/batch", "EXPERT,ADMIN", "审核", "批量审核", ctx -> {
            List<Long> ids = ctx.longList("ids");
            return AuditService.batchAudit(ids, ctx.str("action"), ctx.str("remark"), ctx.uid());
        });

        r.post("/api/audit/{id}", "EXPERT,ADMIN", "审核", "审核观测", ctx -> {
            Long speciesId = ctx.longOrNull("speciesId");
            Integer version = ctx.intOrNull("version");
            return AuditService.audit(ctx.pathLong("id"), ctx.str("action"), speciesId, ctx.str("remark"), version, ctx.uid());
        });

        r.get("/api/audit/logs", "EXPERT,ADMIN", null, null, ctx ->
                AuditService.logs(ctx.uid(), ctx.q("action"), ctx.page(), ctx.size()));
    }
}
