package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.List;
import java.util.Map;

/** AI 识别日志表 ai_recognize_log 的数据访问 */
public final class AiLogDao {
    private AiLogDao() {}

    public static void insert(Long userId, String imageUrl, String model, String top1Name, Long top1SpeciesId, Double confidence,
                              int costMs, boolean success, boolean fallback) {
        Db.update("insert into ai_recognize_log (user_id, image_url, model, top1_name, top1_species_id, confidence, cost_ms, success, fallback) values (?,?,?,?,?,?,?,?,?)",
                userId, imageUrl, model, top1Name, top1SpeciesId, confidence, costMs, success ? 1 : 0, fallback ? 1 : 0);
    }

    public static PageResult<Map<String, Object>> page(Integer success, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (success != null) { where.append(" and l.success=?"); args.add(success); }
        long total = Db.count("select count(*) from ai_recognize_log l" + where, args.toArray());
        args.add((page - 1) * size);
        args.add(size);
        List<Map<String, Object>> rows = Db.query("select l.id, l.user_id as userId, u.nickname as userNickname, l.image_url as imageUrl, l.model, l.top1_name as top1Name, "
                + "l.top1_species_id as top1SpeciesId, l.confidence, l.cost_ms as costMs, l.success, l.fallback, l.create_time as createTime "
                + "from ai_recognize_log l left join sys_user u on u.id=l.user_id" + where + " order by l.id desc limit ?,?", args.toArray());
        return PageResult.of(total, page, size, rows);
    }

    /** AI 识别汇总指标：调用量、成功率、降级率、平均耗时、今日调用量 */
    public static Map<String, Object> stats() {
        return Db.one("select count(*) as total, ifnull(sum(success=1),0) as successCount, ifnull(sum(fallback=1),0) as fallbackCount, "
                + "ifnull(round(avg(cost_ms)),0) as avgCost, ifnull(sum(date(create_time)=curdate()),0) as todayCount, "
                + "ifnull(round(avg(case when success=1 then confidence end),4),0) as avgConfidence from ai_recognize_log");
    }

    public static Map<String, Object> statsByDay(int days) {
        return Db.one("select date(create_time) as d, count(*) as c, ifnull(round(avg(cost_ms)),0) as avgCost from ai_recognize_log "
                + "where create_time >= date_sub(curdate(), interval ? day) group by date(create_time)", days);
    }

    public static List<Map<String, Object>> trend(int days) {
        return Db.query("select date(create_time) as day, count(*) as calls, ifnull(round(avg(cost_ms)),0) as avgCost, ifnull(round(100*sum(success=1)/count(*),1),0) as successRate "
                + "from ai_recognize_log where create_time >= date_sub(curdate(), interval ? day) group by date(create_time) order by day", days);
    }
}
