package com.chirptrail.ws;

import com.chirptrail.common.JwtUtil;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.UserContext;
import com.chirptrail.push.PushHub;

import javax.websocket.CloseReason;
import javax.websocket.EndpointConfig;
import javax.websocket.OnClose;
import javax.websocket.OnError;
import javax.websocket.OnMessage;
import javax.websocket.OnOpen;
import javax.websocket.Session;
import javax.websocket.server.ServerEndpoint;
import java.util.List;
import java.util.Map;

/**
 * 手机端与电脑端共用的实时推送通道：ws://<host>:8080/ws/push?token=<JWT>&since=<上次序号>
 * 鉴权：复用系统 JWT（同时支持 Header Sec-WebSocket-Protocol 或查询参数 token）。
 */
@ServerEndpoint("/ws/push")
public class PushSocket {

    @OnOpen
    public void onOpen(Session session, EndpointConfig config) throws Exception {
        session.setMaxIdleTimeout(180000L);
        String token = firstParam(session, "token");
        String sinceStr = firstParam(session, "since");
        if (StrUtil.isBlank(token)) {
            // 兜底：部分客户端把子协议放在 Sec-WebSocket-Protocol 头里（如 "bearer,<token>"）
            Object rawHeaders = session.getUserProperties().get("javax.websocket.http.headers");
            if (rawHeaders instanceof Map<?, ?> hm && hm.get("Sec-WebSocket-Protocol") instanceof List<?> hl && !hl.isEmpty()) {
                token = String.valueOf(hl.get(0));
            }
        }
        UserContext.Principal p = JwtUtil.parse(token);
        if (p == null) {
            session.close(new CloseReason(CloseReason.CloseCodes.VIOLATED_POLICY, "invalid token"));
            return;
        }
        long since = 0;
        try { if (StrUtil.isBlank(sinceStr) == false) since = Long.parseLong(sinceStr.trim()); } catch (NumberFormatException ignored) { }
        PushHub.onOpen(session, p, since);
    }

    @OnMessage
    public void onMessage(String message, Session session) {
        if ("ping".equalsIgnoreCase(message)) PushHub.pong(session);
    }

    @OnClose
    public void onClose(Session session) {
        PushHub.onClose(session);
    }

    @OnError
    public void onError(Session session, Throwable error) {
        if (session != null) PushHub.onClose(session);
    }

    private static String firstParam(Session session, String key) {
        Map<String, List<String>> map = session.getRequestParameterMap();
        if (map == null) return "";
        List<String> v = map.get(key);
        return (v == null || v.isEmpty()) ? "" : v.get(0);
    }
}
