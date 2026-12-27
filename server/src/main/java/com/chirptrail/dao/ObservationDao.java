package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 观测记录表 observation 的数据访问 */
public final class ObservationDao {
    private ObservationDao() {}

    public static final String DETAIL_SELECT = "select o.id, o.obs_no as obsNo, o.user_id as userId, u.nickname as userNickname, u.username, "
            + "u.avatar as userAvatar, u.role as userRole, o.species_id as speciesId, coalesce(sp.name_cn,'') as speciesName, sp.name_latin as speciesLatin, "
            + "sp.family as speciesFamily, sp.cover_image as speciesCover, o.proposed_name as proposedName, o.category, o.region_id as regionId, "
            + "r.name as regionName, r.area_type as regionType, o.count, o.observed_at as observedAt, o.habitat, o.weather, o.description, o.lng, o.lat, "
            + "o.ai_candidates as aiCandidates, o.ai_top1_species_id as aiTop1SpeciesId, o.ai_confidence as aiConfidence, o.status, "
            + "o.reject_reason as rejectReason, o.audit_user_id as auditUserId, au.nickname as auditUserName, o.audit_time as auditTime, "
            + "o.risk_level as riskLevel, o.version, o.create_time as createTime, o.update_time as updateTime "
            + "from observation o left join sys_user u on u.id = o.user_id left join species sp on sp.id = o.species_id "
            + "left join region r on r.id = o.region_id left join sys_user au on au.id = o.audit_user_id ";

    public static Map<String, Object> findDetail(long id) {
        return Db.one(DETAIL_SELECT + " where o.id = ?", id);
    }

    public static List<Map<String, Object>> images(long observationId) {
        return Db.query("select id, url, original_name as originalName, size_kb as sizeKb, width, height, create_time as createTime "
                + "from observation_image where observation_id = ? order by id", observationId);
    }

    /** 后台记录分页：支持关键词、状态、类群、区域、风险等级、日期区间组合筛选 */
    public static PageResult<Map<String, Object>> page(String keyword, String status, String category, Long regionId, String risk,
                                                        String startDate, String endDate, Long userId, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        appendFilters(where, args, keyword, status, category, regionId, risk, startDate, endDate, userId);
        long total = Db.count("select count(*) from observation o" + where, args.toArray());
        List<Object> pa = new ArrayList<>(args);
        pa.add((page - 1) * size);
        pa.add(size);
        List<Map<String, Object>> rows = Db.query("select o.id, o.obs_no as obsNo, o.user_id as userId, u.nickname as userNickname, o.proposed_name as proposedName, "
                + "o.category, o.region_id as regionId, r.name as regionName, o.count, o.observed_at as observedAt, o.status, o.risk_level as riskLevel, "
                + "o.ai_confidence as aiConfidence, o.reject_reason as rejectReason, o.audit_user_id as auditUserId, au.nickname as auditUserName, "
                + "o.audit_time as auditTime, o.create_time as createTime, coalesce(sp.name_cn, '') as speciesName, "
                + "(select i.url from observation_image i where i.observation_id = o.id order by i.id limit 1) as cover, "
                + "coalesce(sp.cover_image, '') as speciesCover "
                + "from observation o left join sys_user u on u.id = o.user_id left join region r on r.id = o.region_id "
                + "left join sys_user au on au.id = o.audit_user_id left join species sp on sp.id = o.species_id "
                + where + " order by o.create_time desc, o.id desc limit ?,?", pa.toArray());
        return PageResult.of(total, page, size, rows);
    }

