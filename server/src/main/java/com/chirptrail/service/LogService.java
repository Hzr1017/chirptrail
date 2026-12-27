package com.chirptrail.service;

import com.chirptrail.dao.LogDao;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 日志服务：操作日志与登录日志采用异步单线程写入，避免日志落库拖慢业务响应。
 */
public final class LogService {
    private LogService() {}

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "chirptrail-log");
        t.setDaemon(true);
        return t;
    });

    public static void operAsync(Long userId, String username, String module, String action, String method, String url, String ip, int costMs, boolean ok, String error) {
        POOL.submit(() -> {
            try {
                LogDao.insertOper(userId, username == null ? "" : username, module, action, method, url, ip, costMs, ok, error);
            } catch (Exception ignored) { }
        });
    }

    public static void login(Long userId, String username, String ip, String ua, String browser, String os, boolean ok, String msg) {
        POOL.submit(() -> {
            try {
                LogDao.insertLogin(userId, username == null ? "" : username, ip, ua, browser, os, ok, msg);
            } catch (Exception ignored) { }
        });
    }

    public static void shutdown() {
        POOL.shutdown();
        try { POOL.awaitTermination(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
    }

    /** 从 User-Agent 中粗略解析浏览器名称 */
    public static String browser(String ua) {
        if (ua == null) return "";
        if (ua.contains("MicroMessenger")) return "MicroMessenger";
        if (ua.contains("Edg/")) return "Edge";
        if (ua.contains("Chrome/")) return "Chrome";
        if (ua.contains("Firefox/")) return "Firefox";
        if (ua.contains("Safari/")) return "Safari";
        return "Other";
    }

    /** 从 User-Agent 中粗略解析操作系统 */
    public static String os(String ua) {
        if (ua == null) return "";
        if (ua.contains("Windows")) return "Windows";
        if (ua.contains("Android")) return "Android";
        if (ua.contains("iPhone") || ua.contains("iPad")) return "iOS";
        if (ua.contains("Mac OS X")) return "macOS";
        if (ua.contains("Linux")) return "Linux";
        return "Other";
    }
}
