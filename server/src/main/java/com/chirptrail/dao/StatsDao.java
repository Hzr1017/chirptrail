package com.chirptrail.dao;

import com.chirptrail.config.Db;

import java.util.List;
import java.util.Map;

/** 统计聚合查询：看板 KPI、趋势、结构、排行等 */
public final class StatsDao {
    private StatsDao() {}

    public static Map<String, Object> overview() {
        return Db.one("select count(*) as totalObs, ifnull(sum(status='APPROVED'),0) as approved, ifnull(sum(status='PENDING'),0) as pending, "
                + "ifnull(sum(status='REJECTED'),0) as rejected, ifnull(sum(date(create_time)=curdate()),0) as todayNew, "
                + "ifnull(sum(date_format(create_time,'%Y-%m')=date_format(curdate(),'%Y-%m')),0) as monthNew, "
                + "(select count(*) from species where status=1) as speciesCount, (select count(*) from sys_user where status=1) as userCount, "
                + "(select count(distinct user_id) from observation where create_time >= date_sub(curdate(), interval 30 day)) as activeUsers30d, "
                + "(select count(distinct region_id) from observation where status='APPROVED') as activeRegions, "
                + "ifnull(round(avg(case when audit_time is not null then timestampdiff(minute, create_time, audit_time) / 60 end), 1), 0) as avgAuditHours, "
                + "ifnull(round(100 * sum(status='APPROVED') / nullif(sum(status in ('APPROVED','REJECTED')), 0), 1), 0) as approveRate, "
                + "ifnull(round(avg(case when status='APPROVED' then ai_confidence end), 4), 0) as avgAiConfidence, "
                + "(select count(*) from observation where status='APPROVED' and date_format(audit_time,'%Y-%m')=date_format(curdate(),'%Y-%m')) as monthApproved "
                + "from observation");
    }

    /** 近 N 个月趋势：每月提交量、通过量、待审核量 */
    public static List<Map<String, Object>> trend(String fromDate) {
        return Db.query("select date_format(create_time,'%Y-%m') as m, count(*) as total, ifnull(sum(status='APPROVED'),0) as approved, "
                + "ifnull(sum(status='REJECTED'),0) as rejected from observation where create_time >= ? group by m order by m", fromDate);
    }

    public static List<Map<String, Object>> categoryCounts() {
        return Db.query("select category as name, count(*) as total, ifnull(sum(status='APPROVED'),0) as approved, "
                + "ifnull(sum(status='PENDING'),0) as pending, ifnull(sum(status='REJECTED'),0) as rejected from observation group by category order by total desc");
    }

    public static List<Map<String, Object>> regionCounts() {
        return Db.query("select r.id, r.name, r.area_type as areaType, r.center_lng as lng, r.center_lat as lat, count(o.id) as value, "
                + "ifnull(sum(o.status='APPROVED'),0) as approved, ifnull(sum(o.status='PENDING'),0) as pending "
                + "from region r left join observation o on o.region_id = r.id group by r.id order by value desc");
    }

    public static List<Map<String, Object>> topSpecies(int limit) {
        return Db.query("select sp.id as speciesId, sp.name_cn as name, sp.name_latin as nameLatin, sp.category, sp.cover_image as coverImage, count(*) as value "
                + "from observation o join species sp on sp.id = o.species_id where o.status='APPROVED' group by sp.id order by value desc, sp.id limit ?", limit);
    }

    public static List<Map<String, Object>> topUsers(int limit) {
        return Db.query("select u.id as userId, u.nickname, u.avatar, u.role, count(*) as value from observation o join sys_user u on u.id = o.user_id "
                + "where o.status='APPROVED' group by u.id order by value desc limit ?", limit);
    }

    public static List<Map<String, Object>> hourDist() {
        return Db.query("select hour(observed_at) as hour, count(*) as value from observation group by hour(observed_at) order by hour");
    }

    public static List<Map<String, Object>> auditorRank(int limit) {
        return Db.query("select u.nickname as name, count(*) as value, ifnull(sum(a.action='APPROVE'),0) as approved, ifnull(sum(a.action='REJECT'),0) as rejected "
                + "from audit_log a join sys_user u on u.id = a.auditor_id where a.action in ('APPROVE','REJECT') group by a.auditor_id order by value desc limit ?", limit);
    }

    /** 最近动态：最新审核与最新提交 */
    public static List<Map<String, Object>> recentDynamics(int limit) {
        return Db.query("(select a.create_time as time, concat(u.nickname, ' ', case a.action when 'APPROVE' then '通过' when 'REJECT' then '驳回' else '提交' end, '了「', o.proposed_name, '」观测') as text, a.action as type "
                + "from audit_log a join observation o on o.id = a.observation_id join sys_user u on u.id = a.auditor_id order by a.id desc limit ?) "
                + "union all "
                + "(select o.create_time as time, concat(u.nickname, ' 提交了「', o.proposed_name, '」观测记录') as text, 'SUBMIT' as type "
                + "from observation o join sys_user u on u.id = o.user_id order by o.id desc limit ?) order by time desc limit ?", limit, limit, limit);
    }

    /** 各类群的平均 AI 置信度与人工修正率（审核确认物种与 AI 首选不一致的比例） */
    public static List<Map<String, Object>> aiAccByCategory() {
        return Db.query("select category as name, ifnull(round(avg(ai_confidence), 3), 0) as avgConfidence, count(*) as total, "
                + "ifnull(round(100 * sum(species_id is not null and ai_top1_species_id is not null and species_id <> ai_top1_species_id) / nullif(sum(species_id is not null and ai_top1_species_id is not null), 0), 1), 0) as correctRate "
                + "from observation where status='APPROVED' group by category");
    }
}
