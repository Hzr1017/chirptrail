package com.chirptrail.controller;

import com.chirptrail.framework.Router;
import com.chirptrail.service.ChatService;

/** AI 智能问答接口：会话、消息、反馈（PC 端与移动端共用） */
public final class ChatController {
    private ChatController() {}

    public static void register(Router r) {
        r.post("/api/chat/send", "LOGIN", null, null, ctx ->
                ChatService.send(ctx.uid(), ctx.longOrNull("sessionId"), ctx.str("message"), ctx.strOr("scene", "GUIDE"), ctx.isExpert()));

        r.get("/api/chat/sessions", "LOGIN", null, null, ctx -> ChatService.sessions(ctx.uid()));

        r.get("/api/chat/messages", "LOGIN", null, null, ctx -> ChatService.messages(ctx.uid(), ctx.qLong("sessionId", 0)));

        r.delete("/api/chat/sessions/{id}", "LOGIN", null, null, ctx -> {
            ChatService.deleteSession(ctx.uid(), ctx.pathLong("id"));
            return "会话已删除";
        });

        r.post("/api/chat/messages/{id}/feedback", "LOGIN", null, null, ctx -> {
            int f = ChatService.feedback(ctx.uid(), ctx.pathLong("id"), ctx.intVal("feedback", 1));
            return f >= 0 ? "感谢您的反馈" : "已取消评价";
        });
    }
}
