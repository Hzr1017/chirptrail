package com.chirptrail.service;

import com.chirptrail.config.AppConfig;
import com.chirptrail.dao.DictDao;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 字典与配置服务：AI 提示词模板、系统参数、类群字典。
 * 读多写少，启动时加载进内存缓存，修改后立即刷新，避免每次请求查库。
 */
public final class DictService {
    private DictService() {}

    private static final Map<String, String> PROMPTS = new ConcurrentHashMap<>();
    private static final Map<String, String> PARAMS = new ConcurrentHashMap<>();

    /** 内置兜底提示词：当数据库中被误删或停用时仍然可用 */
    private static final Map<String, String> DEFAULT_PROMPTS = Map.of(
            "chat_guide", "你是「虫鸣鸟迹」校园生物多样性平台的观测指导助手。请用简洁、友善的中文回答，不超过 180 字，给出可执行的观察建议，并提醒遵守校园观察公约：不采摘、不捕捉、不投喂、不打扰。",
            "chat_species", "你是校园物种百科助手。请依据提供的物种资料，用 2~4 句中文说明识别特征、习性与观察提示，不超过 200 字；资料不足时请明确说明，不要编造。",
            "chat_audit", "你是观测数据审核辅助专家。请根据记录信息判断可信度并给出需要人工核对的要点，120 字以内，先给结论再给理由。",
            "species_intro", "请为给定的校园物种撰写一段 120~160 字的科普简介：包含 1 个识别特征、1 个习性和 1 个观察提示，不要编造学名和保护等级。",
            "audit_advice", "请对观测记录给出审核建议，只输出 JSON：{\"suggestion\":\"APPROVE|REJECT|MANUAL\",\"riskLevel\":\"低|中|高\",\"reason\":\"不超过80字\",\"tips\":\"不超过60字\"}",
            "polish", "请把这段观测描述润色为规范、客观的观测记录文字：第三人称、60~100 字，保留数量、地点与时间，不添加原文没有的事实。",
            "weekly_report", "你是校园生态数据分析师。请根据本周统计数据写一段 150~220 字的生态洞察周报：概括总体情况，指出 1~2 个亮点，最后给一条下周观测建议。",
            "daily_tip", "请写一条 30 字以内的校园自然观察小贴士，与当季物候相符。");

    public static void reload() {
        PROMPTS.clear();
        PARAMS.clear();
        for (Map<String, Object> m : DictDao.listByType("AI_PROMPT")) {
            PROMPTS.put(String.valueOf(m.get("dictLabel")), String.valueOf(m.get("dictValue")));
        }
        for (Map<String, Object> m : DictDao.listByType("SYS_PARAM")) {
            PARAMS.put(String.valueOf(m.get("dictLabel")), String.valueOf(m.get("dictValue")));
        }
    }

    public static String prompt(String key) {
        String v = PROMPTS.get(key);
        if (v == null || v.isBlank()) v = DEFAULT_PROMPTS.getOrDefault(key, "");
        return v;
    }

    public static boolean promptExists(String key) { return DEFAULT_PROMPTS.containsKey(key); }

    public static Map<String, String> allPrompts() { return new LinkedHashMap<>(PROMPTS); }

    public static String param(String key, String def) {
        String v = PARAMS.get(key);
        return v == null ? def : v;
    }

    public static double paramDouble(String key, double def) {
        try { return Double.parseDouble(param(key, String.valueOf(def))); } catch (Exception e) { return def; }
    }

    public static int paramInt(String key, int def) {
        try { return Integer.parseInt(param(key, String.valueOf(def))); } catch (Exception e) { return def; }
    }

    /** 前台公共配置（不含敏感项） */
    public static Map<String, Object> publicConfig() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("siteName", param("site_name", "虫鸣鸟迹"));
        m.put("uploadMaxMb", paramInt("upload_max_mb", 5));
        m.put("confidenceHigh", paramDouble("ai_confidence_high", 0.6));
        m.put("confidenceLow", paramDouble("ai_confidence_low", 0.3));
        m.put("pointsPerApproved", paramInt("points_per_approved", 10));
        m.put("observeRules", param("observe_rules", "不采摘、不捕捉、不投喂、不打扰。"));
        m.put("categories", DictDao.listByType("CATEGORY"));
        m.put("demoMode", AppConfig.getBool("app.demo-mode", true));
        m.put("aiModel", com.chirptrail.ai.LlmClient.modelName());
        m.put("aiProvider", com.chirptrail.ai.LlmClient.provider());
        return m;
    }

    public static List<Map<String, Object>> listByType(String type) { return DictDao.listByType(type); }
}
