package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.List;
import java.util.Map;

/** 审核日志表 audit_log 的数据访问 */
public final class AuditDao {
    private AuditDao() {}

    public static void insert(long observationId, long auditorId, String action, String remark) {
        Db.update("insert into audit_log (observation_id, auditor_id, action, remark) values (?,?,?,?)", observationId, auditorId, action, remark == null ? "" : remark);
    }

    public static List<Map<String, Object>> listByObservation(long observationId) {
        return Db.query("select a.id, a.action, a.remark, a.create_time as createTime, u.nickname as auditorName, u.role as auditorRole "
                + "from audit_log a left join sys_user u on u.id = a.auditor_id where a.observation_id = ? order by a.id asc", observationId);
    }

    public static PageResult<Map<String, Object>> page(Long auditorId, String action, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (auditorId != null) { where.append(" and a.auditor_id=?"); args.add(auditorId); }
        if (action != null && !action.isBlank()) { where.append(" and a.action=?"); args.add(action); }
        long total = Db.count("select count(*) from audit_log a" + where, args.toArray());
        args.add((page - 1) * size);
        args.add(size);
        List<Map<String, Object>> rows = Db.query("select a.id, a.observation_id as observationId, a.action, a.remark, a.create_time as createTime, "
                + "u.nickname as auditorName, o.obs_no as obsNo, o.proposed_name as proposedName, o.category from audit_log a "
                + "left join sys_user u on u.id=a.auditor_id left join observation o on o.id=a.observation_id" + where
                + " order by a.id desc limit ?,?", args.toArray());
        return PageResult.of(total, page, size, rows);
    }
}
