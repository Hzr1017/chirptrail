package com.chirptrail.service;

import com.chirptrail.ai.ImageClassifier;
import com.chirptrail.ai.LlmClient;
import com.chirptrail.common.BizException;
import com.chirptrail.common.JsonUtil;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.StrUtil;
import com.chirptrail.config.AppConfig;
import com.chirptrail.dao.AiLogDao;
import com.chirptrail.dao.ChatDao;
import com.chirptrail.dao.ObservationDao;
import com.chirptrail.dao.SpeciesDao;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI 能力服务：图像识别候选、相似物种推荐、物种科普生成、审核辅助、描述润色、生态洞察周报、每日小贴士。
 * 所有方法都实现了「异常降级」：大模型不可用时返回基于数据库/规则的兜底结果，绝不阻断主业务。
 */
public final class AiService {
    private AiService() {}

    private static final Map<String, Object[]> CACHE = new ConcurrentHashMap<>(); // key -> [expireMs, value]

    @SuppressWarnings("unchecked")
    private static <T> T cached(String key, long ttlMs, java.util.function.Supplier<T> loader) {
        Object[] v = CACHE.get(key);
        if (v != null && ((Long) v[0]) > System.currentTimeMillis()) return (T) v[1];
        T val = loader.get();
        CACHE.put(key, new Object[]{System.currentTimeMillis() + ttlMs, val});
        return val;
    }

    // ============================================================ 1. 图像识别
    /**
     * 识别入口：ONNX MobileNetV2 给出 ImageNet 类别 → 映射为校园物种候选（最多 3 个）；
     * 候选不足时调用大模型推荐易混淆的近缘物种；映射完全未命中时，用描述文本让大模型在类群内推荐。
     */
    public static Map<String, Object> recognize(long userId, byte[] imageBytes, String imageUrl, String hintCategory, String hintText) {
        long t0 = System.currentTimeMillis();
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> candidates = new ArrayList<>();
        boolean fallback = false;
        String tip = "";
        String topImageNet = "";

        List<ImageClassifier.Pred> preds;
        try {
            preds = ImageClassifier.classify(imageBytes, 8);
        } catch (IllegalArgumentException e) {
            AiLogDao.insert(userId, imageUrl, ImageClassifier.modelName(), "", null, null, (int) (System.currentTimeMillis() - t0), false, true);
            throw new BizException(400, "图片无法解析，请上传 JPG / PNG / WEBP 格式的图片");
        } catch (Throwable e) {
            AiLogDao.insert(userId, imageUrl, ImageClassifier.modelName(), "", null, null, (int) (System.currentTimeMillis() - t0), false, true);
            throw new BizException(503, "图像识别模型暂不可用，请手动选择物种");
        }

        if (!preds.isEmpty()) topImageNet = preds.get(0).label;
        // ImageNet 类别 → 物种映射
        Map<Integer, Map<String, Object>> indexMap = new LinkedHashMap<>();
        for (Map<String, Object> sp : SpeciesDao.listForAiMap()) {
            Object idx = sp.get("aiClassIndex");
            if (idx != null) indexMap.put(((Number) idx).intValue(), sp);
        }
        Set<Long> used = new LinkedHashSet<>();
        for (ImageClassifier.Pred p : preds) {
            Map<String, Object> sp = indexMap.get(p.index);
            if (sp == null) continue;
            long sid = ((Number) sp.get("id")).longValue();
            if (!used.add(sid)) continue;
            candidates.add(candidate(sp, Math.round(p.prob * 10000) / 10000.0, "IMAGE"));
            if (candidates.size() >= 3) break;
        }

        // 映射未命中：用文本线索让大模型推荐
        if (candidates.isEmpty()) {
            fallback = true;
            List<Map<String, Object>> llmList = llmRecommend(hintCategory, hintText, 3);
            if (!llmList.isEmpty()) {
                candidates.addAll(llmList);
                tip = "图像模型未命中物种映射，以下候选由大模型根据描述推荐，请人工确认";
            } else {
                for (Map<String, Object> sp : ruleCandidates(hintCategory, 3)) {
                    candidates.add(candidate(sp, 0.2, "RULE"));
                }
                tip = "识别结果置信度较低，请结合图鉴人工确认，或补充描述后重新识别";
            }
        } else if (candidates.size() < 3 && AppConfig.getBool("ai.recognize.llm-similar", true)) {
            // 用大模型补充易混淆的近缘物种
            try {
                String topName = String.valueOf(candidates.get(0).get("name"));
                double topConf = ((Number) candidates.get(0).get("confidence")).doubleValue();
                for (Map<String, Object> sp : llmSimilar(topName, String.valueOf(candidates.get(0).get("category")), used)) {
                    candidates.add(candidate(sp, Math.round((1 - topConf) * 0.35 * 10000) / 10000.0, "LLM"));
                }
            } catch (Exception ignored) { }
        }
        long cost = System.currentTimeMillis() - t0;
        String top1Name = candidates.isEmpty() ? "" : String.valueOf(candidates.get(0).get("name"));
        Long top1Id = candidates.isEmpty() ? null : ((Number) candidates.get(0).get("speciesId")).longValue();
        Double conf = candidates.isEmpty() ? null : ((Number) candidates.get(0).get("confidence")).doubleValue();
        AiLogDao.insert(userId, StrUtil.trimTo(imageUrl, 250), ImageClassifier.modelName(), top1Name, top1Id, conf, (int) cost, true, fallback);

        out.put("candidates", candidates);
        out.put("model", ImageClassifier.modelName());
        out.put("topImageNet", topImageNet);
        out.put("costMs", cost);
        out.put("fallback", fallback);
        out.put("tip", tip);
        return out;
    }

