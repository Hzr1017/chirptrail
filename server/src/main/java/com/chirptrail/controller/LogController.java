package com.chirptrail.controller;

import com.chirptrail.dao.LogDao;
import com.chirptrail.framework.Router;

import java.util.LinkedHashMap;
import java.util.Map;

/** 日志接口（管理员）：操作日志、登录日志与当日汇总 */
public final class LogController {
    private LogController() {}

    public static void register(Router r) {
        r.get("/api/log/oper", "ADMIN", null, null, ctx ->
                LogDao.pageOper(ctx.q("keyword"), ctx.q("module"), ctx.qInt("status", -1) < 0 ? null : ctx.qInt("status", -1), ctx.page(), ctx.size()));

        r.get("/api/log/login", "ADMIN", null, null, ctx ->
                LogDao.pageLogin(ctx.q("keyword"), ctx.qInt("status", -1) < 0 ? null : ctx.qInt("status", -1), ctx.page(), ctx.size()));

        r.get("/api/log/summary", "ADMIN", null, null, ctx -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("operToday", LogDao.countOperToday());
            m.put("loginToday", LogDao.countLoginToday());
            m.put("operTotal", com.chirptrail.config.Db.count("select count(*) from sys_log"));
            m.put("loginTotal", com.chirptrail.config.Db.count("select count(*) from login_log"));
            return m;
        });
    }
}
