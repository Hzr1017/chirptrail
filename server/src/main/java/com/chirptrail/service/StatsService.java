package com.chirptrail.service;

import com.chirptrail.common.Metrics;
import com.chirptrail.dao.AiLogDao;
import com.chirptrail.dao.ChatDao;
import com.chirptrail.dao.FeedbackDao;
import com.chirptrail.dao.StatsDao;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 看板统计服务：在 DAO 聚合结果基础上补齐月份、空值、占比与运行监控指标 */
public final class StatsService {
    private StatsService() {}

    public static Map<String, Object> overview() {
        Map<String, Object> o = StatsDao.overview();
        Map<String, Object> ai = AiLogDao.stats();
        Map<String, Object> chat = ChatDao.stats();
        Map<String, Object> fb = FeedbackDao.stats();
        o.put("aiCalls", ai.get("total"));
        o.put("aiAvgCost", ai.get("avgCost"));
        o.put("aiCoverage", o.get("totalObs") == null || ((Number) o.get("totalObs")).longValue() == 0 ? 0
                : Math.round(((Number) ai.get("total")).doubleValue() * 1000 / ((Number) o.get("totalObs")).doubleValue()) / 10.0);
        o.put("chatSessions", chat.get("sessions"));
        o.put("chatAnswers", chat.get("answers"));
        o.put("feedbackAvgRating", fb.get("avgRating"));
        o.put("feedbackTotal", fb.get("total"));
        return o;
    }

    /** 近 months 个月趋势（含当月），缺失月份补 0 */
    public static Map<String, Object> trend(int months) {
        months = Math.min(24, Math.max(3, months));
        LocalDate now = LocalDate.now();
        YearMonth start = YearMonth.from(now).minusMonths(months - 1L);
        List<String> labels = new ArrayList<>();
        List<Long> total = new ArrayList<>();
        List<Long> approved = new ArrayList<>();
        List<Long> rejected = new ArrayList<>();
        Map<String, Map<String, Object>> db = new LinkedHashMap<>();
        for (Map<String, Object> r : StatsDao.trend(start.atDay(1) + " 00:00:00")) db.put(String.valueOf(r.get("m")), r);
        for (int i = 0; i < months; i++) {
            String m = start.plusMonths(i).format(DateTimeFormatter.ofPattern("yyyy-MM"));
            labels.add(m);
            Map<String, Object> r = db.get(m);
            total.add(r == null ? 0L : ((Number) r.get("total")).longValue());
            approved.add(r == null ? 0L : ((Number) r.get("approved")).longValue());
            rejected.add(r == null ? 0L : ((Number) r.get("rejected")).longValue());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("months", labels);
        out.put("shortMonths", labels.stream().map(s -> s.substring(2)).toList());
        out.put("total", total);
        out.put("approved", approved);
        out.put("rejected", rejected);
        return out;
    }

    public static List<Map<String, Object>> status() {
        Map<String, Object> o = StatsDao.overview();
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(item("已通过", "APPROVED", num(o.get("approved"))));
        list.add(item("待审核", "PENDING", num(o.get("pending"))));
        list.add(item("已驳回", "REJECTED", num(o.get("rejected"))));
        return list;
    }

    private static long num(Object o) { return o == null ? 0L : ((Number) o).longValue(); }

    private static Map<String, Object> item(String name, String code, long value) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("code", code);
        m.put("value", value);
        return m;
    }

    public static List<Map<String, Object>> category() { return StatsDao.categoryCounts(); }

    public static List<Map<String, Object>> region() {
        List<Map<String, Object>> rows = StatsDao.regionCounts();
        long sum = 0;
        for (Map<String, Object> r : rows) sum += ((Number) r.get("value")).longValue();
        for (Map<String, Object> r : rows) {
            long v = ((Number) r.get("value")).longValue();
            r.put("percent", sum == 0 ? 0 : Math.round(v * 1000.0 / sum) / 10.0);
        }
        return rows;
    }

    public static List<Map<String, Object>> topSpecies(int limit) { return StatsDao.topSpecies(Math.min(30, Math.max(1, limit))); }

    public static List<Map<String, Object>> topUsers(int limit) { return StatsDao.topUsers(Math.min(30, Math.max(1, limit))); }

    public static List<Map<String, Object>> hourDist() {
        List<Map<String, Object>> rows = StatsDao.hourDist();
        Map<Integer, Long> map = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) map.put(((Number) r.get("hour")).intValue(), ((Number) r.get("value")).longValue());
        List<Map<String, Object>> out = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("hour", h);
            m.put("value", map.getOrDefault(h, 0L));
            out.add(m);
        }
        return out;
    }

    public static List<Map<String, Object>> auditorRank(int limit) { return StatsDao.auditorRank(limit); }

    public static List<Map<String, Object>> recent(int limit) { return StatsDao.recentDynamics(limit); }

    public static List<Map<String, Object>> aiAcc() { return StatsDao.aiAccByCategory(); }

    /** 数据大屏一次性聚合接口：减少大屏轮询请求数，所有面板数据在同一时刻快照内返回 */
    public static Map<String, Object> dashboard() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("overview", overview());
        m.put("trend", trend(12));
        m.put("category", category());
        m.put("region", region());
        m.put("status", status());
        m.put("topSpecies", topSpecies(10));
        m.put("topUsers", topUsers(10));
        m.put("hourDist", hourDist());
        m.put("recent", recent(15));
        m.put("aiAcc", aiAcc());
        m.put("auditorRank", auditorRank(8));
        m.put("serverTime", java.time.LocalDateTime.now().format(com.chirptrail.common.JsonUtil.DT));
        return m;
    }

    /** 系统监控：JVM 内存、线程、运行时长、请求计数、连接池与模型状态 */
    public static Map<String, Object> monitor() {
        Runtime rt = Runtime.getRuntime();
        long total = rt.totalMemory(), free = rt.freeMemory(), max = rt.maxMemory();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uptimeSeconds", Metrics.uptimeSeconds());
        m.put("jvmTotalMb", total / 1024 / 1024);
        m.put("jvmUsedMb", (total - free) / 1024 / 1024);
        m.put("jvmMaxMb", max / 1024 / 1024);
        m.put("jvmUsedPercent", Math.round((total - free) * 1000.0 / max) / 10.0);
        m.put("threads", Thread.activeCount());
        m.put("requests", Metrics.REQUESTS.get());
        m.put("errors", Metrics.ERRORS.get());
        m.put("aiCalls", Metrics.AI_CALLS.get());
        m.put("aiFallbacks", Metrics.AI_FALLBACKS.get());
        m.put("javaVersion", System.getProperty("java.version"));
        m.put("osName", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        m.put("dbPoolIdle", com.chirptrail.config.Db.poolIdle());
        m.put("llmProvider", com.chirptrail.ai.LlmClient.provider());
        m.put("llmModel", com.chirptrail.ai.LlmClient.modelName());
        m.put("vision", com.chirptrail.ai.ImageClassifier.info());
        return m;
    }
}
