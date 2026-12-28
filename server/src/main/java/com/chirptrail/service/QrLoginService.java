package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.JwtUtil;
import com.chirptrail.common.StrUtil;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 手机扫码登录电脑网页端：票据制（票据不含账号密码，120 秒有效，确认后一次性消费）。
 * 流程：电脑 POST /api/auth/qr/ticket 生成票据并展示二维码
 *      → 手机扫码后 POST /api/auth/qr/scan 标记已扫，再 POST /api/auth/qr/confirm 确认授权
 *      → 电脑轮询 GET /api/auth/qr/status 拿到新签发的电脑端 JWT 与用户信息完成登录。
 */
public final class QrLoginService {

    private static final long TTL_MS = 120_000L;
    private static final ConcurrentHashMap<String, Ticket> TICKETS = new ConcurrentHashMap<>();

    private static class Ticket {
        String ticket;
        long createdAt;
        long expireAt;
        String status = "PENDING"; // PENDING -> SCANNED -> CONFIRMED（消费后从 Map 移除）
        long userId;
    }

    private QrLoginService() {}

    private static synchronized void purgeExpired() {
        long now = System.currentTimeMillis();
        TICKETS.entrySet().removeIf(e -> e.getValue().expireAt < now);
    }

    public static Map<String, Object> createTicket() {
        purgeExpired();
        Ticket t = new Ticket();
        t.ticket = UUID.randomUUID().toString().replace("-", "");
        t.createdAt = System.currentTimeMillis();
        t.expireAt = t.createdAt + TTL_MS;
        TICKETS.put(t.ticket, t);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ticket", t.ticket);
        out.put("qrContent", "{\"t\":\"login\",\"ticket\":\"" + t.ticket + "\"}");
        out.put("expiresIn", TTL_MS / 1000);
        out.put("expireAt", t.expireAt);
        return out;
    }

    public static Map<String, Object> scan(String ticketStr) {
        Ticket t = getValid(ticketStr);
        if ("PENDING".equals(t.status)) t.status = "SCANNED";
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", t.status);
        return out;
    }

    public static Map<String, Object> confirm(String ticketStr, long uid) {
        Ticket t = getValid(ticketStr);
        if ("CONFIRMED".equals(t.status)) throw new BizException(409, "该二维码已被确认");
        Map<String, Object> u = AuthService.me(uid);
        if (u == null) throw new BizException(401, "当前登录状态无效");
        synchronized (t) {
            t.status = "CONFIRMED";
            t.userId = uid;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("confirmed", true);
        out.put("nickname", String.valueOf(u.get("nickname") == null ? u.get("username") : u.get("nickname")));
        return out;
    }

    /** 电脑端轮询；CONFIRMED 时一次性返回登录凭据并销毁票据 */
    public static Map<String, Object> status(String ticketStr, String ip, String ua) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (StrUtil.isBlank(ticketStr)) { out.put("status", "EXPIRED"); return out; }
        Ticket t = TICKETS.get(ticketStr);
        if (t == null) { out.put("status", "EXPIRED"); return out; }
        if (t.expireAt < System.currentTimeMillis()) {
            TICKETS.remove(t.ticket, t);
            out.put("status", "EXPIRED");
            return out;
        }
        if ("CONFIRMED".equals(t.status)) {
            synchronized (t) {
                if (!TICKETS.remove(t.ticket, t)) {
                    // 已被其他轮询线程消费
                    out.put("status", "CONSUMED");
                    return out;
                }
            }
            Map<String, Object> u = AuthService.me(t.userId);
            String username = String.valueOf(u.get("username"));
            String role = String.valueOf(u.get("role"));
            String token = JwtUtil.create(t.userId, username, role);
            try {
                LogService.login(t.userId, username, ip, ua, LogService.browser(ua), LogService.os(ua), true, "手机扫码登录");
            } catch (Exception ignored) { }
            Map<String, Object> authData = new LinkedHashMap<>();
            authData.put("token", token);
            authData.put("user", u);
            out.put("status", "CONFIRMED");
            out.put("auth", authData);
            return out;
        }
        out.put("status", t.status);
        out.put("remainSeconds", Math.max(0, (t.expireAt - System.currentTimeMillis()) / 1000));
        return out;
    }

    private static Ticket getValid(String ticketStr) {
        if (StrUtil.isBlank(ticketStr)) throw new BizException(400, "二维码票据不能为空");
        Ticket t = TICKETS.get(ticketStr.trim());
        if (t == null || t.expireAt < System.currentTimeMillis()) {
            if (t != null) TICKETS.remove(t.ticket, t);
            throw new BizException(410, "二维码已过期，请刷新后重新扫码");
        }
        return t;
    }
}