    private static void appendFilters(StringBuilder where, List<Object> args, String keyword, String status, String category, Long regionId,
                                      String risk, String startDate, String endDate, Long userId) {
        if (keyword != null && !keyword.isBlank()) {
            where.append(" and (o.obs_no like ? or o.proposed_name like ? or o.description like ? or u.nickname like ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k); args.add(k);
        }
        if (status != null && !status.isBlank()) { where.append(" and o.status = ?"); args.add(status); }
        if (category != null && !category.isBlank()) { where.append(" and o.category = ?"); args.add(category); }
        if (regionId != null) { where.append(" and o.region_id = ?"); args.add(regionId); }
        if (risk != null && !risk.isBlank()) { where.append(" and o.risk_level = ?"); args.add(risk); }
        if (startDate != null && !startDate.isBlank()) { where.append(" and o.create_time >= ?"); args.add(startDate + " 00:00:00"); }
        if (endDate != null && !endDate.isBlank()) { where.append(" and o.create_time <= ?"); args.add(endDate + " 23:59:59"); }
        if (userId != null) { where.append(" and o.user_id = ?"); args.add(userId); }
    }

    /** 审核队列：仅待审核记录，高风险优先、提交时间升序（先来先审） */
    public static PageResult<Map<String, Object>> queue(String keyword, String category, Long regionId, String risk, int page, int size) {
        StringBuilder where = new StringBuilder(" where o.status = 'PENDING'");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            where.append(" and (o.obs_no like ? or o.proposed_name like ? or u.nickname like ?)");
            String k = "%" + keyword.trim() + "%";
            args.add(k); args.add(k); args.add(k);
        }
        if (category != null && !category.isBlank()) { where.append(" and o.category = ?"); args.add(category); }
        if (regionId != null) { where.append(" and o.region_id = ?"); args.add(regionId); }
        if (risk != null && !risk.isBlank()) { where.append(" and o.risk_level = ?"); args.add(risk); }
        long total = Db.count("select count(*) from observation o left join sys_user u on u.id = o.user_id" + where, args.toArray());
        List<Object> pa = new ArrayList<>(args);
        pa.add((page - 1) * size);
        pa.add(size);
        List<Map<String, Object>> rows = Db.query("select o.id, o.obs_no as obsNo, o.proposed_name as proposedName, o.category, r.name as regionName, o.count, "
                + "o.observed_at as observedAt, o.create_time as createTime, o.risk_level as riskLevel, o.ai_confidence as aiConfidence, "
                + "o.ai_top1_species_id as aiTop1SpeciesId, u.nickname as userNickname, u.avatar as userAvatar, "
                + "(select i.url from observation_image i where i.observation_id = o.id order by i.id limit 1) as cover "
                + "from observation o left join sys_user u on u.id = o.user_id left join region r on r.id = o.region_id "
                + where + " order by case o.risk_level when '高' then 0 when '中' then 1 else 2 end, o.create_time asc, o.id asc limit ?,?", pa.toArray());
        return PageResult.of(total, page, size, rows);
    }

