package com.chirptrail.push;

import com.chirptrail.common.JsonUtil;
import com.chirptrail.common.UserContext;

import javax.websocket.Session;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 实时推送中心（WebSocket）：维护在线连接、按角色/用户分组投递，并保存最近事件的环形队列用于断线重连补发。
 * 事件 JSON 统一结构：{"seq":递增序号, "type":事件类型, "time":"yyyy-MM-dd HH:mm:ss", "data":{...}}。
 */
public final class PushHub {
    private static final Logger log = Logger.getLogger(PushHub.class.getName());

    /** 事件序号：以毫秒时间戳起步并自增，保证进程内全局单调递增且重启后大于旧客户端保存的序号 */
    private static final AtomicLong SEQ = new AtomicLong(System.currentTimeMillis());
    private static final ConcurrentHashMap<Session, Client> CLIENTS = new ConcurrentHashMap<>();

    private static final ConcurrentLinkedDeque<Entry> ADMIN_BUF = new ConcurrentLinkedDeque<>();
    private static final ConcurrentLinkedDeque<Entry> ALL_BUF = new ConcurrentLinkedDeque<>();
    private static final ConcurrentHashMap<Long, ConcurrentLinkedDeque<Entry>> USER_BUF = new ConcurrentHashMap<>();

    private static final int BUFFER_MAX = 100;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "push-hub-sender");
        t.setDaemon(true);
        return t;
    });

    private static class Entry {
        final long seq;
        final String json;
        Entry(long seq, String json) { this.seq = seq; this.json = json; }
    }

    static class Client {
        final Session session;
        final UserContext.Principal principal;
        final Object lock = new Object();
        long lastDeliveredSeq;

        Client(Session session, UserContext.Principal principal) {
            this.session = session;
            this.principal = principal;
            this.lastDeliveredSeq = 0;
        }

        boolean isAdminGroup() {
            return principal != null && principal.isExpert();
        }
    }

    private PushHub() {}

    public static int onlineCount() { return CLIENTS.size(); }

    public static long currentSeq() { return SEQ.get(); }

    /** WebSocket 握手成功后注册连接，并按客户端上次收到的 since 序号补发漏收消息 */
    public static void onOpen(Session session, UserContext.Principal principal, long since) {
        Client c = new Client(session, principal);
        synchronized (c.lock) {
            c.lastDeliveredSeq = Math.max(0, since);
            if (since > 0) {
                TreeMap<Long, String> missed = new TreeMap<>();
                collectMissed(ALL_BUF, since, missed);
                if (c.isAdminGroup()) collectMissed(ADMIN_BUF, since, missed);
                collectMissed(USER_BUF.get(principal.id), since, missed);
                for (Map.Entry<Long, String> e : missed.entrySet()) {
                    rawSendLocked(c, e.getValue());
                    c.lastDeliveredSeq = Math.max(c.lastDeliveredSeq, e.getKey());
                }
            }
            CLIENTS.put(session, c);
            rawSendLocked(c, "{\"type\":\"connected\",\"time\":\"" + nowText() + "\",\"data\":{\"online\":" + CLIENTS.size() + "}}");
        }
    }

    private static void collectMissed(ConcurrentLinkedDeque<Entry> q, long since, TreeMap<Long, String> out) {
        if (q == null) return;
        for (Entry e : q) if (e.seq > since) out.put(e.seq, e.json);
    }

    public static void onClose(Session session) {
        CLIENTS.remove(session);
    }

    public static void pong(Session session) {
        Client c = CLIENTS.get(session);
        if (c == null) return;
        synchronized (c.lock) {
            try {
                if (session.isOpen()) session.getBasicRemote().sendText("pong");
            } catch (Exception ignored) { }
        }
    }

    // ------------------------------------------------------------------ 业务事件入口（异步发送，不阻塞业务请求）

    /** 新观测提交成功：推送给管理员/审核专家组（电脑管理端右下角弹窗提醒） */
    public static void pushObservationCreated(Map<String, Object> obs) {
        if (obs == null) return;
        String name = firstNonBlank(str(obs.get("proposedName")), str(obs.get("speciesName")), "待鉴定物种");
        String imageUrl = "";
        Object imgs = obs.get("images");
        if (imgs instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> m) {
            imageUrl = str(m.get("url"));
        }
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("id", num(obs.get("id")));
        data.put("obsNo", str(obs.get("obsNo")));
        data.put("name", name);
        data.put("category", str(obs.get("category")));
        data.put("regionName", str(obs.get("regionName")));
        data.put("userNickname", str(obs.get("userNickname")));
        data.put("imageUrl", imageUrl);
        data.put("createTime", nowText());
        long seq = SEQ.getAndIncrement();
        String json = envelope(seq, "observation.created", data);
        pushAdminOnly(seq, json);
    }

    /** 观测审核完成：推送给提交人本人（手机端实时弹窗），同时广播给审核组用于刷新角标 */
    public static void pushObservationAudited(long ownerUserId, long obsId, String status, String speciesName,
                                              String proposedName, String remark, int points, String auditorName) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("id", obsId);
        data.put("userId", ownerUserId);
        data.put("status", status);
        data.put("approved", "APPROVED".equals(status));
        data.put("speciesName", firstNonBlank(speciesName, proposedName, "观测物种"));
        data.put("proposedName", proposedName);
        data.put("remark", remark);
        data.put("points", points);
        data.put("auditorName", auditorName);
        data.put("time", nowText());
        long seq = SEQ.getAndIncrement();
        String json = envelope(seq, "observation.audited", data);
        Entry entry = new Entry(seq, json);
        EXEC.execute(() -> {
            bufferForUser(ownerUserId).addLast(entry);
            trim(bufferForUser(ownerUserId));
            for (Client c : CLIENTS.values()) {
                if (c.principal != null && c.principal.id == ownerUserId) deliver(c, entry);
            }
        });
        long seq2 = SEQ.getAndIncrement();
        String adminJson = envelope(seq2, "observation.audit-changed", data);
        pushAdminOnly(seq2, adminJson);
    }

    /** 新公告发布成功：全员广播（在线客户端实时弹窗） */
    public static void pushNoticeCreated(long id, String title, String type) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("id", id);
        data.put("title", title);
        data.put("noticeType", type);
        data.put("time", nowText());
        long seq = SEQ.getAndIncrement();
        String json = envelope(seq, "notice.created", data);
        Entry entry = new Entry(seq, json);
        EXEC.execute(() -> {
            ALL_BUF.addLast(entry);
            trim(ALL_BUF);
            for (Client c : CLIENTS.values()) deliver(c, entry);
        });
    }

    // ------------------------------------------------------------------ 内部工具

    private static void pushAdminOnly(long seq, String json) {
        Entry entry = new Entry(seq, json);
        EXEC.execute(() -> {
            ADMIN_BUF.addLast(entry);
            trim(ADMIN_BUF);
            for (Client c : CLIENTS.values()) {
                if (c.isAdminGroup()) deliver(c, entry);
            }
        });
    }

    private static void deliver(Client c, Entry entry) {
        synchronized (c.lock) {
            if (entry.seq <= c.lastDeliveredSeq) return;
            if (!c.session.isOpen()) return;
            rawSendLocked(c, entry.json);
            c.lastDeliveredSeq = entry.seq;
        }
    }

    private static void rawSendLocked(Client c, String payload) {
        try {
            if (c.session.isOpen()) c.session.getBasicRemote().sendText(payload);
        } catch (IOException e) {
            log.log(Level.WARNING, "WebSocket 推送发送失败: " + e.getMessage());
            try { c.session.close(); } catch (Exception ignored) { }
        }
    }

    private static ConcurrentLinkedDeque<Entry> bufferForUser(long userId) {
        return USER_BUF.computeIfAbsent(userId, k -> new ConcurrentLinkedDeque<>());
    }

    private static void trim(ConcurrentLinkedDeque<Entry> q) {
        while (q.size() > BUFFER_MAX) q.pollFirst();
    }

    private static String envelope(long seq, String type, Object data) {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("seq", seq);
        m.put("type", type);
        m.put("time", nowText());
        m.put("data", data);
        return JsonUtil.toJson(m);
    }

    private static String nowText() { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()); }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }

    private static long num(Object o) { return o instanceof Number n ? n.longValue() : 0L; }

    private static String firstNonBlank(String... vals) {
        for (String v : vals) if (v != null && !v.isBlank()) return v;
        return "";
    }

    /** 供调试与自检接口读取当前在线概况 */
    public static List<Map<String, Object>> snapshotClients() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Client c : CLIENTS.values()) {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("userId", c.principal.id);
            m.put("username", c.principal.username);
            m.put("role", c.principal.role);
            m.put("adminGroup", c.isAdminGroup());
            m.put("open", c.session.isOpen());
            out.add(m);
        }
        return out;
    }
}
