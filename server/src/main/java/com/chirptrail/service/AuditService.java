package com.chirptrail.service;

import com.chirptrail.common.BizException;
import com.chirptrail.common.JsonUtil;
import com.chirptrail.common.PageResult;
import com.chirptrail.common.StrUtil;
import com.chirptrail.config.Db;
import com.chirptrail.dao.AuditDao;
import com.chirptrail.dao.ObservationDao;
import com.chirptrail.dao.SpeciesDao;
import com.chirptrail.dao.UserDao;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审核服务：待审核队列、审核通过/驳回（乐观锁 + 状态机）、批量审核、审核日志。
 * 合法流转：PENDING → APPROVED / REJECTED；REJECTED → PENDING（提交人修改重提）。
 */
public final class AuditService {
    private AuditService() {}

    public static PageResult<Map<String, Object>> queue(String keyword, String category, Long regionId, String risk, int page, int size) {
        return ObservationDao.queue(keyword, category, regionId, risk, page, size);
    }

    /** 单条审核：action=APPROVE 必填 speciesId；action=REJECT 必填 remark（≤200 字） */
    public static Map<String, Object> audit(long id, String action, Long speciesId, String remark, Integer version, long auditorId) {
        action = StrUtil.trim(action).toUpperCase();
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) throw new BizException(400, "审核动作须为 APPROVE 或 REJECT");
        Map<String, Object> obs = ObservationDao.findDetail(id);
        if (obs == null) throw new BizException(404, "观测记录不存在");
        String status = String.valueOf(obs.get("status"));
        if (!"PENDING".equals(status)) throw new BizException(409, "该记录已处理（当前状态：" + ObservationService.statusCn(status) + "），请刷新后重试");

        int ver = version == null ? ((Number) obs.get("version")).intValue() : version;
        String next;
        String speciesName = "";
        String memo;
        if ("APPROVE".equals(action)) {
            if (speciesId == null) throw new BizException(400, "审核通过时必须确认物种");
            Map<String, Object> sp = SpeciesDao.findById(speciesId);
            if (sp == null) throw new BizException(404, "确认的物种不存在");
            speciesName = String.valueOf(sp.get("nameCn"));
            next = "APPROVED";
            memo = StrUtil.isBlank(remark) ? "审核通过，确认为" + speciesName : StrUtil.trimTo(remark, 200);
        } else {
            if (StrUtil.isBlank(remark)) throw new BizException(400, "驳回理由不能为空");
            if (remark.trim().length() > 200) throw new BizException(400, "驳回理由不能超过 200 字");
            next = "REJECTED";
            memo = remark.trim();
        }
        final String nextStatus = next;
        final String memoFinal = memo;
        final Long sid = "APPROVE".equals(action) ? speciesId : null;
        final String act = action;
        final String riskLevelKeep = obs.get("riskLevel") == null ? null : String.valueOf(obs.get("riskLevel"));

        Db.tx(() -> {
            // 条件更新：where status='PENDING' and version=?，并发审核时只有一个事务能成功（risk_level 非空列需保留原值）
            int rows = ObservationDao.audit(id, nextStatus, sid, memoFinal, auditorId, ver, riskLevelKeep);
            if (rows == 0) throw new BizException(409, "该记录已被其他专家处理，请刷新后重试");
            AuditDao.insert(id, auditorId, act, memoFinal);
            if ("APPROVE".equals(act)) {
                // 审核通过后给提交人奖励积分
                int points = DictService.paramInt("points_per_approved", 10);
                UserDao.addPoints(((Number) obs.get("userId")).longValue(), points);
            }
            return null;
        });
        try {
            long ownerId = ((Number) obs.get("userId")).longValue();
            int points = "APPROVE".equals(act) ? DictService.paramInt("points_per_approved", 10) : 0;
            String auditorName = "";
            Map<String, Object> auditor = com.chirptrail.dao.UserDao.findById(auditorId);
            if (auditor != null && auditor.get("nickname") != null) auditorName = String.valueOf(auditor.get("nickname"));
            com.chirptrail.push.PushHub.pushObservationAudited(ownerId, id, nextStatus, speciesName,
                    String.valueOf(obs.get("proposedName") == null ? "" : obs.get("proposedName")), memoFinal, points, auditorName);
        } catch (Exception ignored) { }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("status", nextStatus);
        out.put("speciesName", speciesName);
        return out;
    }

    /** 批量审核：逐条执行，互不影响；返回成功条数与失败明细 */
    public static Map<String, Object> batchAudit(List<Long> ids, String action, String remark, long auditorId) {
        if (ids == null || ids.isEmpty()) throw new BizException(400, "请先选择要审核的记录");
        if (ids.size() > 50) throw new BizException(400, "单次批量审核最多 50 条");
        action = StrUtil.trim(action).toUpperCase();
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) throw new BizException(400, "审核动作须为 APPROVE 或 REJECT");
        if ("REJECT".equals(action) && StrUtil.isBlank(remark)) throw new BizException(400, "批量驳回时请填写统一驳回理由");
        int ok = 0;
        List<Map<String, Object>> failed = new ArrayList<>();
        for (Long id : ids) {
            try {
                // 批量通过：以 AI 首选物种（或名称精确匹配的物种）作为确认物种
                Long speciesId = null;
                if ("APPROVE".equals(action)) {
                    Map<String, Object> obs = ObservationDao.findDetail(id);
                    if (obs == null) throw new BizException(404, "记录不存在");
                    if (obs.get("aiTop1SpeciesId") instanceof Number n) speciesId = n.longValue();
                    if (speciesId == null) {
                        Map<String, Object> sp = SpeciesDao.findByName(String.valueOf(obs.get("proposedName")));
                        if (sp != null) speciesId = ((Number) sp.get("id")).longValue();
                    }
                    if (speciesId == null) throw new BizException(400, "缺少可确认的物种，请单条审核");
                }
                audit(id, action, speciesId, remark, null, auditorId);
                ok++;
            } catch (BizException e) {
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("id", id);
                f.put("reason", e.getMessage());
                failed.add(f);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("success", ok);
        out.put("failed", failed);
        out.put("total", ids.size());
        return out;
    }

    public static PageResult<Map<String, Object>> logs(Long auditorId, String action, int page, int size) {
        PageResult<Map<String, Object>> pr = AuditDao.page(auditorId, action, page, size);
        return pr;
    }

    public static List<Map<String, Object>> logsOfObservation(long observationId) { return AuditDao.listByObservation(observationId); }
}
