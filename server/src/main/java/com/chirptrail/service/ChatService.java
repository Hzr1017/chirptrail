package com.chirptrail.service;

import com.chirptrail.ai.LlmClient;
import com.chirptrail.common.BizException;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.Validate;
import com.chirptrail.dao.ChatDao;
import com.chirptrail.dao.SpeciesDao;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 助手对话服务：会话管理 + 物种知识检索增强（RAG）+ 多轮上下文 + 降级兜底。
 */
public final class ChatService {
    private ChatService() {}

    private static final Map<String, String> SCENE_PROMPT = Map.of(
            "GUIDE", "chat_guide",
            "SPECIES", "chat_species",
            "AUDIT", "chat_audit");

    public static Map<String, Object> send(long userId, Long sessionId, String message, String scene, boolean isExpert) {
        message = Validate.length(message, 1, 500, "提问内容");
        scene = SCENE_PROMPT.containsKey(scene) ? scene : "GUIDE";
        if ("AUDIT".equals(scene) && !isExpert) scene = "GUIDE";

        long sid;
        if (sessionId == null) {
            String title = message.length() > 22 ? message.substring(0, 22) + "…" : message;
            sid = ChatDao.insertSession(userId, title, scene);
        } else {
            Map<String, Object> s = ChatDao.findSession(sessionId);
            if (s == null) throw new BizException(404, "会话不存在");
            if (((Number) s.get("userId")).longValue() != userId) throw new BizException(403, "无权访问该会话");
            sid = sessionId;
        }

        // 1) 知识检索：命中物种名 / 别名 / 类群关键词，取最多 3 条物种资料作为上下文
        List<Map<String, Object>> refs = retrieve(message);
        StringBuilder context = new StringBuilder();
        if (!refs.isEmpty()) {
            context.append("\n\n【可参考的物种资料】\n");
            for (Map<String, Object> sp : refs) {
                context.append("- ").append(sp.get("nameCn")).append("（").append(sp.get("nameLatin")).append("，").append(sp.get("category"))
                        .append("·").append(sp.get("family")).append("）：").append(sp.get("appearance")).append(" 生境：").append(sp.get("habitat"))
                        .append("。").append(sp.get("description")).append("\n");
            }
        }

        // 2) 多轮上下文：取最近 6 条消息
        List<Map<String, Object>> hist = new ArrayList<>(ChatDao.recentMessages(sid, 6));
        Collections.reverse(hist);
        List<LlmClient.Msg> msgs = new ArrayList<>();
        msgs.add(new LlmClient.Msg("system", DictService.prompt(SCENE_PROMPT.get(scene)) + context));
        for (Map<String, Object> h : hist) {
            msgs.add(new LlmClient.Msg(String.valueOf(h.get("role")), String.valueOf(h.get("content"))));
        }
        msgs.add(new LlmClient.Msg("user", message));

        // 3) 调用大模型
        LlmClient.LlmResp r = LlmClient.chat(msgs, 0.5, 380);
        boolean fallback = !r.ok;
        String reply = r.ok ? r.content : fallbackReply(refs, scene);

        // 4) 落库
        ChatDao.insertMessage(sid, userId, "user", message, 0);
        ChatDao.insertMessage(sid, userId, "assistant", reply, (int) r.costMs);
        ChatDao.touchSession(sid);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("sessionId", sid);
        out.put("reply", reply);
        out.put("costMs", r.costMs);
        out.put("fallback", fallback);
        out.put("scene", scene);
        List<String> refNames = new ArrayList<>();
        for (Map<String, Object> sp : refs) refNames.add(String.valueOf(sp.get("nameCn")));
        out.put("refs", refNames);
        out.put("model", r.model);
        return out;
    }

    /** 简单的关键词知识检索：物种中文名、别名、科名与常见提问词 */
    public static List<Map<String, Object>> retrieve(String message) {
        List<Map<String, Object>> all = SpeciesDao.listEnabled();
        List<Map<String, Object>> hits = new ArrayList<>();
        String msg = message == null ? "" : message;
        for (Map<String, Object> sp : all) {
            String name = String.valueOf(sp.get("nameCn"));
            boolean hit = msg.contains(name);
            if (!hit) {
                for (String alias : StrUtil.split(String.valueOf(sp.get("aliases")), ",")) {
                    if (alias.length() >= 2 && msg.contains(alias)) { hit = true; break; }
                }
            }
            if (hit) hits.add(sp);
            if (hits.size() >= 3) break;
        }
        // 未命中具体物种时，按类群词补充该类群的两个代表物种
        if (hits.isEmpty()) {
            for (String cat : new String[]{"昆虫", "鸟类", "植物", "两栖爬行", "真菌"}) {
                if (msg.contains(cat)) {
                    for (Map<String, Object> sp : SpCategory(cat, 2)) hits.add(sp);
                    break;
                }
            }
        }
        return hits;
    }

    private static List<Map<String, Object>> SpCategory(String category, int limit) {
        return SpeciesDao.findByCategory(category, limit);
    }

    /** 大模型不可用时的兜底回答：基于检索到的物种资料或通用观测建议 */
    private static String fallbackReply(List<Map<String, Object>> refs, String scene) {
        if (!refs.isEmpty()) {
            Map<String, Object> sp = refs.get(0);
            return "（AI 服务暂时繁忙，以下为物种知识库检索结果）" + sp.get("nameCn") + "（" + sp.get("nameLatin") + "）属于" + sp.get("category") + "·" + sp.get("family")
                    + "，常见于" + sp.get("habitat") + "。形态特征：" + sp.get("appearance") + "。" + sp.get("description")
                    + " 建议拍摄整体与局部特征各一张，并记录生境、数量与天气，提交后由审核专家确认。";
        }
        return "（AI 服务暂时繁忙，请稍后重试）可以先在“物种图鉴”中按类群检索相近物种，"
                + "或切换到“拍照上报”使用图像识别获取候选；提交观测时请尽量填写生境、数量与观察时间，便于专家审核。";
    }

    public static List<Map<String, Object>> sessions(long userId) { return ChatDao.sessions(userId, 30); }

    public static List<Map<String, Object>> messages(long userId, long sessionId) {
        Map<String, Object> s = ChatDao.findSession(sessionId);
        if (s == null) throw new BizException(404, "会话不存在");
        if (((Number) s.get("userId")).longValue() != userId) throw new BizException(403, "无权访问该会话");
        return ChatDao.messages(sessionId, 100);
    }

    public static void deleteSession(long userId, long sessionId) {
        Map<String, Object> s = ChatDao.findSession(sessionId);
        if (s == null) throw new BizException(404, "会话不存在");
        if (((Number) s.get("userId")).longValue() != userId) throw new BizException(403, "无权删除该会话");
        ChatDao.deleteSession(sessionId, userId);
    }

    public static int feedback(long userId, long messageId, int feedback) {
        if (feedback != 1 && feedback != -1 && feedback != 0) throw new BizException(400, "反馈取值不合法");
        int rows = ChatDao.feedback(messageId, userId, feedback);
        if (rows == 0) throw new BizException(404, "消息不存在");
        return feedback;
    }
}
