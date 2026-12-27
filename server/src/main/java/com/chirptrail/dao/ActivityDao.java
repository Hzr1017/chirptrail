package com.chirptrail.dao;

import com.chirptrail.common.PageResult;
import com.chirptrail.config.Db;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 观测活动表 activity 与报名表 activity_signup 的数据访问 */
public final class ActivityDao {
    private ActivityDao() {}

    private static final String COLS = "a.id, a.title, a.cover, a.description, a.region_id as regionId, r.name as regionName, a.start_time as startTime, "
            + "a.end_time as endTime, a.signup_deadline as signupDeadline, a.quota, a.points, a.organizer, a.status, a.signup_count as signupCount, a.create_time as createTime";

    public static PageResult<Map<String, Object>> page(String keyword, String status, int page, int size) {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) { where.append(" and (a.title like ? or a.organizer like ?)"); args.add("%" + keyword.trim() + "%"); args.add("%" + keyword.trim() + "%"); }
        if (status != null && !status.isBlank()) { where.append(" and a.status=?"); args.add(status); }
        long total = Db.count("select count(*) from activity a" + where, args.toArray());
        args.add((page - 1) * size);
        args.add(size);
        List<Map<String, Object>> rows = Db.query("select " + COLS + ", (select count(*) from activity_signup s where s.activity_id=a.id and s.status in (1,2)) as signedCount "
                + "from activity a left join region r on r.id=a.region_id" + where + " order by a.start_time desc limit ?,?", args.toArray());
        return PageResult.of(total, page, size, rows);
    }

    public static Map<String, Object> findById(long id) {
        return Db.one("select " + COLS + " from activity a left join region r on r.id=a.region_id where a.id=?", id);
    }

    /** 移动端活动列表：返回进行中与报名中的活动，并标记当前用户是否已报名 */
    public static List<Map<String, Object>> listForUser(long userId, String status) {
        StringBuilder sql = new StringBuilder("select " + COLS + ", (select count(*) from activity_signup s where s.activity_id=a.id and s.status in (1,2)) as signedCount, "
                + "(select count(*) from activity_signup s where s.activity_id=a.id and s.user_id=? and s.status in (1,2)) as mySignup "
                + "from activity a left join region r on r.id=a.region_id where a.status <> 'DRAFT' ");
        List<Object> args = new ArrayList<>();
        args.add(userId);
        if (status != null && !status.isBlank()) { sql.append(" and a.status=? "); args.add(status); }
        sql.append(" order by field(a.status,'ONGOING','SIGNUP','FINISHED'), a.start_time desc");
        return Db.query(sql.toString(), args.toArray());
    }

    public static long insert(String title, String cover, String description, Long regionId, String startTime, String endTime, String signupDeadline,
                              int quota, int points, String organizer, String status, long createBy) {
        return Db.insert("insert into activity (title, cover, description, region_id, start_time, end_time, signup_deadline, quota, points, organizer, status, create_by) "
                        + "values (?,?,?,?,?,?,?,?,?,?,?,?)",
                title, cover, description, regionId, startTime, endTime, signupDeadline, quota, points, organizer, status, createBy);
    }

    public static void update(long id, String title, String cover, String description, Long regionId, String startTime, String endTime, String signupDeadline,
                              int quota, int points, String organizer, String status) {
        Db.update("update activity set title=?, cover=?, description=?, region_id=?, start_time=?, end_time=?, signup_deadline=?, quota=?, points=?, organizer=?, status=? where id=?",
                title, cover, description, regionId, startTime, endTime, signupDeadline, quota, points, organizer, status, id);
    }

    public static void updateStatus(long id, String status) { Db.update("update activity set status=? where id=?", status, id); }

    public static void delete(long id) {
        Db.update("delete from activity_signup where activity_id=?", id);
        Db.update("delete from activity where id=?", id);
    }

    public static Map<String, Object> findSignup(long activityId, long userId) {
        return Db.one("select id, status from activity_signup where activity_id=? and user_id=?", activityId, userId);
    }

    public static void signup(long activityId, long userId, String remark) {
        Db.update("insert into activity_signup (activity_id, user_id, remark, status) values (?,?,?,1) on duplicate key update status=1, remark=values(remark), signup_time=now()",
                activityId, userId, remark);
    }

    public static int cancelSignup(long activityId, long userId) {
        return Db.update("update activity_signup set status=0 where activity_id=? and user_id=? and status=1", activityId, userId);
    }

    public static void refreshSignupCount(long activityId) {
        Db.update("update activity set signup_count = (select count(*) from activity_signup where activity_id=? and status in (1,2)) where id=?", activityId, activityId);
    }

    public static PageResult<Map<String, Object>> signups(long activityId, int page, int size) {
        long total = Db.count("select count(*) from activity_signup where activity_id=?", activityId);
        List<Map<String, Object>> rows = Db.query("select s.id, s.user_id as userId, u.nickname, u.avatar, u.role, u.points, s.remark, s.status, s.signup_time as signupTime "
                + "from activity_signup s join sys_user u on u.id=s.user_id where s.activity_id=? order by s.id asc limit ?,?", activityId, (page - 1) * size, size);
        return PageResult.of(total, page, size, rows);
    }

    public static void addPointsToSignups(long activityId, int points) {
        Db.update("update sys_user set points = points + ? where id in (select user_id from activity_signup where activity_id=? and status=2)", points, activityId);
    }

    /** 签到：仅报名成功（status=1）的用户可签到，签到后 status=2 */
    public static int checkin(long activityId, long userId) {
        return Db.update("update activity_signup set status=2 where activity_id=? and user_id=? and status=1", activityId, userId);
    }

    public static long countActive() {
        return Db.count("select count(*) from activity where status <> 'DRAFT'");
    }
}