    /** 我的观测：按状态筛选 */
    public static PageResult<Map<String, Object>> myPage(long userId, String status, int page, int size) {
        StringBuilder where = new StringBuilder(" where o.user_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(userId);
        if (status != null && !status.isBlank()) { where.append(" and o.status = ?"); args.add(status); }
        long total = Db.count("select count(*) from observation o" + where, args.toArray());
        List<Object> pa = new ArrayList<>(args);
        pa.add((page - 1) * size);
        pa.add(size);
        List<Map<String, Object>> rows = Db.query("select o.id, o.obs_no as obsNo, o.proposed_name as proposedName, o.category, r.name as regionName, o.count, "
                + "o.observed_at as observedAt, o.status, o.reject_reason as rejectReason, o.create_time as createTime, "
                + "au.nickname as auditUserName, o.audit_time as auditTime, coalesce(sp.name_cn, '') as speciesName, "
                + "(select i.url from observation_image i where i.observation_id = o.id order by i.id limit 1) as cover "
                + "from observation o left join region r on r.id = o.region_id left join sys_user au on au.id = o.audit_user_id "
                + "left join species sp on sp.id = o.species_id " + where + " order by o.create_time desc, o.id desc limit ?,?", pa.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static long insert(String obsNo, long userId, String proposedName, String category, long regionId, int count, String observedAt,
                              String habitat, String weather, String description, Double lng, Double lat, String aiCandidates,
                              Long aiTop1SpeciesId, Double aiConfidence, String riskLevel) {
        return Db.insert("insert into observation (obs_no, user_id, proposed_name, category, region_id, count, observed_at, habitat, weather, description, "
                        + "lng, lat, ai_candidates, ai_top1_species_id, ai_confidence, status, risk_level, version) values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'PENDING',?,0)",
                obsNo, userId, proposedName, category, regionId, count, observedAt, habitat, weather, description, lng, lat, aiCandidates,
                aiTop1SpeciesId, aiConfidence, riskLevel);
    }

    /** 本人修改观测（仅待审核或已驳回状态）：驳回后修改相当于重新提交，状态回到 PENDING，版本号加 1 */
    public static int updateByOwner(long id, long userId, String proposedName, String category, long regionId, int count, String observedAt,
                                    String habitat, String weather, String description, Double lng, Double lat, String aiCandidates,
                                    Long aiTop1SpeciesId, Double aiConfidence, String riskLevel) {
        return Db.update("update observation set proposed_name=?, category=?, region_id=?, count=?, observed_at=?, habitat=?, weather=?, description=?, "
                        + "lng=?, lat=?, ai_candidates=?, ai_top1_species_id=?, ai_confidence=?, risk_level=?, status='PENDING', reject_reason='', version=version+1 "
                        + "where id=? and user_id=? and status in ('PENDING','REJECTED')",
                proposedName, category, regionId, count, observedAt, habitat, weather, description, lng, lat, aiCandidates, aiTop1SpeciesId, aiConfidence, riskLevel, id, userId);
    }

    public static int deleteByOwner(long id, long userId) {
        return Db.update("delete from observation where id=? and user_id=? and status <> 'APPROVED'", id, userId);
    }

    /**
     * 审核（乐观锁 + 条件更新）：只有 status=PENDING 且 version 一致的记录才会被更新，
     * 影响行数为 0 说明记录已被其他专家处理，由业务层返回 409。
     */
    public static int audit(long id, String nextStatus, Long speciesId, String remark, long auditorId, int version, String riskLevel) {
        return Db.update("update observation set status=?, species_id=?, reject_reason=?, audit_user_id=?, audit_time=now(), risk_level=?, version=version+1 "
                        + "where id=? and status='PENDING' and version=?",
                nextStatus, speciesId, remark == null ? "" : remark, auditorId, riskLevel, id, version);
    }

    public static List<Map<String, Object>> exportList(String keyword, String status, String category, Long regionId, String startDate, String endDate, int limit) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        appendFilters(where, args, keyword, status, category, regionId, null, startDate, endDate, null);
        args.add(limit);
        return Db.query("select o.id, o.obs_no as obsNo, u.nickname as userNickname, o.proposed_name as proposedName, o.category, r.name as regionName, "
                + "o.count, o.observed_at as observedAt, o.habitat, o.weather, o.description, o.ai_confidence as aiConfidence, o.status, "
                + "coalesce(sp.name_cn,'') as speciesName, o.reject_reason as rejectReason, au.nickname as auditUserName, o.audit_time as auditTime, "
                + "o.create_time as createTime from observation o left join sys_user u on u.id=o.user_id left join region r on r.id=o.region_id "
                + "left join species sp on sp.id=o.species_id left join sys_user au on au.id=o.audit_user_id "
                + where + " order by o.create_time desc limit ?", args.toArray());
    }

    public static Map<String, Object> myStats(long userId) {
        return Db.one("select count(*) as total, sum(status='APPROVED') as approved, sum(status='PENDING') as pending, sum(status='REJECTED') as rejected "
                + "from observation where user_id=?", userId);
    }

    public static List<Map<String, Object>> recentApproved(int limit) {
        return Db.query("select o.id, o.proposed_name as proposedName, coalesce(sp.name_cn,'') as speciesName, o.category, r.name as regionName, u.nickname as userNickname, "
                + "o.observed_at as observedAt, o.create_time as createTime, o.audit_time as auditTime, "
                + "(select i.url from observation_image i where i.observation_id = o.id order by i.id limit 1) as cover, coalesce(sp.cover_image,'') as speciesCover "
                + "from observation o left join species sp on sp.id=o.species_id left join region r on r.id=o.region_id left join sys_user u on u.id=o.user_id "
                + "where o.status='APPROVED' order by o.audit_time desc, o.id desc limit ?", limit);
    }

    public static long countByUserToday(long userId) {
        return Db.count("select count(*) from observation where user_id=? and date(create_time)=curdate()", userId);
    }
}
