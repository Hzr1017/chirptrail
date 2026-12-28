package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.JsonUtil;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.StrUtil;
import com.chirptrail.common.Validate;
import com.chirptrail.config.Db;
import com.chirptrail.dao.AuditDao;
import com.chirptrail.dao.ImageDao;
import com.chirptrail.dao.ObservationDao;
import com.chirptrail.dao.RegionDao;
import com.chirptrail.dao.SpeciesDao;
import com.chirptrail.dao.UserDao;
import com.chirptrail.dto.ObservationForm;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 观测业务服务：上报、修改重提、撤回删除、我的观测、后台查询、详情组装与 CSV 导出。
 */
public final class ObservationService {
    private ObservationService() {}

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] CATEGORIES = {"昆虫", "鸟类", "植物", "两栖爬行", "真菌"};
    private static final String[] HABITATS = {"草丛", "林缘", "湿地", "花坛", "树干", "灌丛", "水边", "草坪", "腐木", "其他"};

    // ------------------------------------------------------------ 提交
    public static Map<String, Object> submit(long userId, ObservationForm f) {
        validateForm(f);
        long regionId = f.regionId;
        if (RegionDao.findById(regionId) == null) throw new BizException(404, "观测区域不存在");
        if (f.imageIds == null || f.imageIds.isEmpty()) throw new BizException(400, "请至少上传 1 张观测图片");
        if (f.imageIds.size() > 3) throw new BizException(400, "每条观测最多上传 3 张图片");
        if (ImageDao.countOwnedUnbound(f.imageIds, userId) != f.imageIds.size()) throw new BizException(403, "图片不存在或不属于当前用户");
        // 单用户每日最多提交 30 条，防止刷数据
        if (ObservationDao.countByUserToday(userId) >= 30) throw new BizException(429, "今日提交次数已达上限（30 条），请明天再试");

        String aiJson = buildAiJson(f.aiCandidates);
        Long aiTop1 = null;
        Double aiConf = null;
        if (f.aiCandidates != null && !f.aiCandidates.isEmpty() && f.aiCandidates.get(0).speciesId != null) {
            aiTop1 = f.aiCandidates.get(0).speciesId;
            aiConf = f.aiCandidates.get(0).confidence == null ? 0.0 : f.aiCandidates.get(0).confidence;
        }
        String risk = riskOf(aiConf, f.description);
        String observedAt = normalizeTime(f.observedAt);
        String obsNo = "OBS" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
        final Long aiTop1F = aiTop1;
        final Double aiConfF = aiConf;

        long id = Db.tx(() -> {
            long newId = ObservationDao.insert(obsNo, userId, f.proposedName, f.category, regionId, f.count, observedAt,
                    StrUtil.trim(f.habitat), StrUtil.trim(f.weather), StrUtil.trim(f.description), f.lng, f.lat, aiJson, aiTop1F, aiConfF, risk);
            ImageDao.bindObservation(f.imageIds, newId);
            return newId;
        });
        Map<String, Object> saved = detail(id, userId, true);
        try { com.chirptrail.push.PushHub.pushObservationCreated(saved); } catch (Exception ignored) { }
        return saved;
    }

    // ------------------------------------------------------------ 修改 / 重提
    public static Map<String, Object> update(long id, long userId, ObservationForm f) {
        Map<String, Object> old = ObservationDao.findDetail(id);
        if (old == null) throw new BizException(404, "观测记录不存在");
        long owner = ((Number) old.get("userId")).longValue();
        if (owner != userId) throw new BizException(403, "只能修改本人的观测记录");
        String st = String.valueOf(old.get("status"));
        if ("APPROVED".equals(st)) throw new BizException(409, "已通过的观测记录不可修改");
        validateForm(f);
        if (RegionDao.findById(f.regionId) == null) throw new BizException(404, "观测区域不存在");
        // 新上传的图片（未绑定记录的）必须属于本人；已绑定的历史图片允许保留
        List<Long> newOnes = new ArrayList<>();
        if (f.imageIds != null) {
            for (Long imgId : f.imageIds) {
                Map<String, Object> img = ImageDao.findById(imgId);
                if (img == null) throw new BizException(404, "图片不存在");
                long imgOwner = ((Number) img.get("userId")).longValue();
                Object bound = img.get("observationId");
                if (imgOwner != userId && !(bound != null && ((Number) bound).longValue() == id)) throw new BizException(403, "图片不存在或不属于当前用户");
                if (bound == null) newOnes.add(imgId);
            }
        }
        String aiJson = buildAiJson(f.aiCandidates);
        Long aiTop1 = (f.aiCandidates != null && !f.aiCandidates.isEmpty()) ? f.aiCandidates.get(0).speciesId : null;
        Double aiConf = (f.aiCandidates != null && !f.aiCandidates.isEmpty()) ? f.aiCandidates.get(0).confidence : null;
        String risk = riskOf(aiConf, f.description);
        String observedAt = normalizeTime(f.observedAt);
        final List<Long> bindNew = newOnes;
        Db.tx(() -> {
            int rows = ObservationDao.updateByOwner(id, userId, f.proposedName, f.category, f.regionId, f.count, observedAt,
                    StrUtil.trim(f.habitat), StrUtil.trim(f.weather), StrUtil.trim(f.description), f.lng, f.lat, aiJson, aiTop1, aiConf, risk);
            if (rows == 0) throw new BizException(409, "当前状态不允许修改，请刷新后重试");
            ImageDao.bindObservation(bindNew, id);
            if ("REJECTED".equals(st)) AuditDao.insert(id, userId, "RESUBMIT", "修改后重新提交");
            return null;
        });
        return detail(id, userId, true);
    }

    // ------------------------------------------------------------ 撤回 / 删除
    public static void delete(long id, long userId) {
        Map<String, Object> old = ObservationDao.findDetail(id);
        if (old == null) throw new BizException(404, "观测记录不存在");
        if (((Number) old.get("userId")).longValue() != userId) throw new BizException(403, "只能撤回本人的观测记录");
        if ("APPROVED".equals(String.valueOf(old.get("status")))) throw new BizException(409, "已通过的观测记录不可撤回");
        int rows = ObservationDao.deleteByOwner(id, userId);
        if (rows == 0) throw new BizException(409, "撤回失败，请刷新后重试");
        AuditDao.insert(id, userId, "WITHDRAW", "用户撤回记录");
    }

    // ------------------------------------------------------------ 查询
    public static PageResult<Map<String, Object>> myPage(long userId, String status, int page, int size) {
        return ObservationDao.myPage(userId, status, page, size);
    }

    public static PageResult<Map<String, Object>> adminPage(String keyword, String status, String category, Long regionId, String risk,
                                                             String startDate, String endDate, int page, int size) {
        PageResult<Map<String, Object>> pr = ObservationDao.page(keyword, status, category, regionId, risk, startDate, endDate, null, page, size);
        for (Map<String, Object> r : pr.getRecords()) normalizeRow(r);
        return pr;
    }

    private static void normalizeRow(Map<String, Object> r) {
        if (r.get("aiConfidence") instanceof Number n) r.put("aiConfidence", Math.round(n.doubleValue() * 1000) / 1000.0);
    }

    /** 观测详情：记录 + 图片 + AI 候选（解析为数组）+ 审核日志；非本人且非专家时拒绝 */
    public static Map<String, Object> detail(long id, long viewerId, boolean viewerIsExpert) {
        Map<String, Object> o = ObservationDao.findDetail(id);
        if (o == null) throw new BizException(404, "观测记录不存在");
        long owner = ((Number) o.get("userId")).longValue();
        if (owner != viewerId && !viewerIsExpert) throw new BizException(403, "无权查看该观测记录");
        o.put("aiCandidates", parseCandidates(o.get("aiCandidates")));
        o.put("images", ObservationDao.images(id));
        o.put("logs", AuditDao.listByObservation(id));
        o.put("owner", owner == viewerId);
        if (o.get("aiConfidence") instanceof Number n) o.put("aiConfidence", Math.round(n.doubleValue() * 1000) / 1000.0);
        CommonFill.fillSpeciesNames(o);
        return o;
    }

    /** 把数据库中的 ai_candidates JSON 字符串解析成数组，便于前端渲染 */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> parseCandidates(Object raw) {
        if (raw == null) return new ArrayList<>();
        if (raw instanceof List) return (List<Map<String, Object>>) raw;
        String s = String.valueOf(raw);
        if (StrUtil.isBlank(s) || "null".equals(s)) return new ArrayList<>();
        try {
            return JsonUtil.list(s);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public static List<Map<String, Object>> recentApproved(int limit) { return ObservationDao.recentApproved(limit); }

    public static Map<String, Object> myStats(long userId) {
        Map<String, Object> s = ObservationDao.myStats(userId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", num(s.get("total")));
        out.put("approved", num(s.get("approved")));
        out.put("pending", num(s.get("pending")));
        out.put("rejected", num(s.get("rejected")));
        Map<String, Object> u = UserDao.findBrief(userId);
        out.put("points", u == null ? 0 : u.get("points"));
        return out;
    }

    private static long num(Object o) { return o == null ? 0 : ((Number) o).longValue(); }

    // ------------------------------------------------------------ 导出 CSV
    public static String exportCsv(String keyword, String status, String category, Long regionId, String startDate, String endDate) {
        List<Map<String, Object>> rows = ObservationDao.exportList(keyword, status, category, regionId, startDate, endDate, 5000);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("序号,观测编号,提交人,上报物种,类群,观测区域,数量,观察时间,生境,天气,观测描述,AI置信度,状态,确认物种,驳回理由,审核人,审核时间,提交时间\r\n");
        int i = 1;
        for (Map<String, Object> r : rows) {
            sb.append(i++).append(',')
                    .append(csv(r.get("obsNo"))).append(',')
                    .append(csv(r.get("userNickname"))).append(',')
                    .append(csv(r.get("proposedName"))).append(',')
                    .append(csv(r.get("category"))).append(',')
                    .append(csv(r.get("regionName"))).append(',')
                    .append(csv(r.get("count"))).append(',')
                    .append(csv(r.get("observedAt"))).append(',')
                    .append(csv(r.get("habitat"))).append(',')
                    .append(csv(r.get("weather"))).append(',')
                    .append(csv(r.get("description"))).append(',')
                    .append(csv(r.get("aiConfidence"))).append(',')
                    .append(statusCn(r.get("status"))).append(',')
                    .append(csv(r.get("speciesName"))).append(',')
                    .append(csv(r.get("rejectReason"))).append(',')
                    .append(csv(r.get("auditUserName"))).append(',')
                    .append(csv(r.get("auditTime"))).append(',')
                    .append(csv(r.get("createTime"))).append("\r\n");
        }
        return sb.toString();
    }

    private static String csv(Object v) {
        if (v == null) return "";
        String s = String.valueOf(v).replace("\"", "\"\"");
        if (s.contains(",") || s.contains("\n") || s.contains("\r")) s = "\"" + s + "\"";
        return s;
    }

    public static String statusCn(Object st) {
        String s = String.valueOf(st);
        return switch (s) {
            case "APPROVED" -> "已通过";
            case "PENDING" -> "待审核";
            case "REJECTED" -> "已驳回";
            default -> s;
        };
    }

    // ------------------------------------------------------------ 校验与工具
    private static void validateForm(ObservationForm f) {
        if (f == null) throw new BizException(400, "请求参数不能为空");
        f.proposedName = Validate.length(f.proposedName, 2, 30, "物种名称");
        Validate.isTrue(f.category != null && List.of(CATEGORIES).contains(f.category), "类群须为：昆虫、鸟类、植物、两栖爬行、真菌");
        if (f.regionId == null) throw new BizException(400, "请选择观测区域");
        if (f.count == null) throw new BizException(400, "请填写观测数量");
        Validate.range(f.count, 1, 999, "观测数量");
        if (StrUtil.isBlank(f.observedAt)) throw new BizException(400, "请选择观察时间");
        if (!StrUtil.isBlank(f.habitat) && f.habitat.trim().length() > 30) throw new BizException(400, "生境说明不能超过 30 字");
        if (!StrUtil.isBlank(f.weather) && f.weather.trim().length() > 20) throw new BizException(400, "天气说明不能超过 20 字");
        if (f.description != null && f.description.trim().length() > 500) throw new BizException(400, "备注不能超过 500 字");
        if (f.lng != null && (f.lng < -180 || f.lng > 180)) throw new BizException(400, "经度取值不合法");
        if (f.lat != null && (f.lat < -90 || f.lat > 90)) throw new BizException(400, "纬度取值不合法");
    }

    /** 观察时间：兼容 "yyyy-MM-ddTHH:mm" 与 "yyyy-MM-dd HH:mm:ss"，不得晚于当前时间 */
    public static String normalizeTime(String s) {
        if (s == null) throw new BizException(400, "请选择观察时间");
        String t = s.trim().replace('T', ' ');
        if (t.length() == 16) t = t + ":00";
        if (t.length() == 10) t = t + " 00:00:00";
        try {
            LocalDateTime dt = LocalDateTime.parse(t, FMT);
            if (dt.isAfter(LocalDateTime.now().plusMinutes(5))) throw new BizException(400, "观察时间不能晚于当前时间");
            if (dt.isBefore(LocalDateTime.of(2020, 1, 1, 0, 0))) throw new BizException(400, "观察时间不合理");
            return dt.format(FMT);
        } catch (DateTimeParseException e) {
            throw new BizException(400, "观察时间格式应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    private static String buildAiJson(List<ObservationForm.AiCandidate> list) {
        if (list == null || list.isEmpty()) return null;
        List<Map<String, Object>> out = new ArrayList<>();
        int n = 0;
        for (ObservationForm.AiCandidate c : list) {
            if (c == null || c.speciesId == null) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("speciesId", c.speciesId);
            m.put("name", StrUtil.trim(c.name));
            m.put("confidence", c.confidence == null ? 0.0 : Math.round(c.confidence * 10000) / 10000.0);
            m.put("source", StrUtil.isBlank(c.source) ? "IMAGE" : c.source);
            out.add(m);
            if (++n >= 3) break;
        }
        return out.isEmpty() ? null : JsonUtil.toJson(out);
    }

    /** 风险等级：AI 置信度越低、描述越短，风险越高（供审核队列排序） */
    public static String riskOf(Double aiConf, String description) {
        int descLen = description == null ? 0 : description.trim().length();
        if (aiConf == null || aiConf < 0.45 || descLen < 8) return "高";
        if (aiConf < 0.72 || descLen < 20) return "中";
        return "低";
    }

    /** 供内部复用：按 ID 取物种名 */
    public static String speciesName(Long speciesId) {
        if (speciesId == null) return "";
        Map<String, Object> sp = SpeciesDao.findById(speciesId);
        return sp == null ? "" : String.valueOf(sp.get("nameCn"));
    }
}
