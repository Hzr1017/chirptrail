package com.chirptrail.dao;

import com.chirptrail.config.Db;

import java.util.List;
import java.util.Map;

/** AI 会话表 ai_chat_session 与消息表 ai_chat_message 的数据访问 */
public final class ChatDao {
    private ChatDao() {}

    public static long insertSession(long userId, String title, String scene) {
        return Db.insert("insert into ai_chat_session (user_id, title, scene, message_count) values (?,?,?,0)", userId, title, scene);
    }

    public static Map<String, Object> findSession(long id) {
        return Db.one("select id, user_id as userId, title, scene, message_count as messageCount, create_time as createTime, update_time as updateTime from ai_chat_session where id=?", id);
    }

    public static List<Map<String, Object>> sessions(long userId, int limit) {
        return Db.query("select id, title, scene, message_count as messageCount, create_time as createTime, update_time as updateTime "
                + "from ai_chat_session where user_id=? order by update_time desc limit ?", userId, limit);
    }

    /** 一轮问答落库后更新会话：消息数 +2，刷新最近活跃时间 */
    public static void touchSession(long id) {
        Db.update("update ai_chat_session set message_count = message_count + 2, update_time = now() where id=?", id);
    }

    public static void deleteSession(long id, long userId) {
        Db.update("delete from ai_chat_message where session_id=?", id);
        Db.update("delete from ai_chat_session where id=? and user_id=?", id, userId);
    }

    public static void insertMessage(long sessionId, long userId, String role, String content, int costMs) {
        Db.update("insert into ai_chat_message (session_id, user_id, role, content, cost_ms) values (?,?,?,?,?)", sessionId, userId, role, content, costMs);
    }

    public static List<Map<String, Object>> messages(long sessionId, int limit) {
        return Db.query("select id, role, content, cost_ms as costMs, feedback, create_time as createTime from ai_chat_message where session_id=? order by id asc limit ?", sessionId, limit);
    }

    public static List<Map<String, Object>> recentMessages(long sessionId, int limit) {
        return Db.query("select id, role, content from ai_chat_message where session_id=? order by id desc limit ?", sessionId, limit);
    }

    public static int feedback(long messageId, long userId, int feedback) {
        return Db.update("update ai_chat_message set feedback=? where id=? and user_id=? and role='assistant'", feedback, messageId, userId);
    }

    public static Map<String, Object> stats() {
        return Db.one("select (select count(*) from ai_chat_session) as sessions, (select count(*) from ai_chat_message where role='assistant') as answers, "
                + "(select ifnull(round(avg(cost_ms)),0) from ai_chat_message where role='assistant') as avgCost, "
                + "(select ifnull(sum(feedback=1),0) from ai_chat_message) as likes, (select ifnull(sum(feedback=-1),0) from ai_chat_message) as dislikes");
    }
}
