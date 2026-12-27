package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 操作日志 sys_log 与登录日志 login_log 的数据访问 */
public final class LogDao {
    private LogDao() {}

    public static void insertOper(Long userId, String username, String module, String action, String method, String url, String ip, int costMs, boolean ok, String error) {
        Db.update("insert into sys_log (user_id, username, module, action, method, url, ip, cost_ms, status, error_msg) values (?,?,?,?,?,?,?,?,?,?)",
                userId, username, module, action, method, url, ip, costMs, ok ? 1 : 0, error == null ? "" : error);
    }

    public static void insertLogin(Long userId, String username, String ip, String ua, String browser, String os, boolean ok, String msg) {
        Db.update("insert into login_log (user_id, username, ip, user_agent, browser, os, status, msg) values (?,?,?,?,?,?,?,?)",
                userId, username, ip, ua, browser, os, ok ? 1 : 0, msg);
    }

    public static PageResult<Map<String, Object>> pageOper(String keyword, String module, Integer status, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) { where.append(" and (username like ? or action like ? or url like ?)"); String k = "%" + keyword.trim() + "%"; args.add(k); args.add(k); args.add(k); }
        if (module != null && !module.isBlank()) { where.append(" and module=?"); args.add(module); }
        if (status != null) { where.append(" and status=?"); args.add(status); }
        long total = Db.count("select count(*) from sys_log" + where, args.toArray());
        args.add((page - 1) * size);
        args.add(size);
        List<Map<String, Object>> rows = Db.query("select id, user_id as userId, username, module, action, method, url, ip, cost_ms as costMs, status, error_msg as errorMsg, create_time as createTime from sys_log"
                + where + " order by id desc limit ?,?", args.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static PageResult<Map<String, Object>> pageLogin(String keyword, Integer status, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) { where.append(" and (username like ? or ip like ?)"); String k = "%" + keyword.trim() + "%"; args.add(k); args.add(k); }
        if (status != null) { where.append(" and status=?"); args.add(status); }
        long total = Db.count("select count(*) from login_log" + where, args.toArray());
        args.add((page - 1) * size);
        args.add(size);
        List<Map<String, Object>> rows = Db.query("select id, user_id as userId, username, ip, browser, os, status, msg, create_time as createTime from login_log"
                + where + " order by id desc limit ?,?", args.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static long countOperToday() { return Db.count("select count(*) from sys_log where date(create_time)=curdate()"); }
    public static long countLoginToday() { return Db.count("select count(*) from login_log where date(create_time)=curdate()"); }
}
