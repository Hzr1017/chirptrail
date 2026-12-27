package com.chirptrail.controller;

import com.chirptrail.framework.Router;
import com.chirptrail.service.StatsService;

/** 数据统计与大屏接口：概览、趋势、类群、区域、排行、时段分布、AI 准确率、运行监控 */
public final class StatsController {
    private StatsController() {}

    public static void register(Router r) {
        r.get("/api/stats/overview", "LOGIN", null, null, ctx -> StatsService.overview());
        r.get("/api/stats/trend", "LOGIN", null, null, ctx -> StatsService.trend(ctx.qInt("months", 12)));
        r.get("/api/stats/status", "LOGIN", null, null, ctx -> StatsService.status());
        r.get("/api/stats/category", "LOGIN", null, null, ctx -> StatsService.category());
        r.get("/api/stats/region", "LOGIN", null, null, ctx -> StatsService.region());
        r.get("/api/stats/top-species", "LOGIN", null, null, ctx -> StatsService.topSpecies(ctx.qInt("limit", 10)));
        r.get("/api/stats/top-users", "LOGIN", null, null, ctx -> StatsService.topUsers(ctx.qInt("limit", 10)));
        r.get("/api/stats/hour-dist", "LOGIN", null, null, ctx -> StatsService.hourDist());
        r.get("/api/stats/auditor-rank", "LOGIN", null, null, ctx -> StatsService.auditorRank(ctx.qInt("limit", 8)));
        r.get("/api/stats/recent", "LOGIN", null, null, ctx -> StatsService.recent(ctx.qInt("limit", 12)));
        r.get("/api/stats/ai-acc", "LOGIN", null, null, ctx -> StatsService.aiAcc());
        r.get("/api/stats/monitor", "ADMIN", null, null, ctx -> StatsService.monitor());
        r.get("/api/stats/dashboard", "LOGIN", null, null, ctx -> StatsService.dashboard());
    }
}