    private static Map<String, Object> candidate(Map<String, Object> sp, double confidence, String source) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("speciesId", ((Number) sp.get("id")).longValue());
        c.put("name", sp.get("nameCn"));
        c.put("nameLatin", sp.get("nameLatin"));
        c.put("category", sp.get("category"));
        c.put("family", sp.get("family"));
        c.put("confidence", confidence);
        c.put("source", source);
        return c;
    }

    /** 规则兜底：按类群取常见物种（置信度统一给低分，仅作参考） */
    private static List<Map<String, Object>> ruleCandidates(String category, int limit) {
        List<Map<String, Object>> list = StrUtil.isBlank(category) ? List.of() : SpeciesDao.findByCategory(category, limit);
        if (list.isEmpty()) list = SpeciesDao.findByCategory("昆虫", limit);
        return list.size() > limit ? list.subList(0, limit) : list;
    }

    /** 大模型文本推荐：在类群候选物种内选出最可能的 TopN，输出 JSON 数组 */
    private static List<Map<String, Object>> llmRecommend(String category, String hintText, int n) {
        List<Map<String, Object>> pool = StrUtil.isBlank(category) ? SpeciesDao.listEnabled() : SpeciesDao.findByCategory(category, 40);
        if (pool.isEmpty()) pool = SpeciesDao.listEnabled();
        if (StrUtil.isBlank(hintText) || pool.isEmpty()) return List.of();
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < Math.min(pool.size(), 40); i++) {
            names.append(i + 1).append(".").append(pool.get(i).get("nameCn")).append(" ");
        }
        String sys = "你是物种识别助手。请根据观察描述，从给定的候选物种中选择最可能的 " + n + " 个，按可能性降序输出 JSON 数组，"
                + "每项格式为 {\"name\":\"物种中文名\",\"confidence\":0.0~1.0}，只输出 JSON，不要输出其他文字。候选物种：" + names;
        LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("system", sys), new LlmClient.Msg("user", "类群：" + (StrUtil.isBlank(category) ? "未知" : category) + "；观察描述：" + hintText)), 0.2, 160);
        if (!r.ok) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            String json = r.content.substring(r.content.indexOf('['), r.content.lastIndexOf(']') + 1);
            JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
            Set<Long> used = new LinkedHashSet<>();
            for (JsonElement e : arr) {
                JsonObject o = e.getAsJsonObject();
                String name = JsonUtil.str(o, "name");
                double conf = o.has("confidence") ? o.get("confidence").getAsDouble() : 0.5;
                for (Map<String, Object> sp : pool) {
                    if (String.valueOf(sp.get("nameCn")).equals(name) && used.add(((Number) sp.get("id")).longValue())) {
                        out.add(candidate(sp, Math.max(0.05, Math.min(0.95, Math.round(conf * 1000) / 1000.0)), "LLM"));
                        break;
                    }
                }
                if (out.size() >= n) break;
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** 大模型推荐易混淆的近缘物种（仅返回物种行） */
    private static List<Map<String, Object>> llmSimilar(String topName, String category, Set<Long> exclude) {
        List<Map<String, Object>> pool = SpeciesDao.findByCategory(category, 40);
        List<Map<String, Object>> avail = new ArrayList<>();
        StringBuilder names = new StringBuilder();
        for (Map<String, Object> sp : pool) {
            if (exclude.contains(((Number) sp.get("id")).longValue())) continue;
            if (String.valueOf(sp.get("nameCn")).equals(topName)) continue;
            avail.add(sp);
            names.append(sp.get("nameCn")).append("、");
        }
        if (avail.isEmpty()) return List.of();
        String sys = "已知图片最可能识别为「" + topName + "」。请从下列同类群物种中挑出 2 个最容易与它混淆的近缘物种，"
                + "只输出 JSON 数组，如 [\"物种A\",\"物种B\"]，不要输出解释。候选：" + names;
        LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("system", sys), new LlmClient.Msg("user", "请给出 2 个近缘物种名称")), 0.2, 80);
        if (!r.ok) return List.of();
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            String json = r.content.substring(r.content.indexOf('['), r.content.lastIndexOf(']') + 1);
            JsonArray arr = JsonParser.parseString(json).getAsJsonArray();
            for (JsonElement e : arr) {
                String name = e.getAsString().trim();
                for (Map<String, Object> sp : avail) {
                    if (String.valueOf(sp.get("nameCn")).equals(name)) { out.add(sp); break; }
                }
                if (out.size() >= 2) break;
            }
        } catch (Exception ignored) { }
        return out;
    }

    // ============================================================ 2. 物种科普简介
    public static Map<String, Object> speciesIntro(long speciesId) {
        Map<String, Object> sp = SpeciesDao.findById(speciesId);
        if (sp == null) throw new BizException(404, "物种不存在");
        Map<String, Object> out = new LinkedHashMap<>();
        String sys = DictService.prompt("species_intro");
        String user = "物种：" + sp.get("nameCn") + "；拉丁学名：" + sp.get("nameLatin") + "；类群：" + sp.get("category") + "；科：" + sp.get("family")
                + "；常见生境：" + sp.get("habitat") + "；形态特征：" + sp.get("appearance") + "；保护等级：" + sp.get("protectionLevel") + "；已有简介：" + sp.get("description");
        LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("system", sys), new LlmClient.Msg("user", user)), 0.5, 320);
        if (r.ok) {
            out.put("content", r.content);
            out.put("costMs", r.costMs);
            out.put("fallback", false);
            out.put("model", r.model);
        } else {
            String d = String.valueOf(sp.get("description"));
            out.put("content", d);
            out.put("costMs", r.costMs);
            out.put("fallback", true);
            out.put("model", r.model);
            out.put("tip", "大模型暂不可用，已返回物种库中的原始简介");
        }
        return out;
    }

    // ============================================================ 3. 审核辅助建议
    public static Map<String, Object> auditAdvice(long observationId) {
        Map<String, Object> obs = ObservationDao.findDetail(observationId);
        if (obs == null) throw new BizException(404, "观测记录不存在");
        Map<String, Object> out = new LinkedHashMap<>();
        String user = "待审核记录：物种名称=" + obs.get("proposedName") + "；类群=" + obs.get("category") + "；数量=" + obs.get("count")
                + "；观察时间=" + obs.get("observedAt") + "；观测区域=" + obs.get("regionName") + "；生境=" + obs.get("habitat") + "；天气=" + obs.get("weather")
                + "；描述=" + obs.get("description") + "；AI 首选=" + (obs.get("aiTop1SpeciesId") == null ? "无" : "物种ID " + obs.get("aiTop1SpeciesId"))
                + "，置信度=" + obs.get("aiConfidence") + "；AI 候选=" + obs.get("aiCandidates");
        LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("system", DictService.prompt("audit_advice")), new LlmClient.Msg("user", user)), 0.2, 220);
        boolean parsed = false;
        if (r.ok) {
            try {
                String s = r.content;
                int a = s.indexOf('{'), b = s.lastIndexOf('}');
                if (a >= 0 && b > a) {
                    JsonObject o = JsonParser.parseString(s.substring(a, b + 1)).getAsJsonObject();
                    out.put("suggestion", JsonUtil.str(o, "suggestion").toUpperCase());
                    out.put("riskLevel", JsonUtil.str(o, "riskLevel"));
                    out.put("reason", JsonUtil.str(o, "reason"));
                    out.put("tips", JsonUtil.str(o, "tips"));
                    parsed = true;
                }
            } catch (Exception ignored) { }
        }
        if (!parsed) {
            // 规则兜底：根据 AI 置信度与历史驳回率给出风险提示
            double conf = obs.get("aiConfidence") == null ? 0 : ((Number) obs.get("aiConfidence")).doubleValue();
            String risk;
            String suggestion;
            String reason;
            if (conf >= 0.75) { risk = "低"; suggestion = "APPROVE"; reason = "AI 置信度较高（" + String.format("%.0f%%", conf * 100) + "），图片与物种描述基本一致，可快速核对后通过。"; }
            else if (conf >= 0.45) { risk = "中"; suggestion = "MANUAL"; reason = "AI 置信度中等（" + String.format("%.0f%%", conf * 100) + "），建议人工核对图片细节与近缘物种差异。"; }
            else { risk = "高"; suggestion = "MANUAL"; reason = "AI 置信度较低（" + String.format("%.0f%%", conf * 100) + "），存在物种误判或图片不清晰的可能，建议人工重点核对。"; }
            out.put("suggestion", suggestion);
            out.put("riskLevel", risk);
            out.put("reason", reason);
            out.put("tips", "请补充主体特写照片，并写明识别依据（如翅面斑纹、叶形、鸣声等）。");
            out.put("tip", "大模型暂不可用，已按 AI 置信度规则生成建议");
        }
        out.put("fallback", !parsed);
        out.put("costMs", r.costMs);
        return out;
    }

    // ============================================================ 4. 观测描述润色
    public static Map<String, Object> polish(String text, String category) {
        if (StrUtil.isBlank(text)) throw new BizException(400, "请先填写观测描述");
        Map<String, Object> out = new LinkedHashMap<>();
        LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("system", DictService.prompt("polish")),
                new LlmClient.Msg("user", "类群：" + StrUtil.trimTo(category, 10) + "；原文：" + StrUtil.trimTo(text, 300))), 0.5, 200);
        if (r.ok) {
            out.put("content", r.content);
            out.put("fallback", false);
        } else {
            out.put("content", text.trim());
            out.put("fallback", true);
            out.put("tip", "大模型暂不可用，已保留原始描述");
        }
        out.put("costMs", r.costMs);
        return out;
    }

    // ============================================================ 5. 生态洞察周报
    public static Map<String, Object> weeklyReport() {
        return cached("weekly", 10 * 60 * 1000L, () -> {
            Map<String, Object> out = new LinkedHashMap<>();
            LocalDate today = LocalDate.now();
            String from = today.minusDays(6).toString();
            Map<String, Object> week = new LinkedHashMap<>();
            List<Map<String, Object>> dayRows = new ArrayList<>();
            try {
                dayRows = com.chirptrail.dao.StatsDao.trend(from);
            } catch (Exception ignored) { }
            Map<String, Object> overview = com.chirptrail.dao.StatsDao.overview();
            List<Map<String, Object>> top = com.chirptrail.dao.StatsDao.topSpecies(5);
            List<Map<String, Object>> regions = com.chirptrail.dao.StatsDao.regionCounts();
            List<Map<String, Object>> cats = com.chirptrail.dao.StatsDao.categoryCounts();
            StringBuilder facts = new StringBuilder();
            facts.append("统计周期：").append(from).append(" 至 ").append(today).append("。");
            facts.append("累计观测").append(overview.get("totalObs")).append("条，已通过").append(overview.get("approved")).append("条，待审核").append(overview.get("pending")).append("条，驳回").append(overview.get("rejected")).append("条；");
            facts.append("本月新增").append(overview.get("monthNew")).append("条，今日新增").append(overview.get("todayNew")).append("条；审核通过率").append(overview.get("approveRate")).append("%；");
            facts.append("物种库").append(overview.get("speciesCount")).append("种，活跃观测用户").append(overview.get("activeUsers30d")).append("人。近 7 天逐日提交量：");
            for (Map<String, Object> d : dayRows) facts.append(d.get("m")).append("=").append(d.get("total")).append("条；");
            facts.append("观测次数前五的物种：");
            for (Map<String, Object> t : top) facts.append(t.get("name")).append("（").append(t.get("value")).append("次，").append(t.get("category")).append("）、");
            facts.append("各区域观测占比：");
            long sum = 0;
            for (Map<String, Object> r : regions) sum += ((Number) r.get("value")).longValue();
            for (Map<String, Object> r : regions) facts.append(r.get("name")).append(" ").append(sum == 0 ? 0 : Math.round(((Number) r.get("value")).longValue() * 100.0 / sum)).append("%、");
            facts.append("类群结构：");
            for (Map<String, Object> c : cats) facts.append(c.get("name")).append(" ").append(c.get("total")).append("条、");

            week.put("period", from + " ~ " + today);
            week.put("days", dayRows);
            week.put("topSpecies", top);
            week.put("overview", overview);
            LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("system", DictService.prompt("weekly_report")), new LlmClient.Msg("user", facts.toString())), 0.6, 420);
            out.put("stats", week);
            if (r.ok) {
                out.put("report", r.content);
                out.put("fallback", false);
            } else {
                out.put("report", "本周平台运行平稳，累计记录 " + overview.get("totalObs") + " 条观测，其中已通过 " + overview.get("approved") + " 条，待审核 "
                        + overview.get("pending") + " 条。近 7 天新增记录 " + dayRows.stream().mapToLong(d -> ((Number) d.get("total")).longValue()).sum()
                        + " 条，观测热点集中在" + (top.isEmpty() ? "校园各区域" : top.get(0).get("name")) + "等物种。建议下周重点关注待审核队列，并鼓励同学补充生境与天气信息。");
                out.put("fallback", true);
                out.put("tip", "大模型暂不可用，已按统计数据生成模板化周报");
            }
            out.put("generatedAt", LocalDateTime.now().format(JsonUtil.DT));
            out.put("costMs", r.costMs);
            return out;
        });
    }

    // ============================================================ 6. 每日小贴士
    public static String dailyTip() {
        return cached("tip:" + LocalDate.now(), 6 * 3600 * 1000L, () -> {
            LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("system", DictService.prompt("daily_tip")),
                    new LlmClient.Msg("user", "今天是 " + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy年M月d日")) + "，请给一条校园自然观察小贴士。")), 0.9, 80);
            if (r.ok) return r.content;
            int m = LocalDate.now().getMonthValue();
            String[] tips = {"冬季是观察留鸟的好时节，清晨的草坪上常有麻雀与白头鹎集群觅食。", "春季花开，访花昆虫增多，拍摄时请保持距离，不要惊扰。",
                    "夏季清晨是观鸟的黄金时段，注意防晒补水。", "秋季是候鸟迁徙季，湿地边常有旅鸟停歇。", "雨后的腐木与落叶层是观察真菌的好地方，记得只拍照不采摘。"};
            return tips[m % tips.length];
        });
    }

    // ============================================================ 7. 日志与指标
    public static PageResult<Map<String, Object>> logs(Integer success, int page, int size) { return AiLogDao.page(success, page, size); }

    public static Map<String, Object> stats() {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> img = AiLogDao.stats();
        Map<String, Object> chat = ChatDao.stats();
        out.putAll(img);
        out.put("chatSessions", chat.get("sessions"));
        out.put("chatAnswers", chat.get("answers"));
        out.put("chatAvgCost", chat.get("avgCost"));
        out.put("likes", chat.get("likes"));
        out.put("dislikes", chat.get("dislikes"));
        long total = img.get("total") == null ? 0 : ((Number) img.get("total")).longValue();
        long succ = img.get("successCount") == null ? 0 : ((Number) img.get("successCount")).longValue();
        long fb = img.get("fallbackCount") == null ? 0 : ((Number) img.get("fallbackCount")).longValue();
        out.put("successRate", total == 0 ? 100.0 : Math.round(succ * 1000.0 / total) / 10.0);
        out.put("fallbackRate", total == 0 ? 0.0 : Math.round(fb * 1000.0 / total) / 10.0);
        out.put("trend", AiLogDao.trend(14));
        out.put("vision", ImageClassifier.info());
        out.put("llm", Map.of("provider", LlmClient.provider(), "model", LlmClient.modelName(), "baseUrl", AppConfig.get("ai.base-url", "")));
        return out;
    }

    // ============================================================ 8. 模型连通性自检
    public static Map<String, Object> ping() {
        LlmClient.LlmResp r = LlmClient.chat(List.of(new LlmClient.Msg("user", "请回复两个字：正常")), 0.0, 16);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", r.ok);
        m.put("reply", r.content);
        m.put("costMs", r.costMs);
        m.put("error", r.error);
        m.put("model", r.model);
        m.put("provider", LlmClient.provider());
        m.put("visionAvailable", ImageClassifier.available());
        return m;
    }

}
